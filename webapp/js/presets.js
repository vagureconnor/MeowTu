'use strict';

(() => {
  if (!editor) return;
  const storageKey = 'meowtu-presets-v1';
  const maxLibrarySize = 2 * 1024 * 1024;
  const maxPerGroup = 12;
  const presetGroups = ['recipes', 'curves', 'filters', 'luts', 'brushes', 'text', 'recentFilters'];
  let library = Object.fromEntries(presetGroups.map(group => [group, []]));
  try {
    const stored = JSON.parse(localStorage.getItem(storageKey));
    for (const group of presetGroups) {
      if (Array.isArray(stored?.[group])) {
        library[group] = stored[group].filter(item =>
          typeof item?.name === 'string' && item.name.length <= 36 && item.value != null).slice(0, maxPerGroup);
      }
    }
  } catch {
    // 本地存储不可用时，本次仍可使用预设。
  }

  function persist(group, list) {
    const updated = { ...library, [group]: list };
    const serialized = JSON.stringify(updated);
    if (new Blob([serialized]).size > maxLibrarySize)
      throw Error('预设库最多 2 MiB，请删除较大的旧预设或导出配方文件');
    library = updated;
    try {
      localStorage.setItem(storageKey, serialized);
      return true;
    } catch {
      return false;
    }
  }

  function requireImage() {
    if (!hasImg()) throw Error('请先打开一张图片');
  }

  function node(tag, text, attrs = {}) {
    const element = document.createElement(tag);
    if (text) element.textContent = text;
    for (const [attribute, value] of Object.entries(attrs)) element.setAttribute(attribute, value);
    return element;
  }

  function input(label, attrs = {}) {
    return node('input', null, { 'aria-label': label, ...attrs });
  }

  function action(label, callback) {
    const button = node('button', label, { class: 'mini-btn', type: 'button' });
    button.addEventListener('click', async () => {
      button.disabled = true;
      try { await callback(); }
      catch (error) { setStatus(error.message); }
      finally { button.disabled = false; }
    });
    return button;
  }

  function group(page, label, children, anchor) {
    const details = node('details', null, { class: 'mt-presets' });
    const panel = node('div', null, { class: 'mt-presets-panel' });
    details.append(node('summary', label), panel);
    panel.append(...children);
    const pageEl = document.querySelector('.page[data-page="' + page + '"]');
    if (anchor) anchor.after(details);
    else pageEl.append(details);
    return details;
  }

  function namedPresets({ key, page, title, capture, apply, describe, anchor }) {
    const name = input('预设名称', { placeholder: '预设名称', maxlength: '36' });
    const list = node('select', null, { 'aria-label': title });
    const summary = node('p', '', { class: 'hint', role: 'status' });
    const selected = () => library[key].find(item => item.name === list.value);
    function render() {
      const chosen = list.value;
      list.replaceChildren(node('option', '选择预设', { value: '' }),
        ...library[key].map(item => node('option', item.name, { value: item.name })));
      if (library[key].some(item => item.name === chosen)) list.value = chosen;
      summary.textContent = selected() && describe ? describe(selected().value) : '';
    }
    list.addEventListener('change', render);
    group(page, title, [
      name, action('保存当前', () => {
        const label = name.value.trim();
        if (!label) throw Error('请填写预设名称');
        if (library[key].some(item => item.name === label))
          throw Error('已有同名预设，请换个名称');
        if (library[key].length >= maxPerGroup) throw Error('本组最多保存 12 项，请先删除不用的预设');
        const value = capture();
        const persisted = persist(key, [...library[key], { name: label, value }]);
        render();
        list.value = label;
        render();
        name.value = '';
        setStatus(persisted ? '已保存预设 ' + label : '本次会话已保存，浏览器未提供本地存储');
      }),
      list, action('应用', async () => {
        const item = selected();
        if (!item) throw Error('请先选择预设');
        await apply(item.value, item.name);
      }), action('删除', () => {
        const item = selected();
        if (!item) throw Error('请先选择预设');
        const persisted = persist(key, library[key].filter(value => value !== item));
        render();
        setStatus(persisted ? '已删除预设 ' + item.name : '本次会话已删除，浏览器未更新本地存储');
      }), summary
    ], anchor);
    render();
  }

  namedPresets({
    key: 'recipes', page: 'smart', title: '配方收藏', anchor: $('#recipeInfo'),
    capture() {
      requireImage();
      return editor.exportRecipe();
    },
    describe(recipe) {
      const layers = recipe.layers;
      if (!Array.isArray(layers)) return '配方无效';
      const current = editor.getLayers();
      const matched = Math.min(layers.length, current.length);
      const masks = layers.slice(0, matched).filter(layer => layer?.mask).length;
      return '从底层起按顺序套用 ' + matched + ' 层（共 ' + layers.length +
        ' 层配方），替换所匹配图层的效果与蒙版，其中含 ' + masks + ' 张蒙版。';
    },
    async apply(recipe, name) {
      requireImage();
      const result = await editor.applyRecipe(recipe);
      afterOp('已应用配方 ' + name + '，共 ' + result.applied + ' 层');
    }
  });

  namedPresets({
    key: 'curves', page: 'adjust', title: '曲线收藏', anchor: $('#curveCanvas'),
    capture() {
      requireImage();
      return editor.getCurves();
    },
    apply(curves, name) {
      requireImage();
      editor.setCurves(curves);
      checkpoint('应用曲线预设');
      afterOp('已应用曲线 ' + name);
    }
  });

  function currentFilter() {
    requireImage();
    const id = editor.getFilter();
    if (!window.MTFilters.list.some(filter => filter.id === id)) throw Error('请先应用一个滤镜');
    return { id, params: editor.getFilterParams() };
  }

  function applyFilter(value, name) {
    requireImage();
    if (!window.MTFilters.list.some(filter => filter.id === value.id)) throw Error('滤镜已不可用');
    editor.setFilterLive(value.id, value.params);
    checkpoint('应用滤镜预设');
    afterOp('已应用滤镜 ' + name);
  }

  namedPresets({
    key: 'filters', page: 'filters', title: '滤镜收藏', anchor: $('#filterGrid'),
    capture: currentFilter, apply: applyFilter
  });

  const filters = window.MTFilters?.list || [];
  if (filters.length) {
    const search = input('按名称或分类筛选滤镜', { type: 'search', placeholder: '搜索滤镜' });
    const classification = node('select', null, { 'aria-label': '滤镜分类' });
    for (const [value, label] of Object.entries({
      all: '全部分类', style: '风格', blur: '模糊与降噪', detail: '锐化与细节',
      transform: '画面变形', color: '色调处理', special: '纹理与光效'
    })) classification.append(node('option', label, { value }));
    const categories = {
      blur: ['gaussianBlur', 'motionBlur', 'radialBlur', 'surfaceBlur', 'medianDenoise'],
      detail: ['usmSharpen', 'emboss', 'sketch'],
      transform: ['twirl', 'wave', 'ripple', 'spherize', 'wind'],
      color: ['bw', 'gradientMap', 'posterize', 'threshold', 'invert', 'levelsAuto'],
      special: ['addNoise', 'clouds', 'lensFlare', 'halo', 'mosaic', 'softglow']
    };
    const buttons = Array.from($('#filterGrid').querySelectorAll('button')).slice(1);
    const updateFilterDisplay = () => {
      const query = search.value.trim().toLowerCase();
      const category = classification.value;
      filters.forEach((filter, index) => {
        const groupName = Object.keys(categories).find(key => categories[key].includes(filter.id)) || 'style';
        const matched = filter.name.toLowerCase().includes(query) || filter.id.toLowerCase().includes(query);
        if (buttons[index]) buttons[index].hidden = !(matched && (category === 'all' || category === groupName));
      });
    };
    search.addEventListener('input', updateFilterDisplay);
    classification.addEventListener('change', updateFilterDisplay);
    const controls = node('div', null, { class: 'mt-filter-controls' });
    controls.append(search, classification);
    $('#filterGrid').before(controls);

    const recent = node('select', null, { 'aria-label': '最近使用的滤镜' });
    const renderRecent = () => {
      const selected = recent.value;
      recent.replaceChildren(node('option', '选择最近使用', { value: '' }),
        ...library.recentFilters.map((item, index) => node('option', item.name, { value: String(index) })));
      if (selected && library.recentFilters[Number(selected)]) recent.value = selected;
    };
    group('filters', '最近使用的滤镜', [
      recent,
      action('应用', () => {
        if (recent.value === '') throw Error('请先选择滤镜');
        const item = library.recentFilters[Number(recent.value)];
        applyFilter(item.value, item.name);
      }),
      action('清空记录', () => {
        persist('recentFilters', []);
        renderRecent();
        setStatus('已清空最近使用记录');
      })
    ], controls);

    const signature = value => JSON.stringify(value);
    let lastSignature = null;
    editor.on('state', state => {
      if (!$('#filterDlg').hidden || !state.hasImage) return;
      const filter = filters.find(item => item.id === state.filter);
      if (!filter) { lastSignature = null; return; }
      const value = { id: filter.id, params: state.filterParams };
      const nextSignature = signature(value);
      if (nextSignature === lastSignature) return;
      lastSignature = nextSignature;
      const latest = [{ name: filter.name, value }, ...library.recentFilters.filter(
        entry => signature(entry.value) !== nextSignature)].slice(0, 8);
      try {
        persist('recentFilters', latest);
        renderRecent();
      } catch {
        // 收藏空间用完时不阻断编辑。
      }
    });
    renderRecent();
  }

  namedPresets({
    key: 'luts', page: 'filters', title: 'LUT 收藏', anchor: $('#btnLutImport'),
    capture() {
      requireImage();
      const value = editor.getLut();
      if (!value) throw Error('请先应用一个 LUT');
      return value;
    },
    apply(value, name) {
      requireImage();
      if (value.id === 'custom') window.MTLut.parseCube(value.cube);
      else if (!window.MTLut.list.some(item => item.id === value.id)) throw Error('LUT 已不可用');
      editor.applyLut(value);
      afterOp('已应用 LUT ' + name);
    }
  });

  const strengthActions = [25, 50, 75, 100].map(strength => action(strength + '%', () => {
    requireImage();
    const value = editor.getLut();
    if (!value) throw Error('请先应用一个 LUT');
    editor.applyLut({ ...value, strength });
    afterOp('LUT 强度已设为 ' + strength + '%');
  }));
  group('filters', 'LUT 强度预设', strengthActions, $('#lutStrengthBox'));

  namedPresets({
    key: 'brushes', page: 'brush', title: '笔尖预设', anchor: $('#brushSliders'),
    capture() {
      if (paintToolIsShape()) throw Error('请先切换到画笔、橡皮擦或涂抹');
      return { tool: paintTool, params: { ...toolParams[paintTool] } };
    },
    describe(value) {
      const spec = PAINT_TOOLS.find(tool => tool.id === value.tool);
      return spec && value.params ? spec.name + ' · ' + value.params.size + ' px · 硬度 ' + value.params.hard + '%' : '';
    },
    apply(value, name) {
      const spec = PAINT_TOOLS.find(tool => tool.id === value.tool);
      if (!spec || !value.params) throw Error('笔尖预设无效');
      for (const [key, , minimum, maximum] of spec.sliders) {
        const v = Number(value.params[key]);
        if (!Number.isFinite(v)) throw Error('笔尖预设数值无效');
        toolParams[spec.id][key] = Math.max(minimum, Math.min(maximum, v));
      }
      $('#brushTools [data-ptool="' + spec.id + '"]').click();
      setStatus('已恢复笔尖预设 ' + name);
    }
  });

  namedPresets({
    key: 'text', page: 'text', title: '文字样式模板', anchor: $('#btnAddText'),
    capture() {
      return { size: Number($('#inTextSize').value), color: $('#inTextColor').value,
        bold: $('#chkTextBold').checked };
    },
    apply(value, name) {
      $('#inTextSize').value = Math.max(8, Math.min(400, value.size || 48));
      $('#inTextColor').value = value.color;
      $('#chkTextBold').checked = !!value.bold;
      setStatus('已选用文字样式 ' + name + '，添加文字时生效');
    }
  });

  function sessionList(page, title, capture, actions, describe) {
    let entries = new Map();
    let documentImage;
    const list = node('select', null, { 'aria-label': title });
    const label = input('名称', { placeholder: '名称', maxlength: '36' });
    const status = node('p', '', { class: 'hint', role: 'status' });
    function checkDocument() {
      const current = hasImg() ? editor.getOriginal() : null;
      if (documentImage !== current) {
        documentImage = current;
        entries = new Map();
        render();
      }
    }
    function render(selected = list.value) {
      list.replaceChildren(node('option', '请选择', { value: '' }),
        ...Array.from(entries.keys(), name => node('option', name, { value: name })));
      if (entries.has(selected)) list.value = selected;
      status.textContent = entries.has(list.value) ? describe(entries.get(list.value).value) : '';
    }
    list.addEventListener('change', () => render());
    group(page, title, [
      label, action('保存当前', () => {
        requireImage();
        checkDocument();
        const name = label.value.trim();
        if (!name || entries.has(name)) throw Error('请填写尚未使用的名称');
        if (entries.size >= maxPerGroup) throw Error('最多保存 12 项，请先删除不用的记录');
        const item = capture();
        const total = item.bytes + Array.from(entries.values()).reduce((sum, entry) => sum + entry.bytes, 0);
        if (total > 32 * 1024 * 1024) throw Error('保存的记录超过 32 MiB，请先删除旧记录');
        entries.set(name, item);
        label.value = '';
        render(name);
      }),
      list, ...Object.entries(actions).map(([name, callback]) => action(name, () => {
        checkDocument();
        const item = entries.get(list.value);
        if (!item) throw Error('请先选择记录');
        const message = callback(item.value);
        render();
        if (message) status.textContent = message;
      })), action('删除记录', () => {
        checkDocument();
        if (!entries.delete(list.value)) throw Error('请先选择记录');
        render();
      }),
      status
    ]);
    editor.on('state', checkDocument);
    render();
  }

  sessionList('adjust', '本图调色快照', () => ({
    bytes: 0, value: { params: editor.getAdjust(), curves: editor.getCurves() }
  }), {
    '比较当前参数': ({ params, curves }) => {
      const current = editor.getAdjust();
      const differences = Object.entries(params)
        .filter(([key, before]) => current[key] !== before)
        .map(([key, before]) => {
          const label = ADJUST.find(item => item.key === key)?.label || key;
          return label + ' ' + before + ' → ' + current[key];
        });
      if (JSON.stringify(curves) !== JSON.stringify(editor.getCurves())) differences.push('曲线已变化');
      return differences.length ? differences.join(' · ') : '调节参数和曲线相同';
    },
    '应用调色快照': ({ params, curves }) => {
      requireImage();
      editor.beginOp('应用调色快照');
      editor.setAdjust(params);
      editor.setCurves(curves);
      editor.endOp();
      afterOp('已应用调色快照');
    }
  }, () => '保存曝光等基础调节及曲线，适用于当前文档中的图层。');

  sessionList('select', '本图选区记录', () => {
    const mask = editor.selGetMask();
    if (!mask || !mask.some(value => value !== 0)) throw Error('请先创建选区');
    return { value: { ...imgSize(), mask }, bytes: mask.byteLength };
  }, {
    '恢复选区': ({ w, h, mask }) => {
      const size = imgSize();
      if (!size || w !== size.w || h !== size.h) throw Error('画布尺寸已经变化');
      editor.selSetMask(mask);
      return '已恢复选区';
    }
  }, value => value.w + ' × ' + value.h + ' px · 使用记录时的画布坐标');

  // PNG 已压缩。ZIP 使用 store 模式，逐块计算 CRC32 并直接引用原 Blob。
  const crcTable = Uint32Array.from({ length: 256 }, (_, value) => {
    for (let bit = 0; bit < 8; bit++) value = (value >>> 1) ^ (value & 1 ? 0xedb88320 : 0);
    return value;
  });

  async function crc32(blob) {
    let crc = 0xffffffff;
    const reader = blob.stream().getReader();
    try {
      while (true) {
        const { done, value } = await reader.read();
        if (done) return (crc ^ 0xffffffff) >>> 0;
        for (const byte of value) crc = (crc >>> 8) ^ crcTable[(crc ^ byte) & 0xff];
      }
    } finally {
      reader.releaseLock();
    }
  }

  function zipRecord(length, signature) {
    const header = new DataView(new ArrayBuffer(length));
    header.setUint32(0, signature, true);
    return header;
  }

  async function zipResults(links) {
    const encoder = new TextEncoder();
    const chunks = [], directory = [];
    const used = new Set();
    let offset = 0, directoryLength = 0;
    const limit = 200 * 1024 * 1024;
    for (const link of links) {
      const response = await fetch(link.href);
      if (!response.ok) throw Error('部分下载结果已失效，请重新处理');
      const blob = await response.blob();
      if (offset + blob.size > limit) throw Error('批量结果超过 200 MiB，请使用单张链接或缩小批次');
      const stem = link.download.replace(/^\.+|\.png$/gi, '').replace(/[\/:*?"<>|]/g, '_') || '图片';
      let candidate = stem + '.png', suffix = 2;
      while (used.has(candidate.toLowerCase())) candidate = stem + ' (' + suffix++ + ').png';
      used.add(candidate.toLowerCase());
      const name = encoder.encode(candidate);
      const crc = await crc32(blob);

      const local = zipRecord(30, 0x04034b50);
      local.setUint16(4, 20, true);             // ZIP 2.0
      local.setUint16(6, 0x0800, true);         // 文件名 UTF-8
      local.setUint16(12, 33, true);            // 1980-01-01 DOS 日期
      local.setUint32(14, crc, true);
      local.setUint32(18, blob.size, true);
      local.setUint32(22, blob.size, true);
      local.setUint16(26, name.length, true);

      const entry = zipRecord(46, 0x02014b50);
      entry.setUint16(4, 20, true);
      entry.setUint16(6, 20, true);
      entry.setUint16(8, 0x0800, true);
      entry.setUint16(14, 33, true);
      entry.setUint32(16, crc, true);
      entry.setUint32(20, blob.size, true);
      entry.setUint32(24, blob.size, true);
      entry.setUint16(28, name.length, true);
      entry.setUint32(42, offset, true);
      chunks.push(local.buffer, name, blob);
      directory.push(entry.buffer, name);
      offset += local.byteLength + name.length + blob.size;
      directoryLength += entry.byteLength + name.length;
    }
    const end = zipRecord(22, 0x06054b50);
    end.setUint16(8, links.length, true);
    end.setUint16(10, links.length, true);
    end.setUint32(12, directoryLength, true);
    end.setUint32(16, offset, true);
    return new Blob([...chunks, ...directory, end.buffer], { type: 'application/zip' });
  }

  $('#batchClear').after(action('下载结果 ZIP', async () => {
    const links = Array.from($('#batchResult').querySelectorAll('a[download]')).filter(
      link => link.href.startsWith('blob:'));
    if (!links.length) throw Error('没有可打包的批量结果');
    if (links.length > 1000) throw Error('ZIP 最多支持 1000 张，请缩小批次');
    setStatus('正在整理 ' + links.length + ' 张图片');
    const archive = await zipResults(links);
    downloadBlob(archive, expDefaultName() + '-batch.zip');
    setStatus('已请求下载 ZIP，共 ' + links.length + ' 张图片');
  }));

  const dpi = input('打印密度 DPI', { type: 'number', min: '1', max: '2400', value: '300' });
  const printSize = node('output', '', { 'aria-live': 'polite' });
  const updatePrint = () => {
    const inchesPerPixel = 1 / Number(dpi.value);
    const size = expTargetSize();
    if (!size || !Number.isFinite(inchesPerPixel) || dpi.valueAsNumber < 1 ||
        dpi.valueAsNumber > 2400 || size.w <= 0 || size.h <= 0) {
      printSize.textContent = '请输入有效的输出尺寸及 1–2400 DPI';
      return;
    }
    const width = size.w * inchesPerPixel, height = size.h * inchesPerPixel;
    printSize.textContent = (width * 2.54).toFixed(2) + ' × ' + (height * 2.54).toFixed(2) +
      ' 厘米 · ' + width.toFixed(2) + ' × ' + height.toFixed(2) + ' 英寸';
  };
  const printPreview = node('details', null, { class: 'mt-presets' });
  const printFields = node('div', null, { class: 'mt-presets-panel' });
  const dpiLabel = node('label', '打印密度 ');
  dpiLabel.append(dpi);
  printFields.append(dpiLabel, printSize);
  printPreview.append(node('summary', '打印尺寸预览'), printFields);
  $('#expSizeInfo').after(printPreview);
  for (const field of [dpi, $('#expScale'), $('#expWidth')]) {
    field.addEventListener('input', updatePrint);
    field.addEventListener('change', updatePrint);
  }
  printPreview.addEventListener('toggle', () => { if (printPreview.open) updatePrint(); });
  $('#btnExportDlg').addEventListener('click', updatePrint);
})();

