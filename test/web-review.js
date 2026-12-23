// 浏览器回归测试。由临时测试页在 app.js 后加载。
(async()=>{
 const checks=[];
 function assert(v,label){if(!v) throw Error(label);checks.push(label);}
 const report=msg=>{document.body.dataset.result=msg;console.log(msg)};
 try{
 const parse=MTNL.parseInstruction;
 for(const t of ['去掉水印','去掉背景','黑白上色','黑白照片上色','取消背景虚化','背景不要虚化','不要太暗','不要提亮','不要虚化背景','恢复人物亮度','取消美白'])
   assert(!parse(t).ops.length,t);
 for(const [t,v,a] of [['亮度-20',-20,false],['亮度设为-30',-30,true],['亮度设为100',100,true],['亮度+20',20,false],['亮度降低到20',20,true],['亮度提高到50',50,true],['曝光设为2',2,true]]){
   const r=parse(t);assert(r.ops.length===1&&r.ops[0].absolute===a&&r.ops[0].delta===v,t);
 }
 assert(MTNLEdit.plan(parse('曝光调到1.5')).absolutes.exposure===1.5,'EV');
 $('#nlInput').value='<b>测试标记</b>';nlDescribe();assert(!$('#nlRead b')&&$('#nlRead').textContent.includes('<b>'),'text');
 assert(!MTSelection.rect(5,1,0,0,-1,1).some(Boolean),'rect');
 const cube='LUT_3D_SIZE 2\n'+'0 0 0\n'.repeat(8);
 MTLut.parseCube(cube);
 for(const bad of [cube.replace('2','2abc'), 'LUT_3D_INPUT_RANGE -1 1\n'+cube,cube.replace('0 0 0','-1 0 2')]){
   let ok=false;try{MTLut.parseCube(bad)}catch(e){ok=true}assert(ok,'lut');
 }
 function stroke(pts){
   const a=new ImageData(64,32),st=MTBrush.createStroke({kind:'paint',color:[255,0,0],size:10,spacing:.5,flow:.5});
   st.attach(a);st.start(1,10);for(const x of pts)st.move(x,10);return a.data.join(',');
 }
 assert(stroke([4,12,40])===stroke([40]),'brush');
 const c=document.createElement('canvas');c.width=128;c.height=96;
 const ctx=c.getContext('2d');ctx.fillStyle='#555';ctx.fillRect(0,0,128,96);
 editor.loadCanvas(c);
 const pixel=x=>editor.renderFullCanvas().getContext('2d').getImageData(x,8,1,1).data[0];
 editor.addAdjustmentLayer();editor.setAdjust({brightness:50});
 assert(pixel(8)>85,'adjust');editor.addLayerMask('black');assert(pixel(8)===85,'mask');
 ctx.fillStyle='white';ctx.fillRect(0,0,128,96);editor.stampCanvas(c);assert(pixel(8)>85,'mask stamp');
 editor.undo();assert(pixel(8)===85,'mask undo');editor.redo();
 editor.selRect(0,0,64,96);assert(pixel(8)>85&&pixel(100)===85,'selection');
 editor.selNone();
 const old=JSON.stringify(editor.getHistogram());
 $('#inText').value='Hi';$('#btnAddText').click();assert(editor.getTexts().length===1,'text added');
 assert(old!==JSON.stringify(editor.getHistogram()),'histogram');
 editor.undo();assert(editor.getTexts().length===0,'text undo');editor.redo();
 const proj=JSON.parse(await serializeProject(await editor.exportProjectAsync()));await editor.importProject(proj);
 assert(editor.getOriginal().getContext('2d').getImageData(8,8,1,1).data[0]===85,'original');
 showCompare();assert(compareView.classList.contains('on'),'hold');hideCompare();
 setCompare(true);assert(cmpCv.width===128,'compare');setCompare(false);
 assert(editor.getTexts().length===1&&editor.getLayers().length===2,'project');
 assert(!editor.exportRecipe,'recipe removed');
 for(const modify of [p=>p.docW++,p=>p.docW=1e6,p=>p.layers[0].opacity='bad',p=>p.layers[0].image='invalid']){
   const bad=structuredClone(proj);modify(bad);let failed=false;
   try{await editor.importProject(bad)}catch(e){failed=true} assert(failed&&editor.getSize().w===128,'reject');
 }
 assert((await editor.exportBlob({format:'png'})).type==='image/png','export');
 let fail=false;try{await editor.exportBlob({scaleTo:{w:1e7,h:1}})}catch(e){fail=true}assert(fail,'limit');
 const pic=new ImageData(30,30);
 for(let i=0;i<900;i++){pic.data[i*4]=i%30>10?230:10;pic.data[i*4+3]=100}
 const cut=await cutAsync(pic,{x:5,y:5,w:20,h:20,width:20,height:20});
 assert(cut.data.every((v,i)=>i%4!==3||v<=100),'cut');
 // 手机端保存工程收进「更多」下拉：先点开再断言可见，点完收起
 if($('#btnMore')&&getComputedStyle($('#btnMore')).display!=='none')$('#btnMore').click();
 for(const id of ['btnSaveProject','btnCompareSlider','btnExportDlg','statusbar'])assert($('#'+id).getBoundingClientRect().width>0,id);
 if($('#btnMore')&&getComputedStyle($('#btnMore')).display!=='none')$('#btnMore').click();
 assert(document.querySelectorAll('[role=tab]').length===8,'tabs');
 $('#btnExportDlg').click(); await Promise.resolve();
 assert($('#exportDlg').contains(document.activeElement),'focus');
 document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape'}));assert($('#exportDlg').hidden,'escape');
 const failResize=await call(()=>editor.resizeTo(16000,3),'改尺寸失败');
 assert(!failResize && $('#statusText').textContent.includes('12000'),'size warning');
 let asked=false;
 const canceled=await editor.importProject(proj,()=>{asked=true;return false;});
 assert(asked&&canceled===false,'cancel before replace');
 const originalBlob=HTMLCanvasElement.prototype.toBlob;
 HTMLCanvasElement.prototype.toBlob=function(cb){cb(new Blob(['ok'],{type:'image/png'}))};
 let wrong=false;
 try{await editor.exportBlob({format:'webp'})}catch(e){wrong=true}
 HTMLCanvasElement.prototype.toBlob=originalBlob;
 assert(wrong,'webp fallback');
 const foreign=document.createElement('canvas');foreign.width=342;foreign.height=160;
 foreign.getContext('2d').fillRect(0,0,342,160);
 editor.loadCanvas(foreign);
 startStroke({x:10,y:10},{pointerId:42});
 strokeCtx.stroke.move(290,130);flushStroke();finishStroke();
 assert(editor.renderFullCanvas().getContext('2d').getImageData(320,140,1,1).data[3]===255,'brush bounds');
 const own=await editor.exportProjectAsync();
 assert(own.original && !own.originalIndex,'independent original');
 await editor.importProject(proj);editor.undo();
 assert(editor.getOriginal().width===342,'restore original');editor.redo();
 assert(editor.getOriginal().width===128,'redo original');
 assert(!$('#proof') && !$('#proofDlg') && !$('#toolrail'),'removed duplicate controls');
 const userImage=editor.renderFullCanvas();
 const context=userImage.getContext('2d');context.clearRect(0,0,1,1);editor.loadCanvas(userImage);
 assert(hasTransparency(),'one transparent pixel');
 const small=new Uint8Array(10000);small[5050]=255;
 assert(MTSelection.expand(small,100,100,8)[5051]===255,'expand');
 assert(MTSelection.contract(MTSelection.all(10,10),10,10,1)[55]===255,'contract');
 assert(MTSelection.feather(MTSelection.all(100,100),100,100,8)[5050]===255,'feather');
 for(const id of ['stage','panel','statusbar','btnExportDlg']) {
   const b=$('#'+id).getBoundingClientRect();
   assert(b.width>0&&b.height>0&&b.bottom<=innerHeight+1&&b.right<=innerWidth+1,id+JSON.stringify(b));
 }
 const oldClick=HTMLAnchorElement.prototype.click;
 HTMLAnchorElement.prototype.click=function(){};
 bumpChange();await doExport('png',1,{scaleTo:{w:32,h:24}});
 assert(isDirty(),'thumbnail stays dirty');
 const initialPicker = window.showSaveFilePicker;
 window.showSaveFilePicker = undefined;
 await saveProject();
 assert(isDirty() && !$('#confirmProjectDownload').hidden,'download requires confirmation');
 $('#confirmProjectDownload').click();
 assert(!isDirty(),'project saved');
 window.showSaveFilePicker = initialPicker;
 HTMLAnchorElement.prototype.click=oldClick;
 const javaFile=await fetch('/fixture');
 if(!javaFile.ok)throw Error('Java fixture missing');
 await editor.importProject(await javaFile.json());assert(editor.getLayers().length===3,'Java roundtrip');
 const full=editor.renderFullCanvas();
 const transparent=new ImageData(8,8);transparent.data.fill(255);
 transparent.data[3]=0;
 assert(MTSelection.wand(transparent.data,8,8,1,0,0,false)[0]===0,'wand alpha');
 const instruction = MTNL.parseInstruction('不要降低亮度但提高饱和度');
 assert(instruction.ops.length === 1 && instruction.ops[0].op === 'saturation','mixed negation');
 assert(MTNL.parseInstruction('亮度提高百分之二十').ops.length === 0,'unsupported percentage');
 assert(MTNLEdit.plan(MTNL.parseInstruction('亮度设为10亮度设为20')).absolutes.brightness===20,'ordered absolute');
 assert(MTNLEdit.plan(MTNL.parseInstruction('曝光增加0.5 EV')).params.exposure===0.5,'EV');
 assert(!MTNL.parseInstruction('锐化设为-20').ops.length,'sharpen bounds');
 assert(MTNL.parseInstruction('亮度设为负二十').ops[0].delta===-20,'Chinese negative');
 assert(!editor.applyRecipe,'recipe apply removed');
 $('#expScale').value='preset:1080';
 assert(expTargetSize().w===1080,'size preset');

 assert($('#workspaceHelp') && $('.page[data-page=geometry] fieldset'),'workspace tools mounted');
 editor.loadCanvas(c);
 editor.addLayer();
 const base=editor.getLayers()[editor.getActiveLayerIndex()];
 editor.setLayerPresentation('colorTag','#117799');
 assert(editor.getLayers().find(l=>l.id===base.id).colorTag==='#117799','layer tag');
 editor.deleteLayer();editor.addLayer(c);
 const below=editor.getLayers()[0];
 editor.setLayerVisibleAt(0,false);
 assert(editor.setLayerPresentation('clipped',true),'enable clip');
 assert(!editor.renderFullCanvas().getContext('2d').getImageData(2,2,1,1).data[3],'hidden clipping base');
 editor.setLayerVisibleAt(0,true);
 editor.addLayerMask('black');
 editor.setLayerPresentation('maskDensity',0);
 const projectWithMask=await editor.exportProjectAsync();
 assert(projectWithMask.layers[1].maskDensity===0 && projectWithMask.layers[1].clipped,'persist layer effects');
 assert(editor.resizeCanvas(c.width+4,c.height+2,.5,.5),'canvas bounds');
 editor.undo();
 editor.loadCanvas(c);
 editor.selRect(0,0,40,60);
 assert(editor.createLocalMask(),'create adjustment mask');
 editor.setAdjust({brightness:-50},{local:true});
 const local=editor.renderFullCanvas().getContext('2d');
 assert(local.getImageData(5,5,1,1).data[0]<local.getImageData(85,5,1,1).data[0],'masked adjustment leaves other pixels alone');
 editor.loadCanvas(c);
 const dark=document.createElement('canvas');dark.width=96;dark.height=64;
 const dk=dark.getContext('2d');dk.fillStyle='#151518';dk.fillRect(0,0,96,64);
 editor.loadCanvas(dark);
 $('#btnSmart').click();
 const first=JSON.stringify(editor.getAdjust()), firstHistory=editor.getHistory().index;
 $('#btnSmart').click();
 assert(editor.wasAutoOptimized() && JSON.stringify(editor.getAdjust())===first && editor.getHistory().index===firstHistory,'smart optimization once');
 editor.undo();
 assert(!editor.wasAutoOptimized(),'undo smart optimization');
 editor.loadCanvas(c);
 switchTab('adjust');
 $('#nlInput').value='亮度设为20';
 $('#nlInput').dispatchEvent(new Event('input',{bubbles:true}));
 $('#btnNLGo').click();
 await new Promise(resolve=>setTimeout(resolve,20));
 assert(editor.getAdjust().brightness===20 && $('#btnSmart').nextElementSibling?.contains($('#nlInput')),'one sentence edit');
 enterSelectMode('crop');
 $('#cropRatio').value='1';
 resetCropRatio();
 assert(selection.w===selection.h && cropCorners(selection).length===4,'crop handles and ratio');
 exitSelectMode();
 $('#inText').value='测试样式';
 $('#textStyle').value='badge';
 $('#textItalic').checked=true;
 $('#btnAddText').click();
 const typed=editor.getTexts().slice(-1)[0];
 assert(typed.style==='badge' && typed.italic,'text style');
 const checker=document.createElement('canvas');checker.width=96;checker.height=64;
 const ck=checker.getContext('2d');
 for(let x=0;x<96;x+=4){ck.fillStyle=x%8?'#fff':'#181818';ck.fillRect(x,0,4,64);}
 editor.loadCanvas(checker);
 const partial=document.createElement('canvas');partial.width=96;partial.height=64;
 const pc=partial.getContext('2d');pc.fillStyle='#f30';pc.fillRect(30,12,30,36);
 editor.beginOp('模拟透明主体');editor.replaceActiveCanvas(partial);editor.endOp();
 lastCutSource=null;
 const blur=MTNLEdit.BACKGROUNDS.find(bg=>bg.type==='blur');
 applyBackground(blur);
 const composed=editor.renderFullCanvas().getContext('2d');
 const strip=composed.getImageData(8,10,1,1).data;
 assert(editor.getLayers().length===2 && strip[0]>24 && strip[0]<255 && strip[3]===255,'original blur with no cutout cache');
 editor.loadCanvas(c);
 switchTab('layers');
 const rectTool=$('[data-mask-tool=rect]');
 rectTool.click();
 const capture=overlay.setPointerCapture;
 overlay.setPointerCapture=()=>{};
 const geometry=editorCanvas.getBoundingClientRect();
 for(const [type,x,y] of [['pointerdown',.10,.10],['pointermove',.45,.58],['pointerup',.45,.58]]){
   overlay.dispatchEvent(new PointerEvent(type,{bubbles:true,pointerId:1,button:0,
     clientX:geometry.left+x*geometry.width,clientY:geometry.top+y*geometry.height}));
 }
 overlay.setPointerCapture=capture;
 const savedMask=editor.getLayers().at(-1);
 assert(savedMask.scope==='local'&&$('.mask-item-name[aria-pressed=true]'),'drawing selects a named mask');
 const maskPage=index=>document.querySelector('[data-mask-page="'+index+'"]').click();
 maskPage(1);
 assert(mode==='browse' && rectTool.offsetParent===null && !$('.mask-overlay-toggle input').checked,'tone pane stops drawing');
 const brightness=$('#maskWorkspace input[aria-label="亮度"]');
 brightness.value=-40;
 brightness.dispatchEvent(new Event('input'));
 brightness.dispatchEvent(new Event('change'));
 const localContext=editor.renderFullCanvas().getContext('2d');
 const inside=localContext.getImageData(32,24,1,1).data[0], outside=localContext.getImageData(90,24,1,1).data[0];
 assert(inside<outside,'local slider only changes masked region');
 assert(!$('.mask-overlay-toggle input').checked,'preview actual colors while adjusting');
 maskPage(0);
 assert($('.mask-overlay-toggle input').checked && $('[data-op=add]').getAttribute('aria-pressed')==='true','return to drawing preserves selection');
 const moveTool=$('#maskWorkspace .mask-area-actions button');
 moveTool.click();
 assert(moveTool.getAttribute('aria-pressed')==='true' && $('.mask-overlay-toggle input').checked,'show coverage when moving');
 moveTool.click();
 assert(mode==='browse','finish move');
 maskPage(2);
 assert(brightness.offsetParent===null,'fill pane hides tone controls');
 const fill=[...document.querySelectorAll('#maskWorkspace button')].find(button=>button.textContent==='应用填充');
 const fillOpacity=$('#maskWorkspace input[aria-label="填充不透明度"]');
 const fillColor=$('#maskWorkspace input[aria-label="填充颜色"]');
 fillOpacity.value=64;
 fillColor.value='#638eb8';
 fill.click();
 assert(editor.getLayers().at(-1).maskFill?.opacity===.64,'editable local fill');
 const exported=await editor.exportProjectAsync();
 editor.loadCanvas(c);
 await editor.importProject(exported);
 assert(editor.getLayers().at(-1).maskFill?.opacity===.64 && fillOpacity.value==='64' && fillColor.value==='#638eb8','local fill round trip updates the controls');
 const oldMask=editor.getMaskCoverage(editor.getLayers().at(-1).id);
 const gradient=MTMaskShapes.build('linear',128,96,[[0,0],[64,0]]);
 assert(gradient[1]>gradient[32] && gradient[75]===0,'linear gradient coverage');
 assert(editor.editLocalMask(editor.getLayers().at(-1).id,gradient,'intersect'),'intersect with gradient');
 const nextMask=editor.getMaskCoverage(editor.getLayers().at(-1).id);
 assert(nextMask[32+24*128]<oldMask[32+24*128],'intersect keeps only overlap');
 editor.undo();
 assert(editor.getMaskCoverage(editor.getLayers().at(-1).id)[32+24*128]===oldMask[32+24*128],'range edit undo');
 switchTab('adjust');
 assert(window.MTNLPresets.length>=16 && document.querySelectorAll('#sentencePresets button').length>=4 && !$('#btnRecipeSave') && !$('#batchInput'),'only built-in recipes');
 $('#nlInput').value='左边亮一点';
 nlDescribe();
 assert(nlParsed.ops.length===0 && $('#nlRead').textContent.includes('蒙版'),'localized instruction stays out of global editor');
 $('#nlInput').value='亮度设为15';
 $('#btnNLGo').click();
 assert(editor.getLayers().at(-1).scope==='whole' && !editor.getLayers().at(-1).hasMask,'global edit separate from local');
 editor.addLayerMask('black');
 const maskedId=editor.getLayers().at(-1).id;
 $('#nlInput').value='亮度设为25';
 $('#btnNLGo').click();
 assert(editor.getLayers().at(-1).id!==maskedId && !editor.getLayers().at(-1).hasMask,'global command skips masked layer');
 editor.undo();
 editor.setAdjust({contrast:17});
 assert(editor.getLayers().at(-1).id!==maskedId && editor.getAdjust().contrast===17,'global sliders skip masked layer');
 const realExport=doExport;
 try {
   const calls=[];
   doExport=(format,quality)=>calls.push([format,quality]);
   openExportDlg();
   $('#expFormat').value='jpeg';
   $('#expQuality').value='35';
   $('#expOk').click();
   $('#btnExport').click();
   assert(calls.length===2 && calls.every(([format,quality])=>format==='jpeg' && quality===.35),'quick export retains dialog quality');
 } finally {doExport=realExport;}
 await loadSampleArt('cat',true);
 assert(imgSize().w===1206 && imgSize().h===1206,'night build sample loads');
 switchTab('layers');
 $('[data-mask-tool=radial]').click();
 const sampleRect=editorCanvas.getBoundingClientRect();
 const dragSample=(type,x,y)=>overlay.dispatchEvent(new PointerEvent(type,{bubbles:true,pointerId:6,button:0,
   clientX:sampleRect.left+x*sampleRect.width,clientY:sampleRect.top+y*sampleRect.height}));
 overlay.setPointerCapture=()=>{};
 try {
   dragSample('pointerdown',.2,.2);
   dragSample('pointermove',.65,.65);
   dragSample('pointerup',.65,.65);
   const sampleId=editor.getLayers().at(-1).id;
   const initial=editor.maskBBox(sampleId);
   moveTool.click();
   dragSample('pointerdown',.42,.42);
   dragSample('pointermove',.52,.42);
   document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape'}));
   dragSample('pointerup',.52,.42);
   assert(editor.maskBBox(sampleId).x===initial.x,'escape cancels moving the sample mask');
   dragSample('pointerdown',.42,.42);
   dragSample('pointermove',.52,.42);
   dragSample('pointerup',.52,.42);
   assert(editor.maskBBox(sampleId).x>initial.x+100,'sample mask follows drag');
   editor.undo();
   assert(editor.maskBBox(sampleId).x===initial.x,'undo restores sample mask');
   brightness.value=24;
   brightness.dispatchEvent(new Event('input'));
   brightness.dispatchEvent(new Event('change'));
 } finally {overlay.setPointerCapture=capture;}
 const sampleBlob=await editor.exportBlob({format:'jpeg',quality:.8});
 assert(sampleBlob.type==='image/jpeg' && sampleBlob.size>1000,'sample JPEG encoding');
 switchTab('cutout');
 ctx.fillStyle='#181818';ctx.fillRect(0,0,128,96);
 ctx.fillStyle='#fff';ctx.fillRect(40,20,50,60);
 editor.loadCanvas(c);
 const cutBox=editorCanvas.getBoundingClientRect();
 const cutTool=name=>document.querySelector('[data-cut="'+name+'"]').click();
 const cutGesture=points=>{
   const send=(type,[x,y])=>overlay.dispatchEvent(new PointerEvent(type,{bubbles:true,pointerId:9,button:0,
     clientX:cutBox.left+x*cutBox.width/128,clientY:cutBox.top+y*cutBox.height/96}));
   send('pointerdown',points[0]);
   for(const point of points.slice(1))send('pointermove',point);
   send('pointerup',points.at(-1));
 };
 const alphaAt=(x,y)=>activeCanvas().getContext('2d').getImageData(x,y,1,1).data[3];
 async function acceptCut(){
   assert(!$('#selOk').disabled,'valid selection enables confirmation');
   $('#selOk').click();
   for(let i=0;i<100 && cutRequest;i++)await new Promise(resolve=>setTimeout(resolve,15));
   assert(mode==='browse' && !cutRequest,'cut applied and controls closed');
 }
 overlay.setPointerCapture=()=>{};
 try {
   cutTool('lasso');
   cutGesture([[10,10],[110,10],[60,85]]);
   cutTool('brush');
   $('#cutSize').value=12;
   $('#cutOp').value='subtract';
   cutGesture([[60,40]]);
   document.dispatchEvent(new KeyboardEvent('keydown',{key:'z',ctrlKey:true,bubbles:true}));
   cutGesture([[60,28]]);
   await acceptCut();
   assert(alphaAt(60,40)===255 && alphaAt(60,28)===0 && alphaAt(15,70)===0,'lasso contour and brush hole');
   editor.undo();
   assert(alphaAt(15,70)===255,'undo restores cutout');
   cutTool('ellipse');
   cutGesture([[15,10],[105,80]]);
   await acceptCut();
   assert(alphaAt(60,40)===255 && alphaAt(18,12)===0,'ellipse drops bounding corners');
   editor.undo();
   cutTool('wand');
   cutGesture([[60,40]]);
   $('#cutInvert').click();
   await acceptCut();
   assert(alphaAt(60,40)===0 && alphaAt(10,40)===255,'inverted contiguous wand');
   editor.undo();
   cutTool('rect');
   cutGesture([[10,10],[40,40]]);
   cutTool('ellipse');
   cutGesture([[75,35],[105,65]]);
   await acceptCut();
   assert(alphaAt(22,22)===255 && alphaAt(90,50)===255 && alphaAt(60,50)===0,'disjoint additions');
   editor.undo();
   const refine=$('#cutRefine');
   const waitForCut=async()=>{
     for(let i=0;i<300 && cutRequest;i++)await new Promise(resolve=>setTimeout(resolve,15));
     assert(!cutRequest && $('#busy').hidden,'refinement finished');
   };
   for(const [name,points] of [
     ['lasso',[[25,10],[105,10],[105,87],[25,87]]],
     ['ellipse',[[10,4],[120,94]]],
     ['brush',[[65,36],[65,61]]],
     ['wand',[[60,40]]],
     ['rect',[[25,10],[105,87]]]
   ]){
     cutTool(name);
     assert(refine.disabled,'requires a rough selection');
     $('#cutSize').value=88;
     cutGesture(points);
     assert(!refine.disabled,'can refine '+name);
     refine.click();
     await waitForCut();
     assert(mode==='cutout' && alphaAt(33,40)===255 && refine.disabled,'preview without committing '+name+' '+$('#cutFeedback').textContent);
     await acceptCut();
     assert(alphaAt(60,40)>240 && alphaAt(33,40)<10,'refined foreground '+name);
     editor.undo();
   }
   cutTool('rect');
   cutGesture([[25,10],[105,87]]);
   refine.click();
   $('#cancelCutTask').click();
   await waitForCut();
   assert(!refine.disabled && !$('#selOk').disabled,'cancel keeps draft');
   refine.click();
   await waitForCut();
   $('#cutUndo').click();
   await acceptCut();
   assert(alphaAt(33,40)===255,'restore coarse selection');
   editor.undo();
   cutTool('rect');
   cutGesture([[25,10],[105,87]]);
   $('#cutOp').value='subtract';
   cutGesture([[56,35],[64,45]]);
   refine.click();
   await waitForCut();
   cutTool('brush');
   $('#cutSize').value=8;
   cutGesture([[31,40]]);
   await acceptCut();
   assert(alphaAt(60,40)===0 && alphaAt(31,40)===255 && alphaAt(33,65)===0,'keep holes and touch up after refinement');
   editor.undo();
   cutTool('smart');
   assert(!MTCutTools.manual() && mode==='cutout','smart rectangle still available');
   $('#selCancel').click();
   const nativeCut=cutAsync;
   try {
     cutTool('rect');
     cutGesture([[25,10],[105,87]]);
     cutAsync=async image=>structuredClone(image,{transfer:[image.data.buffer]});
     refine.click();
     await waitForCut();
     assert(refine.disabled && $('#cutFeedback').textContent.includes('已识别主体'),'legacy RGBA worker recovers automatically');
     await acceptCut();
     assert(alphaAt(60,40)>240 && alphaAt(33,40)<10,'fallback respects rough selection');
   } finally {cutAsync=nativeCut;}
   await loadSampleArt('cat',true);
   cutTool('brush');
   $('#cutSize').value=400;
   const photo=editorCanvas.getBoundingClientRect();
   for(const [type,x,y] of [['pointerdown',.48,.4],['pointermove',.54,.68],['pointermove',.5,.86],['pointerup',.70,.95]]){
     overlay.dispatchEvent(new PointerEvent(type,{bubbles:true,pointerId:11,button:0,
       clientX:photo.left+x*photo.width,clientY:photo.top+y*photo.height}));
   }
   refine.click();
   for(let i=0;i<600 && cutRequest;i++)await new Promise(resolve=>setTimeout(resolve,20));
   assert(!cutRequest && refine.disabled && $('#cutFeedback').textContent.includes('已识别主体'),'400px cat brush '+$('#cutFeedback').textContent);
   await acceptCut();
   assert(alphaAt(600,600)>200 && alphaAt(50,50)===0,'cat center retained and background removed');
 } finally {overlay.setPointerCapture=capture;}
 report('PASS '+checks.length+' '+innerWidth+'x'+innerHeight);
 }catch(e){report('FAIL '+e.stack+' after '+checks.length)}
})();
