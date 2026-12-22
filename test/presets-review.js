(async () => {
  let count=0;
  const check=(ok,label)=>{if(!ok)throw Error(label);count++;};
  const pageGroup=title=>[...document.querySelectorAll('details')].find(x=>x.firstChild.textContent===title);
  try {
    const canvas=document.createElement('canvas');canvas.width=80;canvas.height=60;
    const ctx=canvas.getContext('2d');ctx.fillStyle='#79759a';ctx.fillRect(0,0,80,60);
    editor.loadCanvas(canvas);
    // 自定义保存类已删除，旧本地数据清除
    for(const t of ['曲线收藏','滤镜收藏','LUT 收藏','笔尖预设','文字样式模板','本图调色快照','本图选区记录','最近使用的滤镜'])
      check(!pageGroup(t),'custom removed '+t);
    check(localStorage.getItem('meowtu-presets-v1')===null,'old presets cleared');
    check(!editor.exportRecipe && !editor.applyRecipe,'recipe API removed');
    // 内置保留：滤镜搜索
    const search=document.querySelector('.mt-filter-controls input');
    check(!!search,'filter search exists');
    search.value='高斯';search.dispatchEvent(new Event('input',{bubbles:true}));
    check([...$('#filterGrid').querySelectorAll('button')].filter(x=>!x.hidden).length===2,'filter search');
    search.value='';search.dispatchEvent(new Event('input',{bubbles:true}));
    // 内置 LUT 强度
    editor.applyLut({id:'custom',cube:'LUT_3D_SIZE 2\n0 0 0\n1 0 0\n0 1 0\n1 1 0\n0 0 1\n1 0 1\n0 1 1\n1 1 1\n',strength:75});
    const strength=pageGroup('LUT 强度预设');check(!!strength,'lut strength group');
    [...strength.querySelectorAll('button')].find(x=>x.textContent==='25%').click();
    await new Promise(r=>setTimeout(r,50));
    check(editor.getLut().strength===25,'LUT strength preset');
    // 打印尺寸预览
    $('#expScale').value='width';$('#expWidth').value='1200';
    $('#expWidth').dispatchEvent(new Event('input',{bubbles:true}));
    check($('#expSizeInfo + details output').textContent.includes('10.16'),'physical print size');
    // 全局作用域：局部蒙版活动时滤镜/调节走全图层
    const cov=new Uint8Array(80*60);
    for(let y=0;y<60;y++)for(let x=0;x<40;x++)cov[y*80+x]=255;
    check(editor.editLocalMask(null,cov,'replace'),'mask created');
    editor.setAdjust({exposure:2},{local:true});
    check(editor.applyFilter('bw'),'global filter');
    check(editor.getLayers().some(l=>l.scope==='whole'),'whole layer created');
    check(editor.getFilter()==='bw','global filter readable');
    const mi=editor.getLayers().findIndex(l=>l.scope==='local');
    editor.setActiveLayer(mi);
    check(editor.getAdjust({local:true}).exposure===2,'local kept');
    check(editor.getAdjust().exposure===0,'global getter not local');
    editor.setAdjust({brightness:30});
    check(editor.getLayers().at(-1).scope==='whole','global adjust routed');
    // 蒙版移动/缩放
    const mid=editor.getLayers()[mi].id;
    const bb=editor.maskBBox(mid);check(bb&&bb.w===40&&bb.h===60,'mask bbox');
    check(editor.transformMask(mid,10,5,0.5,0.5,bb.x,bb.y),'transform mask');
    const bb2=editor.maskBBox(mid);check(bb2.x===10&&bb2.w===20,'mask moved/scaled');
    editor.undo();check(editor.maskBBox(mid).w===40,'mask transform undo');
    document.body.dataset.result='PASS '+count+' '+innerWidth+'x'+innerHeight;
  } catch (error) { document.body.dataset.result='FAIL '+error.stack+' after '+count; }
})();
