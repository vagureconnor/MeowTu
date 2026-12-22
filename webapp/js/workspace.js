'use strict';

(() => {
  const settingsKey = 'meowtu-workspace-v1';
  let settings;
  try { settings = JSON.parse(localStorage.getItem(settingsKey)) || {}; }
  catch { settings = {}; }
  if (settings.recovery === undefined) settings.recovery = true; // 自动保存恢复点默认开
  const save = () => {
    try { localStorage.setItem(settingsKey, JSON.stringify(settings)); }
    catch { setStatus('浏览器无法保存工作区偏好'); }
  };
  const el = (tag, text, attributes = {}) => {
    const node = document.createElement(tag);
    if (text) node.textContent = text;
    for (const [key,value] of Object.entries(attributes)) node.setAttribute(key,value);
    return node;
  };
  const button = (label, action) => {
    const item = el('button', label, {type:'button', class:'mini-btn'});
    item.onclick = async () => {
      try { await action(); }
      catch (error) { setStatus(error.message); }
    };
    return item;
  };
  const section = (name, ...nodes) => {
    const group = el('fieldset');
    group.append(el('legend',name),...nodes);
    return group;
  };
  const toggle = (key, label, update) => {
    const check = el('input', '', {type:'checkbox'});
    check.checked = !!settings[key];
    check.onchange = () => { settings[key] = check.checked; save(); update(); };
    const control = el('label',label,{class:'check-row'});
    control.prepend(check);
    return control;
  };
  const attach = (page, group) => (page==='select' ? $('#localMasks') : $('.page[data-page="'+page+'"]')).append(group);
  const requireImage = () => {
    if (!hasImg()) throw Error('请先打开一张图片');
  };
  const selectedLayer = () => editor.getLayers()[editor.getActiveLayerIndex()];
  const canvasOf = (w,h) => Object.assign(el('canvas'),{width:w,height:h});
  const png = canvas => new Promise((resolve,reject) => canvas.toBlob(blob => {
    if (blob) resolve(blob);
    else reject(Error('PNG 编码失败'));
  },'image/png'));

  const help = el('dialog','',{id:'workspaceHelp','aria-label':'工作区帮助'});
  const closeHelp = button('关闭', () => help.close());
  help.append(el('h2','工作区帮助'),
    el('p','打开 Ctrl + O，快速导出 Ctrl + S，撤销 Ctrl + Z，重做 Ctrl + Shift + Z。macOS 使用 Command。'),
    el('p','在画笔页用 [ 和 ] 改变笔刷大小。对比滑杆聚焦时可用左右方向键移动。'),
    el('p','图层和选区工具在各自面板底部。'),closeHelp);
  const recoveryKey = 'current-document';
  let recoveryTimer, recoveryWriting = false;
  function recoveryDB() {
    return new Promise((resolve,reject)=>{
      if (!window.indexedDB) return reject(Error('浏览器未提供本地恢复存储'));
      const request=indexedDB.open('meowtu-recovery',1);
      request.onupgradeneeded=()=>request.result.createObjectStore('checkpoint');
      request.onsuccess=()=>resolve(request.result);
      request.onerror=()=>reject(request.error);
    });
  }
  async function useRecovery(mode,operation) {
    const db=await recoveryDB();
    try {
      return await new Promise((resolve,reject)=>{
        const tx=db.transaction('checkpoint',mode);
        const request=operation(tx.objectStore('checkpoint'));
        tx.oncomplete=()=>resolve(request.result);
        tx.onerror=()=>reject(tx.error);
        tx.onabort=()=>reject(tx.error);
      });
    } finally { db.close(); }
  }
  async function checkpointRecovery() {
    if(!hasImg() || !isDirty() || !settings.recovery || recoveryWriting) return;
    const {w,h}=imgSize();
    if(w*h*editor.getLayers().length>12000000)return;
    recoveryWriting=true;
    const version=docVersion, revision=changeCounter;
    try {
      const project=await editor.exportProjectAsync();
      if (docVersion!==version || changeCounter!==revision || !settings.recovery) return;
      const json=await serializeProject(project);
      if(json.length>24*1024*1024) return;
      await useRecovery('readwrite',store=>store.put({json,time:Date.now()},recoveryKey));
      recoveryStatus.textContent='最近恢复点 '+new Date().toLocaleTimeString();
    } catch(error) {
      recoveryStatus.textContent='本地恢复点未保存 · '+error.message;
    } finally { recoveryWriting=false; }
  }
  const recoveryStatus=el('p','恢复点只保存在当前浏览器。');
  help.append(section('本地恢复',
    toggle('recovery','自动保存最近一次恢复点',()=>{
      clearTimeout(recoveryTimer);
      if(settings.recovery)recoveryTimer=setTimeout(checkpointRecovery,1000);
    }),
    button('恢复最近编辑',async()=>{
      const item=await useRecovery('readonly',store=>store.get(recoveryKey));
      if(!item)throw Error('没有本地恢复点');
      help.close();
      const file=new File([item.json],'恢复的工程.meowtu',{type:'application/json'});
      await loadFile(file);
      if(hasImg() && $('#statusText').textContent.startsWith('已打开工程')){
        bumpChange();setStatus('已恢复本地工程，请保存修改');
      }
    }),
    recoveryStatus));
  window.addEventListener('pagehide',()=>clearTimeout(recoveryTimer));
  editor?.on('state',()=>{
    clearTimeout(recoveryTimer);
    if(settings.recovery)recoveryTimer=setTimeout(checkpointRecovery,2500);
  });
  const diagnostics=el('p','');
  const errorLog=[];
  const captureError=error=>{
    const message=String(error??'').split('\n',1)[0];
    const safe=message.replace(/(?:https?:\/\/|file:\/\/)[^\s]+|[A-Z]:\\[^\s]+/gi,'[位置隐藏]');
    if(safe){errorLog.push(safe.slice(0,220));if(errorLog.length>10)errorLog.shift();}
  };
  window.addEventListener('mt-error',event=>captureError(event.detail));
  window.addEventListener('error',event=>captureError(event.message));
  help.append(section('本地诊断',diagnostics,
    button('查看图像与预览尺寸',()=>{
      diagnostics.textContent=hasImg()?[
        '文档 '+imgSize().w+' × '+imgSize().h,
        '预览 '+editorCanvas.width+' × '+editorCanvas.height,
        editor.getLayers().length+' 个图层'
      ].join(' · '):'未载入图片';
    }),
    button('下载最近错误',()=>{
      downloadBlob(new Blob([errorLog.join('\n')||'没有错误记录'],{type:'text/plain;charset=utf-8'}),'meowtu-errors.txt');
    })));
  document.body.append(help);
  const helpButton = button('快捷键', () => help.showModal());
  helpButton.classList.add('help-btn');
  $('#statusbar').append(helpButton);

  const readout = el('output','',{id:'pixelReadout',hidden:''});
  $('#stage').append(readout);
  let picking = false, sampledColor = null;
  const sample = event => {
    const rect = editorCanvas.getBoundingClientRect();
    const x = Math.floor((event.clientX-rect.left)*editorCanvas.width/rect.width);
    const y = Math.floor((event.clientY-rect.top)*editorCanvas.height/rect.height);
    if (x<0 || y<0 || x>=editorCanvas.width || y>=editorCanvas.height) return;
    const [r,g,b,a] = editorCanvas.getContext('2d').getImageData(x,y,1,1).data;
    const hex = '#'+[r,g,b].map(v => v.toString(16).padStart(2,'0')).join('');
    const point = toImage(event);
    readout.textContent = Math.floor(point.x)+' × '+Math.floor(point.y)+' · '+hex+' · Alpha '+a;
    readout.hidden = false;
    return hex;
  };
  $('#stage').addEventListener('pointermove',event=>{
    if (picking && hasImg()) sample(event);
  });
  $('#stage').addEventListener('pointerdown',event=>{
    if (!picking || !hasImg()) return;
    const value = sample(event);
    if (!value) return;
    event.preventDefault();
    event.stopPropagation();
    picking = false;
    sampledColor = value;
    setStatus('已取色 '+value+'，可应用到文字或画笔');
  },true);

  const soloView=el('canvas','',{id:'soloLayerPreview',hidden:'','aria-label':'当前图层的独显预览'});
  $('#canvasWrap').append(soloView);
  let solo=false;
  function updateSolo() {
    soloView.hidden=!solo || !hasImg();
    if(soloView.hidden)return;
    const layer=selectedLayer(), source=editor.renderLayerCanvas(layer.id,true);
    if(!source){soloView.hidden=true;return;}
    const ratio=Math.min(1,1100/Math.max(source.width,source.height));
    soloView.width=Math.max(1,Math.round(source.width*ratio));
    soloView.height=Math.max(1,Math.round(source.height*ratio));
    soloView.getContext('2d').drawImage(source,0,0,soloView.width,soloView.height);
  }
  function overlayGuide(ctx,x,y,w,h,grid) {
    ctx.save();
    ctx.beginPath();
    ctx.rect(x,y,w,h);
    ctx.clip();
    if (grid) {
      ctx.strokeStyle='rgba(255,255,255,.8)';
      for (const k of [1/3,2/3]) {
        ctx.beginPath();
        ctx.moveTo(x+w*k,y);ctx.lineTo(x+w*k,y+h);
        ctx.moveTo(x,y+h*k);ctx.lineTo(x+w,y+h*k);
        ctx.stroke();
      }
    }
    ctx.restore();
  }
  function drawMask(ctx,x,y,w,h) {
    if (!settings.maskOverlay) return;
    const layer = selectedLayer();
    const source = layer && editor.getLayerMaskCanvas(layer.id);
    if (!source) return;
    if (source !== drawMask.source || layer.maskRev !== drawMask.revision) {
      const mini = canvasOf(Math.min(source.width,512),Math.min(source.height,512));
      const g = mini.getContext('2d');
      g.drawImage(source,0,0,mini.width,mini.height);
      const pixels = g.getImageData(0,0,mini.width,mini.height);
      for(let i=0;i<pixels.data.length;i+=4) {
        const value = pixels.data[i];
        pixels.data.set([235,42,67,Math.round((255-value)*.55)],i);
      }
      g.putImageData(pixels,0,0);
      drawMask.source = source;
      drawMask.revision = layer.maskRev;
      drawMask.preview = mini;
    }
    ctx.drawImage(drawMask.preview,x,y,w,h);
  }
  window.MTWorkspace = {
    cropGuide(ctx,x,y,w,h) { if(settings.cropGrid) overlayGuide(ctx,x,y,w,h,true); },
    drawMask
  };
  const adjustTools = section('取样与曲线',
    button('从预览取色', () => { requireImage(); picking = true;setStatus('点击预览画布取色，Esc 取消'); }),
    button('重置当前曲线通道', () => {
      requireImage();
      const channel = curveState.channel;
      curveState.points[channel] = [[0,0],[255,255]];
      applyCurves();drawCurve();checkpoint('重置当前曲线');
    }));
  const adjustClipboard = {};
  adjustTools.append(button('复制本层调节', () => {
    requireImage();
    adjustClipboard.value=editor.getAdjust();setStatus('已复制调节参数');
  }),button('粘贴调节', () => {
    requireImage();
    if(!adjustClipboard.value)throw Error('请先复制调节');
    editor.beginOp('粘贴调节');
    editor.setAdjust(adjustClipboard.value);
    editor.endOp();afterOp('已粘贴调节');
  }));
  attach('adjust',adjustTools);
  const canvasW=el('input','',{type:'number',min:'1',placeholder:'宽度','aria-label':'画布宽度'});
  const canvasH=el('input','',{type:'number',min:'1',placeholder:'高度','aria-label':'画布高度'});
  const anchor=el('select','',{'aria-label':'画布锚点'});
  ['左上','上方','右上','左侧','居中','右侧','左下','下方','右下'].forEach((title,i)=>
    anchor.append(el('option',title,{value:String(i)})));
  anchor.value='4';
  attach('geometry',section('裁剪参考线',toggle('cropGrid','显示三分线',drawOverlay)));
  attach('geometry',section('画布边界',canvasW,canvasH,anchor,
    button('使用当前尺寸',()=>{
      requireImage();
      const size=imgSize();
      canvasW.value=size.w;canvasH.value=size.h;
    }),
    button('调整画布',()=>{
      requireImage();
      const i=Number(anchor.value);
      if(editor.resizeCanvas(Number(canvasW.value),Number(canvasH.value),(i%3)/2,Math.floor(i/3)/2))
        afterOp('已调整画布边界');
    })));
  let levelStart, leveling=false;
  attach('geometry',section('水平校正',
    button('点击水平参考线的两端',()=>{
      requireImage();levelStart=null;leveling=true;
      setStatus('在预览上选择水平参考线的起点和终点，Esc 取消');
    })));
  $('#stage').addEventListener('pointerdown',event=>{
    if(!leveling || picking || !hasImg())return;
    const point=toImage(event),size=imgSize();
    if(point.x<0||point.y<0||point.x>size.w||point.y>size.h)return;
    event.preventDefault();event.stopPropagation();
    if(!levelStart) {levelStart=point;setStatus('已记录起点，请选择终点');return;}
    const dx=point.x-levelStart.x,dy=point.y-levelStart.y;
    if(Math.hypot(dx,dy)<5){setStatus('两点距离太短，请再选择终点');return;}
    leveling=false;
    try {
      const degrees=(Math.atan(dy/dx)*180)/Math.PI;
      if(editor.rotateAngle(-degrees))afterOp('已完成水平校正');
      else setStatus('参考线已水平');
    } catch(error){setStatus(error.message);}
  },true);
  document.addEventListener('keydown',event=>{
    if(event.key==='Escape'&&leveling){leveling=false;levelStart=null;setStatus('已取消水平校正');}
  });

  let copiedMask;
  attach('layers',section('蒙版剪贴板',
    button('复制当前蒙版',()=>{
      requireImage();
      const src=editor.getLayerMaskCanvas(editor.getMaskTarget() ?? selectedLayer().id);
      if(!src)throw Error('当前图层没有蒙版');
      copiedMask=canvasOf(src.width,src.height);
      copiedMask.getContext('2d').drawImage(src,0,0);
      setStatus('已复制蒙版');
    }),
    button('粘贴并适配当前尺寸',()=>{
      requireImage();
      if(!copiedMask)throw Error('请先复制蒙版');
      if(editor.pasteLayerMask(copiedMask))afterOp('已粘贴蒙版');
    })));
  const density=el('input','',{type:'number',min:0,max:100,'aria-label':'蒙版密度'});
  const feather=el('input','',{type:'number',min:0,max:32,'aria-label':'蒙版羽化半径'});
  const clip=el('input','',{type:'checkbox'});
  const tag=el('input','',{type:'color','aria-label':'图层颜色标记'});
  function labeled(text,input) {
    const label=el('label',text+' ',{class:'field'});
    label.append(input);
    return label;
  }
  function setPresentation(key,value) {
    requireImage();
    if(editor.setLayerPresentation(key,value))afterOp('已更新图层外观');
    else refreshPresentation();
  }
  function refreshPresentation() {
    const layer=hasImg() && selectedLayer();
    density.disabled=feather.disabled=!layer?.hasMask;
    density.value=layer?.maskDensity ?? 100;
    feather.value=layer?.maskFeather ?? 0;
    clip.checked=!!layer?.clipped;
    clip.disabled=!layer || editor.getActiveLayerIndex()===0;
    tag.value=layer?.colorTag || '#8095b0';
  }
  clip.onchange=()=>setPresentation('clipped',clip.checked);
  tag.onchange=()=>setPresentation('colorTag',tag.value);
  attach('layers',section('图层外观',
    labeled('剪贴到最近的下方像素层',clip),
    labeled('颜色标记',tag),button('移除颜色标记',()=>setPresentation('colorTag','')),
    labeled('蒙版密度 %',density),labeled('蒙版羽化 px',feather),
    button('应用蒙版参数',()=>{
      const values=[Number(density.value),Number(feather.value)];
      if(!density.value||!feather.value||values[0]<0||values[0]>100||values[1]<0||values[1]>32)throw Error('密度应在 0 到 100，羽化应在 0 到 32');
      setPresentation('maskDensity',values[0]);
      setPresentation('maskFeather',values[1]);
    })));
  const searchLayer = el('input','',{type:'search',placeholder:'筛选图层名称','aria-label':'筛选图层名称'});
  const matches = el('div','',{class:'workspace-list'});
  const renderMatches = () => {
    matches.replaceChildren();
    if (!searchLayer.value.trim() || !hasImg()) return;
    const term = searchLayer.value.toLocaleLowerCase();
    editor.getLayers().forEach((layer,index) => {
      if (layer.name.toLocaleLowerCase().includes(term))
        matches.append(button(layer.name,()=>{
          editor.setActiveLayer(index);onActiveLayerPicked();
        }));
    });
  };
  function onActiveLayerPicked() {
    syncUIFromEngine();
    drawOverlay();
  }
  searchLayer.oninput = renderMatches;
  attach('layers',section('图层检查',
    searchLayer,matches,button('切换当前像素层独显',()=>{
      requireImage();
      if(!solo && selectedLayer().kind!=='pixel')throw Error('请先选择像素图层');
      solo=!solo;updateSolo();
      setStatus(solo?'正在独显当前图层，导出仍使用完整文档':'已恢复全部图层预览');
    }),toggle('maskOverlay','显示红色蒙版覆盖',drawOverlay),
    button('导出当前层 PNG', async () => {
      requireImage();
      const canvas = editor.renderLayerCanvas(selectedLayer().id);
      if (!canvas) throw Error('请选中像素图层');
      const name = selectedLayer().name.replace(/[\\/:*?"<>|]/g,'_');
      downloadBlob(await png(canvas),name+'.png');
      setStatus('已请求下载图层');
    })));
  attach('select',section('透明度选区',
    button('按当前层透明度选区', () => {
      requireImage();
      const source = editor.getLayerCanvas(selectedLayer().id);
      if (!source) throw Error('请选中像素图层');
      const alpha = new Uint8Array(source.width*source.height);
      const ctx = source.getContext('2d');
      for(let y=0;y<source.height;y+=128){
        const rows=Math.min(128,source.height-y);
        const data=ctx.getImageData(0,y,source.width,rows).data;
        for(let i=3;i<data.length;i+=4)alpha[y*source.width+(i-3)/4]=data[i];
      }
      editor.selSetMask(alpha);drawOverlay();setStatus('已按图层透明度创建选区');
    })));

  let savedSelection;
  attach('select',section('暂存选区',
    button('暂存当前选区',()=>{
      requireImage();
      const mask=editor.selGetMask();
      if(!mask) throw Error('请先建立选区');
      savedSelection={mask,version:docVersion,...imgSize()};
      setStatus('已暂存选区');
    }),
    ...Object.entries({'恢复':(_,b)=>b,'相加':Math.max,'相减':(a,b)=>Math.max(0,a-b),'相交':Math.min}).map(([label,combine])=>
      button(label,()=>{
        requireImage();
        const {w,h}=imgSize();
        if(savedSelection?.version!==docVersion || savedSelection.w!==w || savedSelection.h!==h)
          throw Error('没有与当前文档尺寸匹配的暂存选区');
        const mask=editor.selGetMask()||new Uint8Array(w*h);
        for(let i=0;i<mask.length;i++)mask[i]=combine(mask[i],savedSelection.mask[i]);
        editor.selSetMask(mask);
        drawOverlay();
      })),
    button('平滑选区边缘',()=>{
      requireImage();
      const mask=editor.selGetMask();
      if(!mask) throw Error('请先建立选区');
      const {w,h}=imgSize();
      editor.selSetMask(MTSelection.feather(mask,w,h,1));
      drawOverlay();
    })));
  const beforeLabel=el('input','',{type:'text',value:'原图',maxlength:'40','aria-label':'原图片标签'});
  const afterLabel=el('input','',{type:'text',value:'编辑后',maxlength:'40','aria-label':'编辑后图片标签'});
  async function comparison() {
    requireImage();
    const panels=[editor.getOriginal(),editor.renderFullCanvas()];
    const output=canvasOf(2048,780);
    const ctx=output.getContext('2d');
    ctx.fillStyle='#f4f4f2';ctx.fillRect(0,0,2048,780);
    panels.forEach((canvas,index)=>{
      const x=index*1024;
      const scale=Math.min(980/canvas.width,700/canvas.height);
      const w=canvas.width*scale,h=canvas.height*scale;
      ctx.drawImage(canvas,x+(1024-w)/2,54+(700-h)/2,w,h);
      ctx.fillStyle='#1e2838';ctx.font='24px sans-serif';
      ctx.fillText(index ? afterLabel.value : beforeLabel.value,x+24,36,950);
    });
    downloadBlob(await png(output),'meowtu-before-after.png');
    setStatus('已请求下载对比图');
  }
  const originalHist = el('canvas','',{width:'360',height:'126',role:'img','aria-label':'原图与当前图亮度直方图'});
  function histogram() {
    requireImage();
    const scratch=canvasOf(180,180), ctx=scratch.getContext('2d');
    const chart=originalHist.getContext('2d');
    chart.fillStyle='#172034';chart.fillRect(0,0,360,126);
    [editor.getOriginal(),editorCanvas].forEach((source,index)=>{
      ctx.clearRect(0,0,180,180);ctx.drawImage(source,0,0,180,180);
      const histogram=new Uint32Array(256), data=ctx.getImageData(0,0,180,180).data;
      for(let i=0;i<data.length;i+=4)
        if(data[i+3]) histogram[Math.round(.2126*data[i]+.7152*data[i+1]+.0722*data[i+2])]++;
      const max=Math.max(1,...histogram);
      chart.strokeStyle=index?'#f5c16c':'#78baff';chart.beginPath();
      histogram.forEach((count,i)=>chart.lineTo(i*359/255,121-count*116/max));
      chart.stroke();
    });
  }
  attach('adjust',section('前后对比',
    beforeLabel,afterLabel,button('下载并排对比图',comparison),
    button('刷新直方图 · 蓝色为原图',histogram),originalHist));
  const brushColor = () => {
    if(!sampledColor) throw Error('请先在调节页取色');
    $('#inBrushColor').value=sampledColor;
  };
  attach('brush',section('取样色',button('把取样色设为画笔颜色',brushColor)));
  attach('text',section('文字工具',button('用取样颜色设置文字颜色',()=>{
    if(!sampledColor) throw Error('请先在调节页取色');
    $('#inTextColor').value = sampledColor;
  })));
  const tint = {checker:'', white:'#fff', black:'#222'};
  const background = el('select','',{'aria-label':'透明画布背景'});
  for(const [key,name] of Object.entries({checker:'棋盘格',white:'白色',black:'深色'}))
    background.append(el('option',name,{value:key}));
  background.value = settings.background || 'checker';
  const applyBackground = () => {
    editorCanvas.style.background = tint[background.value] || '';
  };
  background.onchange = () => { settings.background=background.value;save();applyBackground(); };
  applyBackground();
  attach('layers',section('透明边缘背景',background));
  const out = $('#expScale');
  for (const width of [640,1080,1920,2560])
    out.append(el('option','宽 '+width+' px',{value:'preset:'+width}));
  async function multipleSizes() {
    requireImage();
    const source=editor.renderFullCanvas(), items=[];
    const dimensions=[640,1080,1920].filter(width=>width<=source.width);
    if(!dimensions.length)dimensions.push(source.width);
    for(const width of dimensions) {
      const height=Math.max(1,Math.round(width*source.height/source.width));
      const canvas=canvasOf(width,height), ctx=canvas.getContext('2d');
      ctx.imageSmoothingQuality='high';
      ctx.drawImage(source,0,0,width,height);
      items.push({name:'meowtu-'+width+'x'+height+'.png',blob:await png(canvas)});
    }
    downloadBlob(await MTArchive.zip(items),'meowtu-多尺寸.zip');
    setStatus('已请求下载多尺寸 PNG ZIP');
  }
  attach('geometry',section('多尺寸 PNG',button('打包 640、1080、1920 px',multipleSizes),
    el('p','尺寸按宽度计算。小图不会放大。',{class:'hint'})));
  const comparePosition = Number(settings.comparePosition);
  if(Number.isFinite(comparePosition) && comparePosition>0 && comparePosition<1) cmpPos=comparePosition;
  cmpBar.tabIndex=0;
  cmpBar.setAttribute('role','slider');
  cmpBar.setAttribute('aria-label','前后对比分界线');
  cmpBar.setAttribute('aria-valuemin','2');
  cmpBar.setAttribute('aria-valuemax','98');
  cmpBar.setAttribute('aria-valuenow',String(Math.round(cmpPos*100)));
  cmpBar.onkeydown = event => {
    const direction = {ArrowLeft:-1,ArrowRight:1}[event.key];
    if(!direction)return;
    event.preventDefault();
    setComparePos(cmpPos + direction*.02);
    window.MTWorkspace.saveCompare();
  };
  window.MTWorkspace.saveCompare = () => {
    settings.comparePosition = cmpPos;
    save();
  };
  cmpBar.addEventListener('pointerup',window.MTWorkspace.saveCompare);
  document.addEventListener('keydown',event => {
    if (event.key === 'Escape' && picking) {picking=false;readout.hidden=true;}
    if (currentTab !== 'brush' || paintToolIsShape() || /INPUT|TEXTAREA|SELECT/.test(event.target.tagName) ||
        event.target.isContentEditable || event.ctrlKey || event.metaKey || event.altKey) return;
    if (!['[',']'].includes(event.key)) return;
    const input = $('#brushSliders input[type="range"]');
    if (!input) return;
    event.preventDefault();
    if (event.key === '[') input.stepDown(2);
    else input.stepUp(2);
    input.dispatchEvent(new Event('input',{bubbles:true}));
  });
  refreshPresentation();
  editor?.on('state',()=>{
    refreshPresentation();
    renderMatches();
    if(solo)requestAnimationFrame(updateSolo);
    if (settings.maskOverlay) requestAnimationFrame(drawOverlay);
  });
})();

