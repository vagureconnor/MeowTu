'use strict';

(() => {
  const hints = {
    lasso: '沿主体画一圈，松手自动闭合。',
    ellipse: '拖出椭圆，按住 Shift 拖出正圆。',
    rect: '拖出矩形，按住 Shift 拖出正方形。',
    brush: '涂抹要保留的部分，切换到「减去」可擦除。',
    wand: '点击一处颜色，选取与它相连的相近颜色。可调整容差后重新点选。',
    smart: '拖出紧贴主体的矩形，确认后自动识别框内主体。'
  };
  const buttons = $$('[data-cut]');
  const hint = $('#cutHint');
  const initialHint = hint.textContent;
  const operation = $('#cutOp');
  const size = $('#cutSize');
  const tolerance = $('#cutTolerance');
  const feather = $('#cutFeather');
  const refineButton = $('#cutRefine');
  const feedback = $('#cutFeedback');
  const history = [];
  let tool = null, target = null, stroke = null, hover = null;
  let mask = null, preview = null;
  let refined = null;

  function manual() {
    return !!tool && tool !== 'smart';
  }
  function syncControls() {
    for (const button of buttons) button.setAttribute('aria-pressed', String(tool === button.dataset.cut));
    $('#cutOptions').hidden = !manual();
    refineButton.disabled = !mask || mask === refined || !!cutRequest;
    refineButton.textContent = mask && mask === refined ? '已智能抠图' : '智能抠图';
    size.parentElement.hidden = tool !== 'brush';
    tolerance.parentElement.hidden = tool !== 'wand';
    $('#cutUndo').disabled = !history.length || !!cutRequest;
    $('#cutInvert').disabled = operation.disabled = !mask || !!cutRequest;
    $('#selOk').disabled = manual() && (!mask || !!cutRequest);
    hint.textContent = tool ? hints[tool] + (manual() ? ' 红色部分将被移除。' : '') : initialHint;
    if (manual()) $('#selHint').textContent = mask ? '保留未遮盖部分' : '选取主体';
  }
  function reset() {
    refined = null;
    feedback.textContent = '';
    tool = target = stroke = hover = mask = preview = null;
    history.length = 0;
    operation.value = 'replace';
    syncControls();
  }
  function start(next) {
    if (!hasImg()) return setStatus('先打开一张图片');
    if (cutRequest) return;
    if (activeIsAdj()) {
      const layers = editor.getLayers();
      const index = layers.findLastIndex(layer => layer.visible && layer.kind !== 'adj');
      if (index < 0) return setStatus('请先显示一个图片图层');
      editor.setActiveLayer(index);
      syncUIFromEngine();
    }
    if (mode !== 'cutout') {
      reset();
      enterSelectMode('cutout');
      target = activeCanvas();
    }
    stroke = hover = selection = dragInfo = null;
    activePointerId = null;
    tool = next;
    $('#selInfo').textContent = '';
    $('#selHint').textContent = '框住主体';
    syncControls();
    drawOverlay();
    setStatus(hints[tool]);
  }
  for (const button of buttons) button.onclick = () => start(button.dataset.cut);
  for (const input of [size,tolerance,feather]) {
    input.oninput = () => { input.nextElementSibling.value = input.value; };
  }
  editor.on('state', () => {
    if (mode === 'cutout' && target && activeCanvas() !== target) exitSelectMode();
  });

  function update(next) {
    feedback.textContent = '';
    refined = null;
    mask = next;
    preview = null;
    if (!mask) operation.value = 'replace';
    syncControls();
    drawOverlay();
  }
  function commit(next) {
    if (mask && next.every((value,i) => value === mask[i])) return setStatus('选区没有变化');
    history.push(mask);
    // Limit full-resolution undo buffers to 48 MiB or twelve strokes.
    const limit = Math.max(1, Math.floor(48 * 1024 * 1024 / next.length));
    if (history.length > Math.min(12,limit)) history.shift();
    if (!mask) operation.value = 'add';
    update(next.some(Boolean) ? next : null);
    setStatus(mask ? '红色区域将被移除，可继续修边或点确认' : '选区已清空，可撤回一笔');
  }
  $('#cutUndo').onclick = () => {
    if (!history.length) return;
    update(history.pop());
    setStatus('已撤回上一笔选区');
  };
  $('#cutInvert').onclick = () => { if (mask) commit(MTSelection.invert(mask)); };

  refineButton.onclick = async () => {
    if (!manual() || !mask || stroke || cutRequest || mask === refined) return;
    const input = mask;
    const version = docVersion, edits = changeCounter;
    const controller = new AbortController();
    cutRequest = controller;
    syncControls();
    cutCancel.hidden = false;
    $('#busyText').textContent = '正在选区内识别主体…';
    $('#busy').hidden = false;
    try {
      await new Promise(resolve => setTimeout(resolve,40));
      const current = () => manual() && mode === 'cutout' && mask === input &&
        version === docVersion && edits === changeCounter && target === activeCanvas();
      if (!current()) return;
      if (controller.signal.aborted) throw new DOMException('已取消','AbortError');
      const source = editor.renderActiveLayerCanvas();
      const readPixels = () => source.getContext('2d').getImageData(0,0,source.width,source.height);
      let result;
      try {
        result = await cutAsync(readPixels(),null,controller.signal,input);
      } catch (error) {
        if (error.name === 'AbortError' || controller.signal.aborted) throw error;
        if (!window.Worker || location.protocol === 'file:' || !current()) throw error;
        // A cached worker can still import an older GrabCut module.
        if (!/refine|后台抠图失败|无法读取抠图结果|Worker/i.test(error.message)) throw error;
      }
      if (!current() || controller.signal.aborted) return;
      if (!(result instanceof Uint8Array) || result.length !== input.length) {
        // Legacy workers return RGBA instead of a mask. The transferred pixel buffer is detached.
        feedback.textContent = '正在使用本地算法重新识别…';
        result = MTGrabCut.refine(readPixels(),input);
      }
      if (!result.some(Boolean)) {
        feedback.textContent = '未分出主体，已保留原选区。请缩小范围或直接确认。';
      } else if (result.every((value,i) => value === input[i])) {
        feedback.textContent = '识别结果与原选区一致，可直接确认或继续修边。';
        refined = mask;
      } else {
        commit(result);
        refined = mask;
        operation.value = 'add';
        feedback.textContent = '已识别主体，可用画笔修边。撤回一笔可恢复粗选范围。';
      }
      setStatus(feedback.textContent);
    } catch (error) {
      if (mask === input) {
        feedback.textContent = error.name === 'AbortError' ? '已取消，保留原选区' : error.message;
        setStatus(feedback.textContent);
      }
    } finally {
      cutRequest = null;
      cutCancel.hidden = true;
      $('#busy').hidden = true;
      syncControls();
    }
  };

  function finish(points) {
    const {w,h} = imgSize();
    let next;
    if (tool === 'wand') {
      const source = editor.renderActiveLayerCanvas();
      const pixels = source.getContext('2d').getImageData(0,0,w,h).data;
      const [x,y] = points[0].map(Math.floor);
      next = MTSelection.wand(pixels,w,h,x,y,Number(tolerance.value),true);
    } else {
      next = MTMaskShapes.build(tool,w,h,points,{size:Number(size.value),hardness:0.85});
    }
    if (!next.some(Boolean)) return setStatus('请拖出有面积的选区');
    commit(mask ? MTMaskShapes.combine(mask,next,operation.value) : next);
  }
  function point(event) {
    const {w,h} = imgSize();
    const p = toImage(event);
    const x = Math.max(0,Math.min(w-0.001,p.x));
    const y = Math.max(0,Math.min(h-0.001,p.y));
    if (stroke && event.shiftKey && (tool === 'rect' || tool === 'ellipse')) {
      const [a,b] = stroke.points[0];
      const side = Math.min(Math.abs(x-a),Math.abs(y-b));
      return [a+Math.sign(x-a)*side,b+Math.sign(y-b)*side];
    }
    return [x,y];
  }
  function pointer(event) {
    if (mode !== 'cutout' || !manual()) return;
    event.stopImmediatePropagation();
    if (cutRequest || (stroke && stroke.id !== event.pointerId)) return;
    if (event.type === 'pointerdown') {
      if (event.button !== 0 || stroke) return;
      const bounds = editorCanvas.getBoundingClientRect();
      if (event.clientX < bounds.left || event.clientX > bounds.right ||
          event.clientY < bounds.top || event.clientY > bounds.bottom) return;
      hover = point(event);
      if (tool === 'wand') return finish([hover]);
      stroke = {id:event.pointerId,points:[hover]};
      overlay.setPointerCapture(event.pointerId);
    } else if (event.type === 'pointermove' || event.type === 'pointerup') {
      hover = point(event);
      if (stroke) {
        const points = stroke.points;
        if (tool === 'lasso' || tool === 'brush') points.push(hover);
        else points[1] = hover;
        if (event.type === 'pointerup') {
          stroke = null;
          finish(points);
        }
      }
    } else {
      stroke = hover = null;
    }
    drawOverlay();
  }
  for (const type of ['pointerdown','pointermove','pointerup','pointercancel','lostpointercapture'])
    overlay.addEventListener(type,pointer,true);

  function makePreview(w,h) {
    const canvas = document.createElement('canvas');
    const scale = Math.min(1,1400/Math.max(w,h));
    canvas.width = Math.max(1,Math.round(w*scale));
    canvas.height = Math.max(1,Math.round(h*scale));
    const ctx = canvas.getContext('2d');
    const pixels = ctx.createImageData(canvas.width,canvas.height);
    for (let y=0; y<canvas.height; y++) {
      const row = Math.floor((y+0.5)*h/canvas.height)*w;
      for (let x=0; x<canvas.width; x++) {
        const i = (y*canvas.width+x)*4;
        const coverage = mask[row+Math.floor((x+0.5)*w/canvas.width)];
        pixels.data[i] = 228;
        pixels.data[i+1] = 41;
        pixels.data[i+2] = 76;
        pixels.data[i+3] = (255-coverage)*0.52;
      }
    }
    ctx.putImageData(pixels,0,0);
    return canvas;
  }
  function draw(ctx,x,y,sx,sy,dpr) {
    const {w,h} = imgSize();
    if (mask) {
      preview ??= makePreview(w,h);
      ctx.drawImage(preview,x,y,w*sx,h*sy);
    }
    if (!stroke && !(tool === 'brush' && hover)) return;
    ctx.save();
    ctx.translate(x,y);
    ctx.scale(sx,sy);
    ctx.beginPath();
    ctx.rect(0,0,w,h);
    ctx.clip();
    ctx.beginPath();
    if (stroke) {
      const points = stroke.points;
      const [a,b] = points[0], [c,d] = points.at(-1);
      if (tool === 'ellipse') ctx.ellipse((a+c)/2,(b+d)/2,Math.abs(c-a)/2,Math.abs(d-b)/2,0,0,Math.PI*2);
      else if (tool === 'rect') ctx.rect(a,b,c-a,d-b);
      else {
        ctx.moveTo(a,b);
        for (const [px,py] of points) ctx.lineTo(px,py);
        if (tool === 'lasso') ctx.closePath();
      }
      if (tool === 'brush') {
        ctx.lineWidth = Number(size.value);
        ctx.lineCap = ctx.lineJoin = 'round';
        ctx.strokeStyle = operation.value === 'subtract' ? '#e4294c99' : '#16bbad99';
        ctx.stroke();
        ctx.beginPath();
      }
    }
    if (tool === 'brush' && hover) ctx.arc(...hover,Number(size.value)/2,0,Math.PI*2);
    const unit = dpr/sx;
    ctx.lineWidth = 2*unit;
    ctx.strokeStyle = '#000a';
    ctx.stroke();
    ctx.lineWidth = unit;
    ctx.setLineDash([5*unit,3*unit]);
    ctx.strokeStyle = 'white';
    ctx.stroke();
    ctx.restore();
  }
  function confirm() {
    if (!mask || stroke || target !== activeCanvas()) return setStatus('请先完成选取');
    const {w,h} = imgSize();
    const radius = Number(feather.value);
    runGrabCut(null,radius ? MTSelection.feather(mask,w,h,radius) : mask);
  }
  window.MTCutTools = {manual,start,reset,draw,confirm};
  syncControls();
})();
