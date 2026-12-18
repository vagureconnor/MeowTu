// 由 cjrig/gen-nl.js 生成：解析逻辑逐字取自 nl/parse.js、词库内嵌自 nl/lexicon.json。
// nl/ 为源头（其 44 项测试管那边）；要改解析/词库请改 nl/ 后重跑生成器。本文件供网页版「一句话修图」使用。
(function (g) {
'use strict';
const LEX = {"attrs":[{"base":38,"dir":1,"op":"skyBlue","words":["更蓝","蓝一些","蓝一点","天蓝","蔚蓝"]},{"base":34,"dir":1,"op":"hueGreen","words":["更绿","绿一点","绿一些","翠绿","青绿"]},{"base":34,"dir":1,"op":"skinWhiten","words":["美白","白一点","白一些","显白","变白","白皙","红润","气色","好气色","透亮肌"]},{"base":38,"dir":1,"op":"skinSmooth","words":["磨皮","嫩肤","美肤","皮肤光滑","去瑕疵","匀肤","祛痘","去油光","去黑眼圈"]},{"base":29,"dir":1,"op":"blur","words":["虚化","景深","光斑","背景模糊","虚掉","大光圈"]},{"base":25,"dir":1,"op":"soften","words":["柔焦","柔和","柔化","梦幻","朦胧","柔光","柔润","奶油感","仙气","雾化"]},{"base":34,"dir":1,"op":"dehaze","words":["去雾","去灰","除雾","雾感","干净"]},{"base":38,"dir":1,"op":"sharpen","words":["锐化","锐利","清晰","清楚","锐一点","细节拉满","更锐","拉细节","纹理","解析力"]},{"base":29,"dir":1,"op":"clarity","words":["通透","质感","层次感","立体感","清晰度","清透","清澈","空气感","水润"]},{"base":34,"dir":1,"op":"brightness","words":["提亮","增亮","打亮","变亮","亮堂","明亮","亮一些","亮一点","亮","补光","打光","调亮","提高亮度","加曝光","透亮"]},{"base":34,"dir":-1,"op":"brightness","words":["压暗","变暗","暗一些","暗一点","调暗","暗","压光","收光","减曝光","压曝光","降低亮度","发白","惨白"]},{"base":29,"dir":1,"op":"contrast","words":["对比强","对比度高","拉对比","对比拉满","对比强一点","对比"]},{"base":25,"dir":-1,"op":"contrast","words":["对比弱","降低对比","对比柔和"]},{"base":34,"dir":1,"op":"saturation","words":["鲜艳","艳丽","浓郁","鲜亮","饱和","色彩丰富","颜色重","更艳","艳一点","拉饱和","绚丽","缤纷","明艳","色彩饱满"]},{"base":29,"dir":-1,"op":"saturation","words":["清淡","寡淡","淡雅","素雅","降低饱和","颜色淡","淡一点","低饱和","降饱和","去饱和","莫兰迪","颜色浅"]},{"base":29,"dir":1,"op":"vibrance","words":["自然饱和","鲜活"]},{"base":25,"dir":1,"op":"temperature","words":["暖色","偏暖","暖一点","暖色调","黄一点","更暖","暖","暖黄","加暖","暖洋洋","冬日暖阳"]},{"base":25,"dir":-1,"op":"temperature","words":["冷色","偏冷","清冷","冷一点","冷色调","更冷","冷","加冷","冰蓝","冷白","冷峻"]},{"base":34,"dir":-1,"op":"highlights","words":["压高光","高光压一下","亮部压暗"]},{"base":29,"dir":1,"op":"highlights","words":["提高光","亮部提亮"]},{"base":34,"dir":1,"op":"shadows","words":["提暗部","阴影提亮","暗部提亮","暗部亮一点"]},{"base":29,"dir":-1,"op":"shadows","words":["压暗部","阴影压暗","暗部压暗"]},{"base":34,"dir":1,"op":"denoise","words":["降噪","去噪","去噪点"]},{"base":25,"dir":1,"op":"grain","words":["颗粒感","加颗粒","噪点感"]},{"base":34,"dir":1,"op":"vignette","words":["暗角","加暗角"]},{"base":100,"dir":1,"op":"bw","words":["黑白","单色","去色"]}],"complaints":[{"ops":[{"delta":30,"op":"brightness"},{"delta":19,"op":"shadows"}],"words":["太暗","太黑","好暗","好黑","曝光不足","欠曝","看不清","黑乎乎"]},{"ops":[{"delta":-27,"op":"brightness"},{"delta":-27,"op":"highlights"}],"words":["太亮","太曝","过曝","曝光过度","亮瞎","白花花"]},{"ops":[{"delta":30,"op":"dehaze"},{"delta":19,"op":"contrast"},{"delta":15,"op":"saturation"}],"words":["灰蒙蒙","雾蒙蒙","发灰","灰扑扑","有层雾","不通透","蒙了层灰"]},{"ops":[{"delta":-23,"op":"temperature"}],"words":["偏黄","发黄","太黄","黄不拉几"]},{"ops":[{"delta":19,"op":"temperature"}],"words":["偏蓝","发蓝","太蓝","蓝幽幽"]},{"ops":[{"delta":19,"op":"tint"}],"words":["偏绿","发绿","太绿"]},{"ops":[{"delta":-27,"op":"saturation"}],"words":["颜色太重","太艳","艳俗","饱和太高"]},{"ops":[{"delta":27,"op":"saturation"}],"words":["太素","没颜色","寡淡无味","颜色太淡"]},{"ops":[{"delta":30,"op":"sharpen"},{"delta":19,"op":"clarity"}],"words":["太糊","糊了","不清晰","模糊不清","肉","发虚","拍糊"]},{"ops":[{"delta":30,"op":"denoise"}],"words":["噪点多","噪点太多","颗粒太多","麻点"]},{"ops":[{"delta":27,"op":"brightness"}],"region":"portrait","words":["人太黑","脸太黑","人像黑","脸黑"]},{"ops":[{"delta":30,"op":"skyBlue"},{"delta":15,"op":"saturation"}],"region":"sky","words":["天空太白","天空白","天空没颜色","天不蓝"]},{"ops":[{"delta":-15,"op":"temperature"},{"delta":15,"op":"skinWhiten"}],"region":"portrait","words":["脸黄","脸色黄","脸色不好"]},{"ops":[{"delta":27,"op":"blur"}],"region":"background","words":["背景太乱","背景杂乱","背景抢镜"]},{"ops":[{"delta":19,"op":"soften"}],"words":["太锐","锐过头","锐化过度"]},{"ops":[{"delta":19,"op":"shadows"},{"delta":-19,"op":"highlights"}],"words":["死黑","死白","没细节"]},{"ops":[{"delta":30,"op":"dehaze"},{"delta":19,"op":"clarity"}],"words":["像蒙了层纱","蒙了层纱"]},{"ops":[{"delta":-30,"op":"highlights"},{"delta":19,"op":"skyBlue"}],"region":"sky","words":["天空一片白","天空白花花"]},{"ops":[{"delta":30,"op":"skyBlue"},{"delta":15,"op":"saturation"}],"region":"water","words":["海不够蓝","水不够蓝"]},{"ops":[{"delta":19,"op":"tint"}],"region":"water","words":["水发绿"]},{"ops":[{"delta":-23,"op":"saturation"}],"region":"greenery","words":["绿色太假","草绿得发荧光","绿得发假"]},{"ops":[{"delta":-23,"op":"saturation"}],"words":["颜色太冲","太冲了"]},{"ops":[{"delta":27,"op":"contrast"}],"words":["照片太平","太平面"]},{"ops":[{"delta":23,"op":"contrast"},{"delta":15,"op":"clarity"}],"words":["没有层次感","没层次"]},{"ops":[{"delta":-27,"op":"highlights"}],"words":["高光刺眼","亮部刺眼"]},{"ops":[{"delta":27,"op":"shadows"}],"words":["阴影太重","阴影重"]},{"ops":[{"delta":-27,"op":"highlights"}],"words":["灯光过曝","光过曝"]},{"ops":[{"delta":30,"op":"skinSmooth"}],"region":"portrait","words":["油光满面","脸油","痘印明显","痘痘明显"]},{"ops":[{"delta":23,"op":"skinWhiten"},{"delta":11,"op":"saturation"}],"region":"portrait","words":["气色差","脸色惨白","惨白"]},{"ops":[{"delta":27,"op":"skinWhiten"}],"region":"portrait","words":["皮肤暗沉","晒得太黑","晒黑了"]},{"ops":[{"delta":-19,"op":"temperature"},{"delta":19,"op":"brightness"}],"words":["白墙拍成黄色","雪是灰的","雪拍成灰"]},{"ops":[{"delta":27,"op":"blur"}],"words":["主体不突出","主体不明显"]},{"ops":[{"delta":19,"op":"soften"}],"words":["光线太硬","光太硬"]},{"ops":[{"delta":15,"op":"saturation"},{"delta":15,"op":"clarity"}],"words":["照片显旧","显旧"]},{"ops":[{"delta":23,"op":"saturation"},{"delta":11,"op":"temperature"}],"region":"food","words":["没食欲","看起来不好吃"]},{"ops":[{"delta":19,"op":"temperature"},{"delta":15,"op":"saturation"}],"words":["日落不红","晚霞不红"]},{"ops":[{"delta":27,"op":"dehaze"}],"words":["远处看不清","远处雾蒙蒙"]}],"degrees":[{"mult":0.55,"words":["稍微","略微","微微","略"]},{"mult":0.65,"words":["少许","小一点"]},{"mult":0.8,"words":["一点","一些","点"]},{"mult":1.35,"words":["多一点","多些","多"]},{"mult":1.5,"words":["很","挺","蛮"]},{"mult":1.8,"words":["非常","特别","超","超级"]},{"mult":2.2,"words":["极","最","拉满","爆","狠狠","全开","到顶","最高"]},{"mult":0.45,"words":["一点点","一点儿"]},{"mult":0.7,"words":["有点"]},{"mult":1.3,"words":["明显"]}],"nouns":["月亮","太阳","星星","月光","阳光"],"paramNames":{"亮度":"brightness","对比度":"contrast","曝光":"exposure","清晰度":"clarity","白色":"whites","自然饱和":"vibrance","色温":"temperature","色调":"tint","锐化":"sharpen","锐度":"sharpen","阴影":"shadows","饱和度":"saturation","高光":"highlights","黑色":"blacks"},"regions":[{"id":"sky","words":["天空","蓝天","天上","白云","云朵","云","天","晚霞","朝霞","夕阳","星空","云层"]},{"id":"portrait","words":["人像","人物","人脸","脸部","脸蛋","脸色","肤色","皮肤","面部","主角","模特","脸","人","五官","眼睛","头发","身上","自拍","小姐姐","姑娘","妹子"]},{"id":"background","words":["背景","后面","后景","身后","远处","远景","环境","周围","杂物"]},{"id":"foreground","words":["前景","前面","近景","近处"]},{"id":"greenery","words":["绿植","草地","草坪","树叶","树木","植被","植物","树","草","花","花草","森林","叶子"]},{"id":"water","words":["大海","海水","海面","湖水","湖面","水面","河水","海洋","海","倒影","江面","溪流","泳池","水里"]},{"id":"food","words":["食物","美食","吃的","菜品","饭菜","菜","餐食","这道菜"]},{"id":"night","words":["夜景","夜晚","夜间","晚上","夜里","夜空","灯光","霓虹","路灯"]},{"id":"global","words":["整体","画面","照片","全图","整个","全部","全局","整张","图片","这张图","整幅"]}],"styles":[{"ops":[{"delta":23,"op":"contrast"},{"delta":-15,"op":"saturation"},{"delta":-8,"op":"temperature"},{"delta":-19,"op":"highlights"},{"delta":19,"op":"vignette"}],"words":["电影感","电影色调","大片感"]},{"ops":[{"delta":19,"op":"brightness"},{"delta":-15,"op":"saturation"},{"delta":-15,"op":"contrast"},{"delta":-6,"op":"temperature"}],"words":["日系","小清新","清新风"]},{"ops":[{"delta":15,"op":"temperature"},{"delta":-23,"op":"saturation"},{"delta":-11,"op":"contrast"},{"delta":23,"op":"vignette"}],"words":["复古","怀旧","老照片"]},{"ops":[{"delta":15,"op":"contrast"},{"delta":-11,"op":"saturation"},{"delta":27,"op":"grain"},{"delta":8,"op":"temperature"}],"words":["胶片","胶片感","菲林"]},{"ops":[{"delta":11,"op":"temperature"},{"delta":19,"op":"saturation"},{"delta":19,"op":"contrast"},{"delta":-8,"op":"tint"}],"words":["港风","港片"]},{"ops":[{"delta":11,"op":"brightness"},{"delta":15,"op":"contrast"},{"delta":15,"op":"saturation"}],"words":["ins风","网红风"]},{"ops":[{"delta":27,"op":"saturation"},{"delta":11,"op":"temperature"},{"delta":15,"op":"sharpen"}],"region":"global","words":["美食诱人","食欲感","好吃的样子"]},{"ops":[{"delta":19,"op":"brightness"},{"delta":19,"op":"contrast"},{"delta":15,"op":"saturation"},{"delta":19,"op":"denoise"}],"region":"global","words":["夜景增强","夜景模式"]},{"ops":[{"delta":100,"op":"bw"},{"delta":23,"op":"contrast"}],"words":["黑白大片"]},{"ops":[{"delta":15,"op":"saturation"},{"delta":11,"op":"clarity"}],"words":["油画感","油画"]},{"ops":[{"delta":30,"op":"saturation"},{"delta":23,"op":"contrast"},{"delta":-15,"op":"temperature"},{"delta":15,"op":"tint"}],"words":["赛博朋克","霓虹感"]},{"ops":[{"delta":23,"op":"hueGreen"},{"delta":-8,"op":"temperature"},{"delta":11,"op":"saturation"}],"words":["森系","森林感"]},{"ops":[{"delta":-11,"op":"temperature"},{"delta":15,"op":"tint"},{"delta":19,"op":"contrast"},{"delta":11,"op":"saturation"}],"words":["青橙","青橙色调"]},{"ops":[{"delta":11,"op":"contrast"},{"delta":-8,"op":"saturation"},{"delta":11,"op":"clarity"}],"words":["富士色","富士"]},{"ops":[{"delta":19,"op":"brightness"},{"delta":-11,"op":"saturation"},{"delta":-4,"op":"temperature"}],"words":["韩系","韩式"]},{"ops":[{"delta":27,"op":"tint"},{"delta":23,"op":"saturation"},{"delta":-8,"op":"temperature"}],"words":["蒸汽波"]},{"ops":[{"delta":11,"op":"brightness"},{"delta":-15,"op":"saturation"},{"delta":15,"op":"vignette"},{"delta":8,"op":"temperature"}],"words":["拍立得","宝丽来"]},{"ops":[{"delta":15,"op":"contrast"},{"delta":11,"op":"saturation"},{"delta":19,"op":"grain"}],"words":["CCD感","数码复古"]},{"ops":[{"delta":15,"op":"brightness"},{"delta":15,"op":"soften"},{"delta":8,"op":"temperature"},{"delta":-11,"op":"saturation"}],"words":["奶油风","奶油色调"]},{"ops":[{"delta":-30,"op":"saturation"},{"delta":-11,"op":"contrast"},{"delta":8,"op":"brightness"}],"words":["莫兰迪色","高级灰","灰调"]},{"ops":[{"delta":-23,"op":"temperature"},{"delta":11,"op":"saturation"}],"words":["蓝调","夜色蓝调"]},{"ops":[{"delta":23,"op":"vignette"},{"delta":15,"op":"contrast"},{"delta":8,"op":"temperature"}],"words":["氛围感","故事感"]},{"ops":[{"delta":15,"op":"contrast"},{"delta":-19,"op":"saturation"}],"words":["高级感","冷淡风"]},{"ops":[{"delta":19,"op":"soften"},{"delta":11,"op":"saturation"}],"words":["水彩","水彩感"]},{"ops":[{"delta":27,"op":"temperature"},{"delta":15,"op":"saturation"}],"words":["落日感","黄昏感","金色时刻"]},{"ops":[{"delta":15,"op":"brightness"},{"delta":19,"op":"saturation"},{"delta":4,"op":"temperature"}],"words":["夏日感","海岛风","度假风"]},{"ops":[{"delta":15,"op":"brightness"},{"delta":8,"op":"saturation"},{"delta":11,"op":"soften"}],"words":["青春感","初恋感","校园风"]}],"unsupported":["瘦脸","大眼","瘦身","长腿","换天空","换背景","去掉路人","去路人","消除笔","变高清","超分","放大不糊","修复老照片","上色","黑白上色","抠图换头","美颜相机","去水印","去电线","睁眼","换发型","染发","涂口红","老照片上色","去皱纹","去白头发","微笑","换表情","去影子","去反光","无损放大","提高分辨率","加雪","加樱花","加彩虹","白天变黑夜","画眉毛","戴美瞳","变年轻","换脸","换装","化妆"]};

// 预处理：所有词按长度降序（长词优先，避免「天空」被「天」抢、「自然饱和」被「饱和」抢）
function flatWords(groups, key) {
  const out = [];
  for (const g of groups) for (const w of g[key || 'words']) out.push({ w, g });
  out.sort((a, b) => b.w.length - a.w.length);
  return out;
}
const REGION_WORDS = flatWords(LEX.regions);
const ATTR_WORDS = flatWords(LEX.attrs);
const DEGREE_WORDS = flatWords(LEX.degrees);
const COMPLAINT_WORDS = flatWords(LEX.complaints);
const STYLE_WORDS = flatWords(LEX.styles);
const PARAM_ENTRIES = Object.entries(LEX.paramNames).sort((a, b) => b[0].length - a[0].length);

const CN_NUM = { 一: 1, 二: 2, 两: 2, 三: 3, 四: 4, 五: 5, 六: 6, 七: 7, 八: 8, 九: 9 };
function cnToNum(s) {
  if (/^\d+$/.test(s)) return parseInt(s, 10);
  if (s === '十') return 10;
  if (s === '百') return 100;
  let m = s.match(/^([一二两三四五六七八九])?十([一二两三四五六七八九])?$/);
  if (m) return (m[1] ? CN_NUM[m[1]] : 1) * 10 + (m[2] ? CN_NUM[m[2]] : 0);
  if (CN_NUM[s]) return CN_NUM[s];
  return null;
}

function findRegion(clause) {
  for (const { w, g } of REGION_WORDS) if (clause.includes(w)) return g.id;
  return 'global';
}
function findDegree(clause) {
  for (const { w, g } of DEGREE_WORDS) if (clause.includes(w)) return g.mult;
  return 1.0;
}
// 找出分句中全部属性词（不重叠、同一组只取一次，按出现位置排序）
function findAttrs(clause) {
  const hits = [];
  const used = new Array(clause.length).fill(false);
  const seenGroups = new Set();
  for (const { w, g } of ATTR_WORDS) {
    if (seenGroups.has(g)) continue;
    const i = clause.indexOf(w);
    if (i < 0) continue;
    let overlap = false;
    for (let k = i; k < i + w.length; k++) if (used[k]) { overlap = true; break; }
    if (overlap) continue;
    for (let k = i; k < i + w.length; k++) used[k] = true;
    seenGroups.add(g);
    hits.push({ pos: i, g });
  }
  return hits.sort((a, b) => a.pos - b.pos).map(h => h.g);
}
const ATTR_REGION = { skyBlue: 'sky', hueGreen: 'greenery', skinWhiten: 'portrait', skinSmooth: 'portrait' };

function parseClause(rawClause, result) {
  let clause = rawClause.replace(/＋/g,'+').replace(/[－−]/g,'-');
  if (/不要|别|不想|无需|不用|不太|不需要|不提亮|不虚化/.test(clause)) {
    // 否定句：听懂了但按要求不调整，单独记录供回话（不产生 ops，像素不动）
    const OP_LABEL = { brightness:'调亮度', contrast:'调对比度', saturation:'调饱和度', vibrance:'调自然饱和',
      temperature:'调色温', tint:'调色调', highlights:'调高光', shadows:'调阴影', sharpen:'锐化',
      clarity:'调清晰度', blur:'虚化', soften:'柔焦', dehaze:'去雾', skinWhiten:'美白', skinSmooth:'磨皮',
      skyBlue:'让天空更蓝', hueGreen:'让绿色更绿', denoise:'降噪', grain:'加颗粒', vignette:'加暗角', bw:'转黑白' };
    const DIR_LABEL = { 'brightness:1':'调亮', 'brightness:-1':'变暗', 'saturation:1':'更鲜艳', 'saturation:-1':'降低饱和',
      'temperature:1':'调暖', 'temperature:-1':'调冷', 'contrast:1':'加强对比', 'contrast:-1':'减弱对比' };
    const labels = [...new Set(findAttrs(clause).map(g => DIR_LABEL[g.op + ':' + g.dir] || OP_LABEL[g.op]).filter(Boolean))];
    for (const [name, op] of PARAM_ENTRIES) if (clause.includes(name) && OP_LABEL[op] && !labels.includes(OP_LABEL[op])) labels.push(OP_LABEL[op]);
    result.negated.push(labels.length ? labels.join('、') : rawClause.replace(/^(不要|别|不想|无需|不用|不需要)/, ''));
    return;
  }
  if (/水印|去掉背景|去背景|黑白.*上色/.test(clause) || LEX.unsupported.some(u => clause.includes(u))) {
    result.unsupported.push(rawClause); return;
  }
  if (/百分之|[%％]/.test(clause)) {
    result.unsupported.push(rawClause); return;
  }
  clause = clause.replace(/负(?=[一二两三四五六七八九十百\d])/g, '-');
  for (const n of LEX.nouns) clause = clause.split(n).join('＊');
  // 取消/恢复类
  if (/取消|去掉|恢复|还原|清除/.test(clause)) {
    const attrs = findAttrs(clause);
    if (attrs.some(a=>ATTR_REGION[a.op] || a.op==='blur') || findRegion(clause) !== 'global') { result.unsupported.push(rawClause); return; }
    if (!attrs.length && !/^(恢复|还原|清除|取消)(所有|全部)?(调节|调整|效果|原图)?$/.test(clause)) { result.unknown.push(rawClause); return; }
    if (attrs.length) for (const g of attrs) result.ops.push({ region: findRegion(clause), op: g.op, reset: true });
    else result.ops.push({ region: 'global', op: 'all', reset: true });
    return;
  }
  // 抱怨句式 -> 修复方案（整句优先于属性词扫描）
  for (const { w, g } of COMPLAINT_WORDS) {
    if (clause.includes(w)) {
      for (const o of g.ops) {
        let r = g.region || findRegion(clause);
        if (o.op === 'blur' && r === 'global') r = 'background';
        result.ops.push({ region: r, op: o.op, delta: o.delta });
      }
      return;
    }
  }
  // 风格词 -> 预置配方（可与属性词叠加）
  let styled = false;
  for (const { w, g } of STYLE_WORDS) {
    if (clause.includes(w)) {
      for (const o of g.ops) result.ops.push({ region: g.region || findRegion(clause), op: o.op, delta: o.delta });
      styled = true;
      break;
    }
  }
  const region = findRegion(clause);
  const mult = findDegree(clause);
  let produced = styled;
  // 数字直达：参数名 + (加|减|调到|设为) + 数字；无数字时「高/低」给默认步长
  const numericOps = new Set();
  const names = PARAM_ENTRIES.map(([name]) => name).join('|');
  const verbs = '降低到|提高到|增加到|减少到|增加|提高|降低|减少|调到|设为|设置为|加|减|到';
  const number = '[+-]?(?:\\d+(?:\\.\\d+)?|\\.\\d+|[一二两三四五六七八九十百]+)';
  const direct = new RegExp('(?:(' + verbs + ')\\s*)?(' + names + ')\\s*(' + verbs + ')?\\s*(' + number + ')\\s*(EV)?|再\\s*(' + verbs + ')\\s*(' + number + ')\\s*(EV)?', 'gi');
  const numeric = [];
  let currentParameter;
  for (const match of clause.matchAll(direct)) {
    const [,before,name,after,first,firstUnit,again,later,laterUnit] = match;
    if (name) currentParameter = name;
    const op = LEX.paramNames[currentParameter];
    if (!op) continue;
    const verb = after || before || again || '';
    const raw = first || later, unit = firstUnit || laterUnit;
    const digits = raw.replace(/^[+-]/, '');
    const value = /^\d|\./.test(digits) ? Number(digits) : cnToNum(digits);
    const absolute = /到|设为|设置为/.test(verb);
    const negative = raw.startsWith('-') || (!absolute && /减|降低/.test(verb));
    const delta = negative ? -value : value;
    const min = op === 'sharpen' ? 0 : op === 'exposure' ? -3 : -100;
    const max = op === 'exposure' ? 3 : 100;
    const ev = op === 'exposure';
    if (value == null || !Number.isFinite(value) || unit && !ev || absolute && region !== 'global' ||
        (absolute || ev && unit) && (delta < min || delta > max) || !absolute && !unit && value > 100) {
      result.unsupported.push(rawClause);
      return;
    }
    numeric.push({ region, op, delta, absolute, ...(ev && (absolute || unit) ? { ev: true } : {}) });
    numericOps.add(op);
  }
  result.ops.push(...numeric);
  produced ||= numeric.length > 0;
  for (const [name, op] of PARAM_ENTRIES) {
    if (numericOps.has(op) || !clause.includes(name)) continue;
    const seg = clause.slice(clause.indexOf(name) + name.length);
    if (/高|大|多/.test(seg)) { result.ops.push({ region, op, delta: Math.round(10 * mult) }); produced = true; }
    else if (/低|小|少/.test(seg)) { result.ops.push({ region, op, delta: Math.round(-10 * mult) }); produced = true; }
  }
  // 属性词（已被数字直达接管的操作跳过，避免重复计数）
  for (const g of findAttrs(clause)) {
    if (numericOps.has(g.op)) continue;
    let r = ATTR_REGION[g.op] || region;
    if (g.op === 'blur' && r === 'global') r = 'background';
    let delta = Math.round(g.base * g.dir * mult);
    result.ops.push({ region: r, op: g.op, delta });
    produced = true;
  }
  // 裸颜色词兜底：「天空非常蓝」「草地好绿」这类程度词+颜色
  if ((region === 'sky' || region === 'water') && clause.includes('蓝') && !result.ops.some(o => o.op === 'skyBlue')) {
    result.ops.push({ region, op: 'skyBlue', delta: Math.round(18 * mult) }); produced = true;
  }
  if (region === 'greenery' && clause.includes('绿') && !result.ops.some(o => o.op === 'hueGreen')) {
    result.ops.push({ region, op: 'hueGreen', delta: Math.round(16 * mult) }); produced = true;
  }
  if (!produced) result.unknown.push(rawClause);
}

function parseInstruction(text) {
  const result = { ops: [], unsupported: [], unknown: [], negated: [] };
  const clauses = String(text).split(/[，,、；;。]|还有|并且|然后|而且|但是|但|不过/).map(s => s.trim()).filter(Boolean);
  for (const c of clauses) parseClause(c, result);
  const out = [];
  for (const op of result.ops) {
    const previous = out[out.length - 1];
    if (!op.reset && !op.absolute && previous && !previous.reset && !previous.absolute &&
        previous.op === op.op && previous.region === op.region && previous.ev === op.ev) {
      previous.delta += op.delta;
    } else {
      out.push(op);
    }
  }
  for (const op of out) {
    if (!op.absolute && !op.ev && op.delta != null && op.op !== 'bw')
      op.delta = Math.max(-85, Math.min(85, op.delta));
  }
  result.ops = out;
  return result;
}

const api = { parseInstruction};
g.MTNL = api;
if (typeof module!== 'undefined' && module.exports) module.exports = api;
})(globalThis);
