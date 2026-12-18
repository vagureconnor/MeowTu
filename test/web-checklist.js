// Focused, deterministic browser checks for items 026 through 100.
(async () => {
  const issues = [];
  let passing = 0;
  const equal = (a,b) => JSON.stringify(a)===JSON.stringify(b);
  const assert = (state, message) => { if (!state) throw Error(message); };
  async function test(id, action) {
    try { await action(); passing++; }
    catch (error) { issues.push(id+' '+error.message); }
  }
  const canvas = (width=128,height=96,color='rgb(80,80,80)') => {
    const node = Object.assign(document.createElement('canvas'),{width,height});
    const ctx=node.getContext('2d');ctx.fillStyle=color;ctx.fillRect(0,0,width,height);
    return node;
  };
  const now = () => editor.renderFullCanvas();
  const pixels = target => [...target.getContext('2d').getImageData(0,0,target.width,target.height).data];
  const p = (target,x=0,y=0) => [...target.getContext('2d').getImageData(x,y,1,1).data];
  const parse = MTNL.parseInstruction;
  const plan = command => MTNLEdit.plan(parse(command));
  async function rejects(project) {
    let rejected=false;
    try{await editor.importProject(project);}catch{rejected=true;}
    assert(rejected,'bad project accepted');
  }
  const prepare = () => editor.loadCanvas(canvas());
  await test('026',()=>assert(plan('曝光增加0.5 EV').params.exposure===.5,'explicit EV'));
  await test('027',()=>assert(plan('亮度加20再减10').params.brightness===10,'same-parameter omitted operand'));
  await test('028',()=>assert(plan('亮度设为负二十').absolutes.brightness===-20,'Chinese negative'));
  await test('029',()=>assert(!parse('亮度设为999999999999').ops.length && !parse('曝光增加999 EV').ops.length,'range'));
  await test('030',()=>assert(plan('冷一点').params.temperature<0 && plan('阴影加10').params.shadows===10,'aliases'));
  await test('031',()=>{
    const source=canvas(128,96,'#789dcb');
    const ctx=source.getContext('2d');
    ctx.fillStyle='#df9b76';ctx.fillRect(64,0,64,96);
    editor.loadCanvas(source);
    MTNLEdit.apply(editor,parse('天空更蓝'));
    assert(!equal(p(now(),16,48),p(source,16,48)),'sky did not change');
    assert(equal(p(now(),112,48),p(source,112,48)),'skin changed with sky-only adjustment');
  });
  await test('032',()=>{
    const source=canvas(64,64,'#aaa');
    editor.loadCanvas(source);
    MTNLEdit.apply(editor,parse('天空更蓝'));
    assert(equal(p(now(),32,32),p(source,32,32)),'neutral gray changed even without sky');
  });
  await test('033',()=>{
    const r=parse('去掉水印，提亮');
    assert(r.unsupported.length===1 && r.ops.some(op=>op.op==='brightness'),'supported clause missing');
  });
  await test('034',()=>{
    prepare(); const before=pixels(now());
    MTNLEdit.apply(editor,parse('亮度加15，黑白'));
    assert(!equal(pixels(now()),before),'instruction did not edit');
    assert(editor.undo() && equal(pixels(now()),before) && editor.getFilter()==null,'undo did not restore');
  });
  await test('035',()=>{
    prepare();
    const relative=()=>MTNLEdit.apply(editor,parse('亮度加10'));
    relative();relative();assert(editor.getAdjust().brightness===20,'relative repeat');
    const absolute=()=>MTNLEdit.apply(editor,parse('亮度设为5'));
    absolute();absolute();assert(editor.getAdjust().brightness===5,'absolute repeat');
  });
  prepare();
  const project=await editor.exportProjectAsync();
  await test('036',async()=>{
    const broken=structuredClone(project);broken.layers[0].image=broken.layers[0].image.slice(0,54);
    await rejects(broken);
    assert(p(now())[0]===80,'original altered');
  });
  await test('037',async()=>{
    const duplicate=structuredClone(project);duplicate.layers.push(duplicate.layers[0]);await rejects(duplicate);
  });
  await test('041',async()=>{
    const invalid=structuredClone(project);invalid.layers[0].opacity=1.1;await rejects(invalid);
    const zero=structuredClone(project);zero.layers[0].opacity=0;
    await editor.importProject(zero);assert(p(now())[3]===0,'zero layer opacity');await editor.importProject(project);
  });
  await test('046',async()=>{
    const baseline=editor.exportProject();
    editor.selRect(10,10,15,15);
    const selected=editor.selGetMask();
    const history=editor.getHistory();
    const other=structuredClone(project);other.layers[0].name='编辑测试';
    const result=await editor.importProject(other,()=>false);
    assert(result===false && editor.getLayers()[0].name===baseline.layers[0].name &&
      equal([...editor.selGetMask()],[...selected]) && equal(editor.getHistory(),history),'cancel mutated editor');
    editor.selNone();
  });
  await test('047',async()=>{
    prepare();editor.setAdjust({brightness:12});editor.checkpointAdjust();bumpChange();
    const original = HTMLAnchorElement.prototype.click;
    const initialPicker=window.showSaveFilePicker;
    HTMLAnchorElement.prototype.click=function(){};
    window.showSaveFilePicker=undefined;
    try {
      const openSave=saveProject();
      editor.setAdjust({brightness:20});editor.checkpointAdjust();bumpChange();
      await openSave;
      $('#confirmProjectDownload').click();
      assert(isDirty(),'changes during save cleared');
    } finally {window.showSaveFilePicker=initialPicker; HTMLAnchorElement.prototype.click=original;}
  });
  await test('050',async()=>{
    const future=structuredClone(project);future.version=project.version+100;await rejects(future);
    assert(editor.getSize().w===128,'state altered');
  });
  await test('052',async()=>{
    editor.loadCanvas(canvas(1,600));
    const blob=await editor.exportBlob({format:'png',scaleTo:{w:1,h:300}});
    const image=await createImageBitmap(blob);
    try{assert(image.width===1 && image.height===300,'incorrect output dimensions');}finally{image.close();}
  });
  await test('053',async()=>{
    prepare();
    for(const w of [0,-5,1.2]){
      let failed=false;try{await editor.exportBlob({format:'png',scaleTo:{w,h:100}});}catch{failed=true;}
      assert(failed,'width accepted: '+w);
    }
  });
  await test('057',async()=>{
    const source=canvas(40,40,'rgba(255,0,0,.5)');
    editor.loadCanvas(source);
    const image=await createImageBitmap(await editor.exportBlob({format:'jpeg',quality:1}));
    try {
      const decoded=canvas(40,40);decoded.getContext('2d').drawImage(image,0,0);
      const [r,g,b,a]=p(decoded,20,20);
      assert(r>245 && g>115 && b>115 && a===255,'background was not near white composite');
    } finally {image.close();}
  });
  await test('061',()=>{
    for(const mode of ['normal','multiply','screen','difference']){
      prepare();editor.addLayer();editor.setLayerBlendMode(mode);
      assert(equal(p(now()),[80,80,80,255]),mode+' changed base');
    }
  });
  await test('063',()=>{
    prepare();editor.addAdjustmentLayer();editor.setAdjust({brightness:40});
    editor.addLayerMask('white');editor.selEllipse(4,4,50,50);
    assert(p(now(),25,25)[0]>80 && p(now(),100,50)[0]===80,'ellipse and mask did not combine');
  });
  await test('064',async()=>{
    prepare();editor.addLayer(canvas(128,96,'white'),'隐藏层');editor.setLayerVisible(false);
    await editor.importProject(await editor.exportProjectAsync());
    assert(editor.getLayers()[1].visible===false && p(now())[0]===80,'hidden layer restored visibly');
  });
  await test('065',()=>{
    prepare();editor.addLayer(canvas(128,96,'#aaa'),'顶层');editor.addAdjustmentLayer();editor.setAdjust({brightness:30});
    assert(p(now())[0]>170,'top adjustment has no effect');
    editor.moveLayer(-1);assert(p(now())[0]===170,'bottom adjustment affects top layer');
  });
  await test('067',()=>{
    prepare();editor.addLayer(canvas(128,96,'rgba(255,0,0,.5)'),'红色');const before=pixels(now());
    editor.mergeDown();assert(editor.getLayers().length===1 && equal(pixels(now()),before),'merge altered pixels');
    editor.undo();assert(editor.getLayers().length===2 && equal(pixels(now()),before),'undo altered pixels');
    editor.redo();assert(editor.getLayers().length===1 && equal(pixels(now()),before),'redo altered pixels');
  });
  await test('068',async()=>{
    prepare();const name='河流 "照片" <风景>\n下一行';editor.renameLayer(name);
    const original=editor.getLayers()[0].name;
    const snapshot=await editor.exportProjectAsync();
    await editor.importProject(snapshot);
    assert(editor.getLayers()[0].name===original && original.includes('<风景>'),'name not preserved');
  });
  await test('069/081',()=>{
    prepare();editor.duplicateLayer();
    const [bottom,copy]=editor.getLayers();
    const layer=editor.beginPaint('paint');const cx=layer.canvas.getContext('2d');cx.fillStyle='red';cx.fillRect(0,0,16,16);
    editor.paintRefresh();editor.endPaint();
    assert(p(editor.getLayerCanvas(bottom.id))[0]===80 && p(editor.getLayerCanvas(copy.id))[0]===255,'duplicate not independent');
    editor.undo();assert(p(editor.getLayerCanvas(copy.id))[0]===80,'history mutated');
    editor.redo();assert(p(editor.getLayerCanvas(copy.id))[0]===255,'redo pixels');
  });
  await test('071',()=>{
    prepare();editor.selRect(-3,-3,5,5);const selected=editor.selGetMask();
    assert(selected.filter(Boolean).length===25,'rect not clipped');
  });
  await test('072',()=>{
    prepare();editor.selSetMask(new Uint8Array(128*96));
    editor.selFill(255,0,0);assert(p(now())[0]===80,'empty selection filled all');
  });
  await test('075',()=>{
    prepare();editor.selRect(4,4,40,50);
    editor.cropTo(3,5,80,60);const selected=editor.selGetMask();
    assert(!selected || selected.length===80*60,'stale selection dimensions');
    editor.undo();assert(editor.getSize().w===128,'undo dimensions');
  });
  await test('077/079',()=>{
    editor.loadCanvas(canvas(360,180));editor.addLayerMask('black');
    switchTab('brush');
    startStroke({x:12,y:12},{pointerId:2});
    strokeCtx.stroke.move(280,150);flushStroke();finishStroke();
    const layer=editor.getLayers()[0];
    const mask=editor.getLayerMaskCanvas(layer.id);
    assert(p(mask,130,73)[0]>0 && p(mask,196,107)[0]>0 && p(mask,320,130)[0]===0,'mask path across tiles');
  });
  await test('083',async()=>{
    prepare();const phrase='第一行\n🖼第二行';
    editor.setTexts([{text:phrase,x:8,y:8,size:18,color:'#fff'}]);
    await editor.importProject(await editor.exportProjectAsync());
    assert(editor.getTexts()[0].text===phrase,'multiline/emoji text round trip');
  });
  await test('091',()=>{
    if(getComputedStyle($('#btnMore')).display==='none')return;
    const button=$('#btnMore');button.focus();button.click();
    assert(button.getAttribute('aria-expanded')==='true','overflow did not open');
    button.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true}));
    assert(button.getAttribute('aria-expanded')==='false','Escape did not close');
  });
  await test('093',async()=>{
    prepare();$('#btnExportDlg').focus();$('#btnExportDlg').click();await new Promise(resolve=>setTimeout(resolve,10));
    assert($('#exportDlg').contains(document.activeElement),'dialog focus missing');
    document.activeElement.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true}));
    await new Promise(resolve=>setTimeout(resolve,10));
    assert($('#exportDlg').hidden && document.activeElement===$('#btnExportDlg'),'focus not restored');
  });
  await test('038',async()=>{
    const curves=structuredClone(project);
    curves.layers[0].curves.rgb=[[255,255],[140,200],[140,40],[0,0]];
    try {await editor.importProject(curves);} catch {return;}
    const points=editor.getCurves().rgb;
    assert(points.every((v,i)=>i===0||v[0]>points[i-1][0]),'unsorted or duplicate curve coordinates persist');
  });
  await test('040',async()=>{
    const bad=structuredClone(project);
    bad.texts=[{text:'不合法字号',x:0,y:0,size:-8}];
    await rejects(bad);
  });
  await test('042',async()=>{
    prepare();editor.addLayer();
    const changed=await editor.exportProjectAsync();delete changed.original;
    changed.originalIndex=1;
    await editor.importProject(changed);
    assert(p(editor.getOriginal())[3]===0,'referenced transparent original was replaced');
  });
  await test('078',()=>{
    const original=canvas(344,170,'transparent'), g=original.getContext('2d');
    g.fillStyle='rgba(240,80,0,.5)';g.fillRect(24,20,160,144);
    const output=canvas(original.width,original.height,'transparent');
    output.getContext('2d').drawImage(original,0,0);
    const reference=g.getImageData(0,0,original.width,original.height);
    const options={kind:'smudge',size:36,hardness:.55,strength:.7};
    for(const [st,target] of [[MTBrush.createStroke(options),reference],[MTBrush.createStroke(options),output.getContext('2d')]]) {
      if(target.data)st.attach(target);else st.attachCanvas(target);
      st.start(100,100);st.move(220,95);st.move(312,150);st.flush();
    }
    g.putImageData(reference,0,0);
    const actual=pixels(output), expected=pixels(original);
    const index=actual.findIndex((value,i)=>value!==expected[i]);
    assert(index===-1,'tiled smudge differs at alpha/tiles boundary: '+index+' '+actual[index]+' vs '+expected[index]);
  });
  await test('085',()=>{
    prepare();syncUIFromEngine();$('#inText').value='待删除';$('#btnAddText').click();
    assert(editor.getTexts().length===1,'add text');
    [...$('#textList').querySelectorAll('button')].find(button=>button.textContent==='删除').click();
    assert(editor.getTexts().length===0,'remove text');
    editor.undo();assert(editor.getTexts().length===1,'undo text');
    editor.redo();assert(editor.getTexts().length===0,'redo text');
  });
  await test('086',async()=>{
    const image=new ImageData(36,36);
    for(let i=0;i<image.data.length;i+=4){
      image.data[i]=i%16===0?220:10;image.data[i+1]=50;image.data[i+2]=40;image.data[i+3]=94;
    }
    const cut=await cutAsync(image,{x:5,y:5,w:25,h:25});
    assert(cut.data.every((v,i)=>i%4!==3||v<=94),'cutout increased alpha');
  });
  await test('089',async()=>{
    const image=new ImageData(1024,24);image.data.fill(255);
    const cut=await cutAsync(image,{x:220,y:4,w:520,h:16});
    assert(cut.width===1024&&cut.height===24,'cutout output dimensions changed');
  });
  await test('096',()=>{
    prepare();const button=$('#btnCompare');button.focus();
    button.dispatchEvent(new KeyboardEvent('keydown',{key:' ',bubbles:true}));
    assert($('#compareView').classList.contains('on'),'space did not open comparison');
    button.dispatchEvent(new KeyboardEvent('keyup',{key:' ',bubbles:true}));
    assert(!$('#compareView').classList.contains('on'),'space release did not close comparison');
  });


  await test('039',async()=>{
    const modified=structuredClone(project);
    modified.layers[0].name='很长的图层名称'.repeat(200);
    await editor.importProject(modified);switchTab('layers');
    const row=$('.layer-list .layer-name');
    assert(row && row.scrollWidth>row.clientWidth && getComputedStyle(row).textOverflow==='ellipsis','long layer name not truncated');
  });
  await test('080',()=>{
    prepare();switchTab('brush');
    const before=editor.getHistory().index;
    startStroke({x:20,y:20},{pointerId:10});
    overlay.dispatchEvent(new PointerEvent('pointercancel',{pointerId:10,bubbles:true}));
    assert(strokeCtx===null && editor.getHistory().index===before+1 && editor.undo(),'pointer cancellation left unclosed stroke');
  });
  await test('087',async()=>{
    prepare();editor.addLayer(canvas(128,96,'#ddd'),'待抠图');
    const actualCut=cutAsync;
    let finish,started;
    const ready=new Promise(resolve=>started=resolve);
    cutAsync=()=>new Promise(resolve=>{finish=resolve;started();});
    try {
      runGrabCut({x:10,y:10,w:50,h:50});
      await ready;
      editor.setActiveLayer(0);
      finish(new ImageData(128,96));
      await new Promise(resolve=>setTimeout(resolve,15));
      assert($('#busy').hidden && p(now())[0]===221 && $('#statusText').textContent.includes('图层已改变'),'stale result replaced current layer');
    } finally {cutAsync=actualCut;}
  });
  await test('088',async()=>{
    const controller=new AbortController();
    const promise=cutAsync(new ImageData(70,70),{x:12,y:13,w:42,h:40},controller.signal);
    controller.abort();
    let aborted=false;
    try {await promise;}catch(error){aborted=error.name==='AbortError';}
    assert(aborted,'Worker request did not abort');
    const again=await cutAsync(new ImageData(40,40),{x:8,y:8,w:25,h:25});
    assert(again.width===40,'subsequent cutout did not complete');
  });
  await test('097',async()=>{
    prepare();
    const original=estimatePreview, pending=[];
    estimatePreview=()=>new Promise(resolve=>pending.push(resolve));
    try {
      openExportDlg();
      const recent=expEstimate();
      pending[1]({size:7000});await recent;
      const shown=$('#expEstimate').textContent;
      pending[0]({size:22000});await Promise.resolve();
      assert($('#expEstimate').textContent===shown && shown.includes('6.8'),'older estimate replaced current result');
      $('#expCancel').click();
    } finally {estimatePreview=original;}
  });
  await test('100',()=>{
    prepare();bumpChange();
    const event=new Event('beforeunload',{cancelable:true});
    window.dispatchEvent(event);
    assert(isDirty() && event.defaultPrevented,'unsaved edits did not request confirmation');
  });


  document.body.dataset.result='QA '+passing+' passed '+issues.length+' failed '+innerWidth+'x'+innerHeight+
    (issues.length ? '\n'+issues.join('\n') : '');
})().catch(error=>{document.body.dataset.result='QA fatal '+error.stack;});

