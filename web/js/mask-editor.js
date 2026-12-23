'use strict';

(() => {
  const root = $('#maskWorkspace');
  if (!editor || !root) return;
  const tools = [
    ['brush','画笔','拖动涂抹，按住 Alt 擦除。用 [ 和 ] 调整直径。'],
    ['linear','线性渐变','从效果最强的一侧拖向要淡出的一侧。'],
    ['radial','径向渐变','拖出椭圆。效果从中心向外淡出。'],
    ['color','颜色范围','点击一种颜色，选中全图与它相近的区域。'],
    ['luminance','亮度范围','点击一处亮度，选中全图亮度相近的区域。'],
    ['rect','矩形','拖出矩形范围。'],
    ['ellipse','椭圆','拖出椭圆范围。'],
    ['lasso','套索','沿边缘画一圈，松手闭合范围。']
  ];
  const make = (tag,text='',attrs={}) => {
    const node=document.createElement(tag);
    node.textContent=text;
    for (const [name,value] of Object.entries(attrs)) node.setAttribute(name,value);
    return node;
  };
  const button = (text,action,css='cell-btn') => {
    const node=make('button',text,{type:'button',class:css});
    node.onclick=action;
    return node;
  };
  const labeled = (text,control) => {
    const label=make('label',text,{class:'field'});
    label.append(control);
    return label;
  };
  const range = (name,min,max,value,step=1) => make('input','',
    {type:'range','aria-label':name,min,max,value,step});
  const group=(className,...nodes)=>{
    const node=make('div','',{class:className});
    node.append(...nodes);
    return node;
  };

  const list=make('div','',{class:'mask-list','aria-label':'调整蒙版'});
  const empty=make('p','选择下方工具，在照片上建立第一个蒙版。',{class:'hint'});
  const overlayToggle=make('input','',{type:'checkbox',checked:''});
  const operations=group('mask-operations');
  let operation='replace';
  function chooseOperation(value){
    operation=value;
    for(const item of operations.children)
      item.setAttribute('aria-pressed',String(item.dataset.op===value));
  }
  for(const [value,label] of [['add','＋ 添加'],['subtract','− 减去'],['intersect','相交'],['replace','替换']]){
    const item=button(label,()=>{
      chooseOperation(value);
      if(!chosen)toolButtons.get('brush').click();
      showRange();
      drawOverlay();
    });
    item.dataset.op=value;
    operations.append(item);
  }
  const toolHint=make('p','选择工具后在画布上划出范围。',{class:'hint','aria-live':'polite'});
  const size=range('画笔直径',4,320,60);
  const hardness=range('画笔硬度',0,100,55);
  const tolerance=range('范围容差',4,155,38);
  const brushOptions=group('mask-tool-options',labeled('直径',size),labeled('硬度',hardness));
  const rangeOptions=group('mask-tool-options',labeled('容差',tolerance));
  const toolButtons=new Map();
  let chosen=null, gesture=null, hover=null, activeId=null, listSignature='', preview=null;
  let moveMode=false, moveBox=null, moveDrag=null;
  const maskRows=()=>editor.getLayers().filter(layer=>layer.kind==='adj' && layer.hasMask);
  const current=()=>editor.getLayers()[editor.getActiveLayerIndex()];
  const local=()=>current()?.id===activeId && maskRows().find(layer=>layer.id===activeId);
  let manualNew=false;
  let autoHidden=false;
  function previewEffect(){
    if(overlayToggle.checked){
      autoHidden=true;
      overlayToggle.checked=false;
      drawOverlay();
    }
  }
  function showRange(){
    if(autoHidden)overlayToggle.checked=true;
    autoHidden=false;
  }

  function clearTool() {
    if(moveDrag){moveBox=moveDrag.orig;syncMoveInputs();}
    chosen=null;gesture=null;hover=null;moveMode=false;moveBox=null;moveDrag=null;
    moveButton.setAttribute('aria-pressed','false');
    moveButton.textContent='移动/缩放蒙版';
    toolHint.textContent='选择工具后在画布上划出范围。';
    for(const item of toolButtons.values())item.setAttribute('aria-pressed','false');
    brushOptions.hidden=rangeOptions.hidden=true;
    if(mode==='mask')setMode('browse');
    drawOverlay();
  }
  function selectMask(id) {
    clearTool();
    if(page===0 || page===3)showRange();
    else previewEffect();
    activeId=id;
    manualNew=false;
    editor.setActiveLayer(editor.getLayers().findIndex(layer=>layer.id===id));
    syncUIFromEngine();
    chooseOperation('add');
    refreshMaskPanel();
    if(page===3 && bounds)moveButton.click();
    revealControls();
  }
  const newMask=button('新建蒙版',()=>{
    if(!hasImg()){setStatus('先打开一张图片');return;}
    clearTool();
    if(manualNew){
      manualNew=false;
      refreshMaskPanel();
      return;
    }
    activeId=null;
    showRange();
    manualNew=true;
    chooseOperation('replace');
    toolHint.textContent='选择一种工具，在画布上建立新蒙版。';
    refreshMaskPanel();
    showPage(0);
  },'mini-btn');
  const toolGrid=group('mask-tool-grid');
  for (const [id,label,hint] of tools) {
    const item=button(label,()=>{
      if(!hasImg()){setStatus('先打开一张图片');return;}
      if(chosen===id && mode==='mask' && !autoHidden){clearTool();return;}
      clearTool();
      showRange();
      for(const entry of toolButtons.values())entry.setAttribute('aria-pressed',String(entry===item));
      chosen=id;gesture=null;moveMode=false;moveBox=null;
      toolHint.textContent=hint;
      brushOptions.hidden=id!=='brush';
      rangeOptions.hidden=!['color','luminance'].includes(id);
      setMode('mask');
      overlay.style.cursor='crosshair';
      drawOverlay();
    });
    item.setAttribute('aria-pressed','false');
    item.dataset.maskTool=id;
    toolButtons.set(id,item);
    toolGrid.append(item);
  }
  overlayToggle.onchange=()=>{autoHidden=false;drawOverlay();};
  const overlayLabel=labeled('显示蒙版覆盖（O）',overlayToggle);
  overlayLabel.classList.add('mask-overlay-toggle');
  const rename=make('input','',{type:'text',maxlength:48,'aria-label':'蒙版名称'});
  const renameButton=button('改名',()=>{if(local() && editor.renameLayer(rename.value))afterOp('已重命名蒙版');},'mini-btn');
  rename.onkeydown=event=>{if(event.key==='Enter')renameButton.click();};
  const drawPane=group('mask-draw');
  const tonePane=group('mask-edit-controls');
  const fillPane=group('mask-edit-controls');
  const movePane=group('mask-edit-controls');
  const panes=[drawPane,tonePane,fillPane,movePane];
  let page=0;
  const shortcuts=group('mask-shortcuts');
  const sliders=new Map();
  const feather=range('蒙版羽化',0,32,0);
  feather.onchange=()=>{
    if(local() && editor.setLayerPresentation('maskFeather',Number(feather.value)))afterOp('已调整羽化');
  };
  const strength=range('蒙版效果强度',0,100,100);
  strength.oninput=()=>{if(local()){previewEffect();editor.setLayerOpacity(Number(strength.value)/100);bumpChange();}};
  strength.onchange=()=>checkpoint('蒙版效果强度');
  const fillColor=make('input','',{type:'color',value:'#438acc','aria-label':'填充颜色'});
  const fillOpacity=range('填充不透明度',0,100,40);
  let shownFill='';
  const maskSettings=make('details','',{class:'mask-settings'});
  maskSettings.append(make('summary','蒙版管理'),group('mask-rename',rename,renameButton),
    button('删除蒙版',()=>{
      if(local() && editor.deleteLayer())afterOp('已删除蒙版');
    }));
  const numInput=(label)=>make('input','',{type:'number','aria-label':label,step:1});
  const moveX=numInput('蒙版 X'),moveY=numInput('蒙版 Y'),moveW=numInput('蒙版宽'),moveH=numInput('蒙版高');
  let boundsSource=null,boundsRev=null,bounds=null;
  function syncMoveInputs(){
    const box=moveBox||bounds;
    for(const [input,key] of [[moveX,'x'],[moveY,'y'],[moveW,'w'],[moveH,'h']]){
      input.value=box ? Math.round(box[key]) : '';
    }
  }
  const moveButton=button('移动/缩放蒙版',()=>{
    if(moveMode){clearTool();return;}
    if(!local()||!bounds){setStatus('当前蒙版没有可移动的范围');return;}
    clearTool();
    showRange();
    moveBox={...bounds};
    moveMode=true;
    moveButton.setAttribute('aria-pressed','true');
    moveButton.textContent='完成移动/缩放';
    setMode('mask');overlay.style.cursor='move';
    syncMoveInputs();drawOverlay();
    toolHint.textContent='拖动框内移动，拖动边角缩放，Esc 取消当前拖动。';
    setStatus(toolHint.textContent);
  });
  const invert=button('反相',()=>{
      if(!local())return;
      const coverage=editor.getMaskCoverage(activeId,undefined,undefined,true);
      if(editor.editLocalMask(activeId,MTSelection.invert(coverage),'replace'))afterOp('已反相蒙版');
    });
  const rangeActions=group('mask-area-actions',moveButton,invert);
  function measured(label,input,unit){
    const row=labeled(label,input);
    const output=make('output');
    const sync=()=>{output.value=input.value+unit;};
    input.addEventListener('input',sync);
    row.append(output);
    sync();
    return row;
  }
  brushOptions.replaceChildren(measured('直径',size,'px'),measured('硬度',hardness,'%'));
  rangeOptions.replaceChildren(measured('容差',tolerance,''));
  const featherRow=measured('羽化',feather,'px');
  const strengthRow=measured('效果强度',strength,'%');
  tonePane.append(strengthRow);
  for(const key of ['exposure','brightness','contrast','highlights','shadows','temperature','tint','saturation','clarity']){
    const param=ADJUST.find(item=>item.key===key);
    const control=range(param.label,param.min,param.max,0,param.step);
    const output=make('output','0');
    const label=labeled(param.label,control);
    label.append(output);
    control.oninput=()=>{
      if(!local())return;
      previewEffect();
      editor.setAdjust({[key]:Number(control.value)},{local:true});
      bumpChange();
    };
    control.onchange=()=>{checkpoint('局部调色');syncUIFromEngine();};
    label.ondblclick=event=>{
      if(event.target===control || !local())return;
      editor.setAdjust({[key]:0},{local:true});bumpChange();checkpoint('重置局部调色');syncUIFromEngine();
    };
    tonePane.append(label);
    sliders.set(key,[control,output,param.step]);
  }
  tonePane.append(button('重置局部调色',()=>{
    if(!local())return;
    previewEffect();
    editor.setAdjust(Object.fromEntries([...sliders.keys()].map(key=>[key,0])),{local:true});
    checkpoint('重置局部调色');
    afterOp('已重置当前蒙版的调色');
  }));
  fillPane.append(
    labeled('颜色',fillColor),measured('不透明度',fillOpacity,'%'),
    group('mask-area-actions',
      button('应用填充',()=>{if(local() && editor.setLocalMaskFill(fillColor.value,Number(fillOpacity.value)/100)){previewEffect();afterOp('已填充蒙版范围');}}),
      button('移除填充',()=>{if(local()?.maskFill && editor.setLocalMaskFill(null)){previewEffect();afterOp('已移除填充');}})));
  movePane.append(
    make('p','拖动框内移动，拖动边角缩放。按 Esc 取消当前拖动。',{class:'hint'}),
    make('h3','位置与尺寸（像素）'),
    group('mask-move-nums',
      labeled('X',moveX),labeled('Y',moveY),labeled('宽',moveW),labeled('高',moveH)),
    button('按数值应用位置大小',()=>{
      if(!local())return;
      const box=bounds;if(!box){setStatus('没有可移动的范围');return;}
      const [nx,ny,nw,nh]=[moveX,moveY,moveW,moveH].map(input=>input.valueAsNumber);
      if(![nx,ny,nw,nh].every(Number.isFinite)||nw<2||nh<2){setStatus('位置/大小数值无效');return;}
      if(editor.transformMask(activeId,nx-box.x,ny-box.y,nw/box.w,nh/box.h,box.x,box.y)){
        afterOp('已移动/缩放蒙版');drawOverlay();
      }else setStatus('位置大小没有变化');
    }));
  drawPane.append(operations,toolGrid,brushOptions,rangeOptions,toolHint,rangeActions,featherRow);
  root.append(group('mask-heading',make('h2','蒙版'),newMask),list,empty,
    shortcuts,overlayLabel,...panes,maskSettings);

  function renderPage(index){
    page=index;
    panes.forEach((pane,i)=>{
      pane.hidden=i!==page;
      shortcuts.children[i].setAttribute('aria-pressed',String(i===page));
    });
    if(page===3)movePane.prepend(rangeActions);
    else drawPane.insertBefore(rangeActions,featherRow);
  }
  function revealControls(){
    const scroller=$('.tab-pages');
    if(!shortcuts.hidden && scroller.clientHeight<420){
      const top=shortcuts.getBoundingClientRect().top-scroller.getBoundingClientRect().top;
      scroller.scrollTop+=top;
    }
  }
  function showPage(index){
    clearTool();
    renderPage(index);
    if(index===1||index===2)previewEffect();
    else showRange();
    if(index===3 && bounds)moveButton.click();
    $('.tab-pages').scrollTop=0;
    revealControls();
    drawOverlay();
  }
  for(const [index,text] of ['绘制','调色','填充','位置'].entries()){
    const tab=button(text,()=>showPage(index));
    tab.dataset.maskPage=index;
    shortcuts.append(tab);
  }
  renderPage(0);
  brushOptions.hidden=rangeOptions.hidden=true;

  let thumbnailSources=[];
  function refreshMaskPanel() {
    const rows=maskRows(), layer=current();
    if(!manualNew){
      const nextId=layer?.hasMask && layer.kind==='adj' ? layer.id : null;
      if(nextId!==activeId && activeId!==null){
        clearTool();
        chooseOperation(nextId===null?'replace':'add');
      }
      activeId=nextId;
    }
    const selected=local();
    const signature=JSON.stringify(rows.map(row=>[row.id,row.name,row.visible,row.maskRev,row.id===activeId]));
    const sources=rows.map(row=>editor.getLayerMaskCanvas(row.id));
    if(signature!==listSignature || sources.some((source,i)=>source!==thumbnailSources[i])){
      thumbnailSources=sources;
      listSignature=signature;
      list.replaceChildren();
      for(const row of rows.slice().reverse()){
        const select=button(row.name,()=>selectMask(row.id),'mask-item-name');
        select.setAttribute('aria-pressed',String(row.id===activeId));
        const thumb=make('canvas','',{width:56,height:40,'aria-hidden':'true'});
        thumb.getContext('2d').drawImage(editor.getLayerMaskCanvas(row.id),0,0,56,40);
        select.prepend(thumb);
        const visibility=button(row.visible?'隐藏':'显示',()=>{
          const index=editor.getLayers().findIndex(item=>item.id===row.id);
          if(editor.setLayerVisibleAt(index,!row.visible))afterOp(row.visible?'已隐藏蒙版':'已显示蒙版');
        },'mini-btn');
        visibility.setAttribute('aria-label',(row.visible?'隐藏':'显示')+' '+row.name);
        list.append(group('mask-item',select,visibility));
      }
    }
    newMask.textContent=manualNew?'取消新建':'＋ 新建蒙版';
    empty.textContent=manualNew?'选择工具，在画布上画出新范围。':'选一个工具，在照片上画出要调整的范围。';
    empty.hidden=!!rows.length && !manualNew;
    operations.hidden=rangeActions.hidden=featherRow.hidden=maskSettings.hidden=shortcuts.hidden=!selected;
    if(!selected){
      chooseOperation('replace');
      if(page!==0)renderPage(0);
    }
    if(selected) {
      if(document.activeElement!==rename)rename.value=selected.name;
      feather.value=selected.maskFeather || 0;
      strength.value=Math.round(selected.opacity*100);
      featherRow.querySelector('output').value=feather.value+'px';
      strengthRow.querySelector('output').value=strength.value+'%';
      const fill=selected.maskFill;
      const fillKey=JSON.stringify([selected.id,fill]);
      if(fillKey!==shownFill){
        shownFill=fillKey;
        fillColor.value=fill?.color ?? '#438acc';
        fillOpacity.value=fill ? Math.round(fill.opacity*100) : 40;
        fillOpacity.dispatchEvent(new Event('input'));
      }
      // 调色也会触发 state，只有蒙版像素变化时才需要重新扫描整幅图。
      const source=editor.getLayerMaskCanvas(activeId);
      if(source!==boundsSource || selected.maskRev!==boundsRev){
        boundsSource=source;
        boundsRev=selected.maskRev;
        bounds=editor.maskBBox(activeId);
        moveDrag=null;
        if(moveMode && !bounds)clearTool();
        moveBox=moveMode ? bounds : null;
        syncMoveInputs();
      }
      const settings=editor.getAdjust({local:true});
      for(const [key,[control,output,step]] of sliders){
        control.value=settings[key];
        output.value=Number(settings[key]).toFixed(step<1?2:0);
      }
    } else {
      shownFill='';
      boundsSource=bounds=preview=null;
      if(moveMode)clearTool();
    }
    requestAnimationFrame(drawOverlay);
  }
  editor.on('state',refreshMaskPanel);

  function documentPoint(event) {
    const point=toImage(event), {w,h}=imgSize();
    return [Math.max(0,Math.min(w-0.01,point.x)),Math.max(0,Math.min(h-0.01,point.y))];
  }
  function finish(points,action) {
    const tool=chosen;
    if(!tool)return;
    if(tool==='lasso' && points.length<3){setStatus('沿轮廓拖动以建立套索范围');return;}
    const {w,h}=imgSize();
    const opts={size:Number(size.value),hardness:Number(hardness.value)/100,tolerance:Number(tolerance.value)};
    if(tool==='color' || tool==='luminance'){
      const context=editorCanvas.getContext('2d');
      opts.imageData=context.getImageData(0,0,editorCanvas.width,editorCanvas.height);
    }
    try {
      const coverage=MTMaskShapes.build(tool,w,h,points,opts);
      if(!coverage.some(Boolean)){
        setStatus('没有选中像素，请重新划定范围');
        return;
      }
      const target=local();
      if(editor.editLocalMask(target?.id??null,coverage,target ? action : 'replace')){
        manualNew=false;
        activeId=current().id;
        if(!target || action==='replace')chooseOperation('add');
        afterOp(target?'已更新蒙版范围':'已创建蒙版，可调整颜色或填充');
        refreshMaskPanel();
        if(!target)revealControls();
      }else setStatus('蒙版范围没有变化');
    } catch(error){setStatus('无法绘制蒙版：'+error.message);}
  }
  function handlePointer(event) {
    if(moveMode && mode==='mask' && hasImg() && moveBox){
      event.stopImmediatePropagation();
      const point=documentPoint(event);
      const rect=editorCanvas.getBoundingClientRect(), dim=imgSize();
      const radius=event.pointerType==='touch'?18:9;
      const tolX=Math.min(moveBox.w*.24,radius*dim.w/Math.max(1,rect.width));
      const tolY=Math.min(moveBox.h*.24,radius*dim.h/Math.max(1,rect.height));
      if(event.type==='pointerdown'){
        if(event.button!==0||moveDrag)return;
        const b=moveBox;
        const handles=[['nw',b.x,b.y],['n',b.x+b.w/2,b.y],['ne',b.x+b.w,b.y],['e',b.x+b.w,b.y+b.h/2],
          ['se',b.x+b.w,b.y+b.h],['s',b.x+b.w/2,b.y+b.h],['sw',b.x,b.y+b.h],['w',b.x,b.y+b.h/2]];
        const hit=handles.find(([,hx,hy])=>Math.abs(point[0]-hx)<tolX&&Math.abs(point[1]-hy)<tolY);
        if(hit)moveDrag={id:event.pointerId,kind:hit[0],start:point,orig:{...b}};
        else if(point[0]>=b.x&&point[0]<=b.x+b.w&&point[1]>=b.y&&point[1]<=b.y+b.h)
          moveDrag={id:event.pointerId,kind:'move',start:point,orig:{...b}};
        if(moveDrag){showRange();overlay.setPointerCapture(event.pointerId);}
      }else if(event.type==='pointermove'&&moveDrag?.id===event.pointerId){
        const dx=point[0]-moveDrag.start[0],dy=point[1]-moveDrag.start[1],o=moveDrag.orig,k=moveDrag.kind;
        let b={...o};
        if(k==='move'){b.x=o.x+dx;b.y=o.y+dy;}
        else{
          if(k.includes('e'))b.w=Math.max(2,o.w+dx);
          if(k.includes('s'))b.h=Math.max(2,o.h+dy);
          if(k.includes('w')){b.x=Math.min(o.x+o.w-2,o.x+dx);b.w=o.w-(b.x-o.x);}
          if(k.includes('n')){b.y=Math.min(o.y+o.h-2,o.y+dy);b.h=o.h-(b.y-o.y);}
        }
        moveBox=b;syncMoveInputs();
      }else if(moveDrag?.id===event.pointerId){
        const o=moveDrag.orig,b=moveBox;moveDrag=null;
        if(event.type==='pointerup'&&editor.transformMask(activeId,b.x-o.x,b.y-o.y,b.w/o.w,b.h/o.h,o.x,o.y)){
          afterOp('已移动/缩放蒙版');
        }else {moveBox=o;syncMoveInputs();}
      }
      drawOverlay();return;
    }
    if(mode!=='mask' || !chosen || !hasImg())return;
    event.stopImmediatePropagation();
    if(event.type==='pointerdown'){
      if(event.button!==0 || gesture)return;
      const rect=editorCanvas.getBoundingClientRect();
      if(event.clientX<rect.left || event.clientX>rect.right || event.clientY<rect.top || event.clientY>rect.bottom)return;
      const point=documentPoint(event);
      showRange();
      const action=event.altKey && local()?'subtract':operation;
      if(['color','luminance'].includes(chosen)){finish([point],action);return;}
      hover=point;
      gesture={id:event.pointerId,points:[point],action};
      overlay.setPointerCapture(event.pointerId);
    }else if(event.type==='pointermove'){
      hover=documentPoint(event);
      if(gesture?.id===event.pointerId){
        if(chosen==='brush'||chosen==='lasso')gesture.points.push(hover);
        else gesture.points[1]=hover;
      }
    }else if(gesture?.id===event.pointerId){
      const {points,action}=gesture;
      gesture=null;
      if(event.type==='pointerup'){
        const point=documentPoint(event);
        if(chosen==='brush'||chosen==='lasso')points.push(point);
        else points[1]=point;
        finish(points,action);
      }
    }
    drawOverlay();
  }
  for(const event of ['pointerdown','pointermove','pointerup','pointercancel','lostpointercapture'])
    overlay.addEventListener(event,handlePointer,true);
  document.addEventListener('keydown',event=>{
    if(currentTab!=='layers' || document.querySelector('[role=dialog]:not([hidden])') || event.ctrlKey || event.altKey || event.metaKey ||
       event.target?.matches?.('textarea,select,input:not([type=range]),[contenteditable=true]'))return;
    if(event.key.toLowerCase()==='o' && !event.repeat){
      event.preventDefault();
      overlayToggle.click();
      return;
    }
    if(chosen==='brush' && ['[',']'].includes(event.key)){
      event.preventDefault();
      size.value=Number(size.value)+(event.key==='['?-8:8);
      size.dispatchEvent(new Event('input'));
      drawOverlay();
      return;
    }
    if(event.key==='Escape' && currentTab==='layers' && (mode==='mask'||manualNew)){
      if(gesture || moveDrag){
        gesture=null;
        if(moveDrag){moveBox=moveDrag.orig;moveDrag=null;syncMoveInputs();}
        drawOverlay();
        setStatus('已取消本次拖动');
        return;
      }
      clearTool();
      if(manualNew){manualNew=false;refreshMaskPanel();}
      setStatus('已结束绘制，可继续调整蒙版');
    }
  });

  function draw(ctx,x,y,sx,sy,dpr) {
    if(currentTab!=='layers')return;
    const layer=local(), dim=imgSize();
    if(layer && layer.visible && layer.maskEnabled && overlayToggle.checked){
      const key=[layer.id,layer.maskRev,layer.maskDensity,layer.maskFeather,dim.w,dim.h].join('|');
      const source=editor.getLayerMaskCanvas(layer.id);
      if(preview?.key!==key||preview.source!==source){
        const scale=Math.min(1,640/Math.max(dim.w,dim.h));
        const image=document.createElement('canvas');
        image.width=Math.max(1,Math.round(dim.w*scale));
        image.height=Math.max(1,Math.round(dim.h*scale));
        const paint=image.getContext('2d');
        const pixels=paint.createImageData(image.width,image.height);
        const alpha=editor.getMaskCoverage(layer.id,image.width,image.height);
        if(alpha)for(let index=0;index<alpha.length;index++){
          const start=index*4;
          pixels.data[start]=246;pixels.data[start+1]=48;pixels.data[start+2]=77;
          pixels.data[start+3]=alpha[index]*.49;
        }
        paint.putImageData(pixels,0,0);
        preview={key,source,image};
      }
      if(moveDrag){
        const start=moveDrag.orig;
        ctx.save();
        ctx.beginPath();
        ctx.rect(x,y,dim.w*sx,dim.h*sy);
        ctx.clip();
        ctx.translate(x+moveBox.x*sx,y+moveBox.y*sy);
        ctx.scale(moveBox.w/start.w,moveBox.h/start.h);
        ctx.drawImage(preview.image,-start.x*sx,-start.y*sy,dim.w*sx,dim.h*sy);
        ctx.restore();
      }else ctx.drawImage(preview.image,x,y,dim.w*sx,dim.h*sy);
    }
    if(moveMode&&moveBox){
      const b=moveBox;ctx.save();ctx.strokeStyle='#2456a6';ctx.lineWidth=2*dpr;ctx.setLineDash([]);
      ctx.strokeRect(x+b.x*sx,y+b.y*sy,b.w*sx,b.h*sy);ctx.fillStyle='#fff';
      for(const [hx,hy] of [[b.x,b.y],[b.x+b.w/2,b.y],[b.x+b.w,b.y],[b.x+b.w,b.y+b.h/2],[b.x+b.w,b.y+b.h],[b.x+b.w/2,b.y+b.h],[b.x,b.y+b.h],[b.x,b.y+b.h/2]]){
        ctx.beginPath();ctx.rect(x+hx*sx-5*dpr,y+hy*sy-5*dpr,10*dpr,10*dpr);ctx.fill();ctx.stroke();}
      ctx.restore();return;
    }
    if(mode!=='mask')return;
    ctx.save();
    ctx.beginPath();
    ctx.rect(x,y,dim.w*sx,dim.h*sy);
    ctx.clip();
    ctx.strokeStyle='#fff';
    ctx.lineWidth=2*dpr;
    ctx.setLineDash([5*dpr,3*dpr]);
    if(gesture){
      const points=gesture.points,[ax,ay]=points[0],[bx,by]=points.at(-1);
      ctx.beginPath();
      if(chosen==='rect')ctx.rect(x+ax*sx,y+ay*sy,(bx-ax)*sx,(by-ay)*sy);
      else if(chosen==='radial'||chosen==='ellipse')
        ctx.ellipse(x+(ax+bx)*sx/2,y+(ay+by)*sy/2,Math.abs(bx-ax)*sx/2,Math.abs(by-ay)*sy/2,0,0,Math.PI*2);
      else {
        ctx.moveTo(x+ax*sx,y+ay*sy);
        for(const [px,py] of points.slice(1))ctx.lineTo(x+px*sx,y+py*sy);
      }
      ctx.save();
      const removing=gesture.action==='subtract';
      if(chosen==='brush'){
        ctx.setLineDash([]);
        ctx.lineCap=ctx.lineJoin='round';
        ctx.lineWidth=Number(size.value)*sx;
        ctx.strokeStyle=removing?'#27c9e3a0':'#f6304d80';
        ctx.stroke();
      }else{
        if(chosen!=='linear'){
          ctx.fillStyle=removing?'#27c9e352':'#f6304d45';
          ctx.fill('evenodd');
        }
        ctx.stroke();
      }
      ctx.restore();
    }
    if(chosen==='brush' && hover) {
      ctx.beginPath();
      ctx.ellipse(x+hover[0]*sx,y+hover[1]*sy,Number(size.value)*sx/2,Number(size.value)*sy/2,0,0,Math.PI*2);
      ctx.stroke();
    }
    ctx.restore();
  }
  window.MTMaskEditor={draw,stop(){
    clearTool();
    if(manualNew){manualNew=false;refreshMaskPanel();}
  }};
  refreshMaskPanel();

  const presets=$('#sentencePresets');
  const groups=make('select','',{'aria-label':'内置配方分类'});
  const entries=window.MTNLPresets || [];
  for(const name of new Set(entries.map(preset=>preset.group)))
    groups.append(make('option',name,{value:name}));
  const grid=group('sentence-presets');
  const description=make('p','',{class:'hint',hidden:''});
  function clearPreset(){
    description.hidden=true;
    for(const item of grid.children)item.setAttribute('aria-pressed','false');
  }
  $('#nlInput').addEventListener('input',clearPreset);
  function showPresets() {
    clearPreset();
    grid.replaceChildren();
    for(const preset of entries.filter(item=>item.group===groups.value)){
      const item=button(preset.name,()=>{
        clearPreset();
        item.setAttribute('aria-pressed','true');
        $('#nlInput').value=preset.text;
        description.textContent=preset.description;
        description.hidden=false;
        nlDescribe();
      });
      item.title=preset.description;
      item.setAttribute('aria-pressed','false');
      grid.append(item);
    }
  }
  groups.onchange=showPresets;
  showPresets();
  presets.append(labeled('内置效果',groups),grid,description);
})();
