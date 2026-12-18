(async () => {
  let count=0;
  function check(ok,label) { if(!ok) throw Error(label); count++; }
  const pageGroup = title => [...document.querySelectorAll('details')].find(x=>x.firstChild.textContent===title);
  const press = async (parent, name) => {
    const button = [...parent.querySelectorAll('button')].find(x=>x.textContent===name);
    if(!button) throw Error('missing '+name);
    button.click();
    for(let i=0;i<100&&button.disabled;i++) await new Promise(r=>setTimeout(r,20));
  };
  const choosePreset = (section,name) => {
    const list=section.querySelector('select');
    list.value=name;
    list.dispatchEvent(new Event('change',{bubbles:true}));
  };
  const newDocument = (w=80,h=60) => {
    const canvas=document.createElement('canvas');
    canvas.width=w;canvas.height=h;
    const ctx=canvas.getContext('2d');
    ctx.fillStyle='#79759a';ctx.fillRect(0,0,w,h);
    editor.loadCanvas(canvas);
  };
  try {
    newDocument();
    const curves=pageGroup('曲线收藏');
    check(!!curves,'curve UI');
    editor.setCurves({rgb:[[0,0],[64,120],[255,255]]});
    curves.querySelector('input').value='对比曲线';
    await press(curves,'保存当前');
    check(JSON.parse(localStorage.getItem('meowtu-presets-v1')).curves[0].name==='对比曲线','curve persisted');
    editor.setCurves({rgb:[[0,0],[255,255]]});
    choosePreset(curves,'对比曲线');
    await press(curves,'应用');
    check(editor.getCurves().rgb[1][1]===120,'curve reapplied');

    const recipes=pageGroup('配方收藏');
    editor.setAdjust({contrast:25});
    recipes.querySelector('input').value='试验配方';
    await press(recipes,'保存当前');
    choosePreset(recipes,'试验配方');
    check(recipes.querySelector('p').textContent.includes('套用 1 层'),'recipe scope');
    editor.setAdjust({contrast:0});
    await press(recipes,'应用');
    check(editor.getAdjust().contrast===25,'recipe applied');
    await press(recipes,'删除');
    check(JSON.parse(localStorage.getItem('meowtu-presets-v1')).recipes.length===0,'recipe deleted');

    const filter=pageGroup('滤镜收藏');
    editor.applyFilter('vintage');
    filter.querySelector('input').value='复古预设';
    await press(filter,'保存当前');
    editor.clearFilter();
    choosePreset(filter,'复古预设');
    await press(filter,'应用');
    check(editor.getFilter()==='vintage','filter favorite applied');
    filter.querySelector('input').value='复古预设';
    await press(filter,'保存当前');
    check($('#statusText').textContent.includes('同名'),'duplicate name blocked');
    const search = document.querySelector('.mt-filter-controls input');
    search.value='高斯';
    search.dispatchEvent(new Event('input',{bubbles:true}));
    check([...$('#filterGrid').querySelectorAll('button')].filter(x=>!x.hidden).length===2,'filter search');

    editor.applyLut({id:'custom',cube:'LUT_3D_SIZE 2\n0 0 0\n1 0 0\n0 1 0\n1 1 0\n0 0 1\n1 0 1\n0 1 1\n1 1 1\n',strength:75});
    const luts=pageGroup('LUT 收藏');
    luts.querySelector('input').value='测试立方';
    await press(luts,'保存当前');
    editor.clearLut();
    choosePreset(luts,'测试立方');
    await press(luts,'应用');
    check(editor.getLut().id==='custom','custom LUT restored');
    await press(pageGroup('LUT 强度预设'),'25%');
    check(editor.getLut().strength===25,'LUT strength preset');

    const brushes=pageGroup('笔尖预设');
    toolParams.brush.size=57;
    brushes.querySelector('input').value='柔笔';
    await press(brushes,'保存当前');
    toolParams.brush.size=40;
    choosePreset(brushes,'柔笔');
    await press(brushes,'应用');
    check(toolParams.brush.size===57 && $('#brushSliders input').value==='57','brush preset applied');

    const textPresets=pageGroup('文字样式模板');
    $('#inTextSize').value='64';
    $('#inTextColor').value='#334477';
    textPresets.querySelector('input').value='标题';
    await press(textPresets,'保存当前');
    $('#inTextSize').value='30';
    choosePreset(textPresets,'标题');
    await press(textPresets,'应用');
    check($('#inTextSize').value==='64','text template applied');

    const snaps=pageGroup('本图调色快照');
    snaps.querySelector('input').value='对比甲';
    await press(snaps,'保存当前');
    editor.setAdjust({contrast:15});
    choosePreset(snaps,'对比甲');
    await press(snaps,'比较当前参数');
    check(snaps.querySelector('p').textContent.includes('25 → 15'),'snapshot diff');
    await press(snaps,'应用调色快照');
    check(editor.getAdjust().contrast===25,'snapshot apply');

    const selections=pageGroup('本图选区记录');
    editor.selRect(0,0,20,20);
    selections.querySelector('input').value='左';
    await press(selections,'保存当前');
    editor.selRect(10,0,30,20);
    choosePreset(selections,'左');
    await press(selections,'恢复选区');
    const restored=editor.selGetMask();
    check(restored[0]===255 && restored[20]===0 && restored.filter(Boolean).length===400,'selection saved and restored');
    newDocument();
    check(selections.querySelector('select').options.length===1,'old selection gone on new doc');

    $('#expScale').value='width';$('#expWidth').value='1200';
    $('#expWidth').dispatchEvent(new Event('input',{bubbles:true}));
    check($('#expSizeInfo + details output').textContent.includes('10.16'),'physical print size');

    document.body.dataset.result='PASS '+count+' '+innerWidth+'x'+innerHeight;
  } catch (error) { document.body.dataset.result='FAIL '+error.stack+' after '+count; }
})();
