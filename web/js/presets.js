'use strict';
/* 内置工具（自定义保存类已按 Chong 要求删除：曲线/滤镜/LUT收藏、最近使用、
   笔尖预设、文字模板、本图调色快照、选区记录；旧本地数据一并清除）。 */
(() => {
  if (!editor) return;
  try { localStorage.removeItem('meowtu-presets-v1'); } catch {}
  function requireImage() { if (!hasImg()) throw Error('请先打开一张图片'); }
  function node(tag, text, attrs = {}) {
    const element = document.createElement(tag);
    if (text) element.textContent = text;
    for (const [a, v] of Object.entries(attrs)) element.setAttribute(a, v);
    return element;
  }
  function input(label, attrs = {}) { return node('input', null, { 'aria-label': label, ...attrs }); }
  function action(label, callback) {
    const button = node('button', label, { class: 'mini-btn', type: 'button' });
    button.addEventListener('click', async () => {
      button.disabled = true;
      try { await callback(); } catch (e) { setStatus(e.message); }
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
    if (anchor) anchor.after(details); else pageEl.append(details);
    return details;
  }
  // 滤镜搜索 + 分类筛选（内置）
  const filters = window.MTFilters?.list || [];
  if (filters.length) {
    const search = input('按名称或分类筛选滤镜', { type: 'search', placeholder: '搜索滤镜' });
    const classification = node('select', null, { 'aria-label': '滤镜分类' });
    for (const [value, label] of Object.entries({
      all: '全部分类', style: '风格', blur: '模糊与降噪', detail: '锐化与细节',
      transform: '画面变形', color: '色调处理', special: '纹理与光效'
    })) classification.append(node('option', label, { value }));
    const categories = {
      blur: ['gaussianBlur','motionBlur','radialBlur','surfaceBlur','medianDenoise'],
      detail: ['usmSharpen','emboss','sketch'],
      transform: ['twirl','wave','ripple','spherize','wind'],
      color: ['bw','gradientMap','posterize','threshold','invert','levelsAuto'],
      special: ['addNoise','clouds','lensFlare','halo','mosaic','softglow']
    };
    const buttons = Array.from($('#filterGrid').querySelectorAll('button')).slice(1);
    const update = () => {
      const q = search.value.trim().toLowerCase(), cat = classification.value;
      filters.forEach((f, i) => {
        const g = Object.keys(categories).find(k => categories[k].includes(f.id)) || 'style';
        const matched = f.name.toLowerCase().includes(q) || f.id.toLowerCase().includes(q);
        if (buttons[i]) buttons[i].hidden = !(matched && (cat === 'all' || cat === g));
      });
    };
    search.addEventListener('input', update);
    classification.addEventListener('change', update);
    const controls = node('div', null, { class: 'mt-filter-controls' });
    controls.append(search, classification);
    $('#filterGrid').before(controls);
  }
  // LUT 强度快捷键（内置）
  const strengthActions = [25, 50, 75, 100].map(strength => action(strength + '%', () => {
    requireImage();
    const value = editor.getLut();
    if (!value) throw Error('请先应用一个 LUT');
    editor.applyLut({ ...value, strength });
    afterOp('LUT 强度已设为 ' + strength + '%');
  }));
  group('filters', 'LUT 强度预设', strengthActions, $('#lutStrengthBox'));
  // 打印尺寸预览（内置）
  const dpi = input('打印密度 DPI', { type: 'number', min: '1', max: '2400', value: '300' });
  const printSize = node('output', '', { 'aria-live': 'polite' });
  const updatePrint = () => {
    const size = expTargetSize();
    if (!size || dpi.valueAsNumber < 1 || dpi.valueAsNumber > 2400 || size.w <= 0 || size.h <= 0) {
      printSize.textContent = '请输入有效的输出尺寸及 1–2400 DPI'; return;
    }
    const w = size.w / dpi.valueAsNumber, h = size.h / dpi.valueAsNumber;
    printSize.textContent = (w * 2.54).toFixed(2) + ' × ' + (h * 2.54).toFixed(2) +
      ' 厘米 · ' + w.toFixed(2) + ' × ' + h.toFixed(2) + ' 英寸';
  };
  const printPreview = node('details', null, { class: 'mt-presets' });
  const printFields = node('div', null, { class: 'mt-presets-panel' });
  const dpiLabel = node('label', '打印密度 '); dpiLabel.append(dpi);
  printFields.append(dpiLabel, printSize);
  printPreview.append(node('summary', '打印尺寸预览'), printFields);
  $('#expSizeInfo').after(printPreview);
  for (const f of [dpi, $('#expScale'), $('#expWidth')]) {
    f.addEventListener('input', updatePrint); f.addEventListener('change', updatePrint);
  }
  printPreview.addEventListener('toggle', () => { if (printPreview.open) updatePrint(); });
  $('#btnExportDlg').addEventListener('click', updatePrint);
})();
