# 喵图 MeowTu · 构建进度

> 纯 Java（JDK 17）图像编辑工具，零第三方依赖；网页端用 CheerpJ 运行同一个 JAR。
> 仓库：https://github.com/vagureconnor/MeowTu

## 阶段状态（全部完成 ✅，更新于 2026-11-18）

1. ✅ **CheerpJ 试跑件**：`web/index.html`（正式页）与 `web/spike.html` 用官方加载器
   `https://cjrtnc.leaningtech.com/5.0/loader.js` + `cheerpjInit({version:17})` + `cheerpjRunJar("/app/meowtu.jar")`；
   `web/hello.jar` 为最小 Swing 验证程序，xvfb 下启动并显示窗口验证通过（日志 SPIKE_WINDOW_SHOWN）。
   ⏳ 浏览器实测（CheerpJ 在真实浏览器加载 JAR、文件打开/保存）待主代理验。
2. ✅ **工程骨架**：`src/` 五包结构、`build.sh` 一键构建（javac -encoding UTF-8 + 打 JAR，Main-Class: meowtu.Main，自动同步 web/meowtu.jar）、`README.md`、`.gitignore`。
3. ✅ **flatui 美化库**（`meowtu.flatui`，12 个类）：深色主题 #2B2B2B 系 + 强调蓝 #4A9EFF；圆角按钮、细滑杆（蓝填充轨道+白圆钮）、细滚动条、标签页（选中蓝下划线）、菜单栏（自写 UI 替换 Metal 浅色渐变）、下拉框、复选框、输入框、工具栏、分隔线、矢量图标（FlatIcons 程序化绘制）、SliderRow 等复合控件。
4. ✅ **主程序与核心编辑**：PhotoCraft 式布局（顶栏 LOGO/打开/保存/导出/示例图/撤销/重做/对比模式；左窄工具栏；中央画布棋盘格透明底+缩放适配/滚轮缩放；右侧七标签页；底部状态栏）。LUT 参数引擎 13 项（曝光/亮度/对比度/色温/色调/饱和度/自然饱和度/高光/阴影/白色/黑色/清晰度/锐化），拖动降采样实时预览、松手全图应用；撤销/重做快照栈上限 20；打开/保存 PNG/JPG/BMP/GIF/TIFF + 手写 PPM/PGM 编解码；导出缩放+JPEG 质量选项。
5. ✅ **几何/滤镜/曲线/直方图/文字/对比**：旋转 90°/任意角度、翻转、裁剪（自由+1:1/4:3/3:2/16:9）、四角透视矫正、桶形/枕形畸变、波浪、旋涡；18 个滤镜（复古/老照片/黑白/褪色/日系/青橙/油画 Kuwahara/素描/彩铅/浮雕/马赛克/水彩/梦幻柔光/光晕/X光/红外/热力/夜视）各带强度滑杆；曲线编辑器（RGB 合成+单通道、样条插值、拖点/双击加点/右键删点/5 预设）；直方图（RGB+明度、均值/中位数/标准差）；文字多对象（系统字体/字号/颜色/粗斜体/描边/画布拖动/栅格化导出）；前后对比三模式（左右分屏/滑块擦除/长按看原图）。
6. ✅ **GrabCut 抠图**（`meowtu.grabcut`，663 行）：按 OpenCV 原结构翻译——GMM 5 分量、gamma=50、lambda=9×gamma、图割最大流（Dinic 等价实现）、矩形框选+前景/背景画笔修补、迭代 3 次；大图降采样算蒙版；引导滤波细化 alpha + 羽化；导出透明 PNG 或换背景色。
7. ✅ **收尾自检**：见下方测试证据。

## 测试证据

- 全量编译 `-Xlint:all`：**0 警告**；总代码 **5345 行**（src+test）。
- headless 冒烟测试 `test/SmokeTest.java`：**29 项断言全 PASS**（恒等/曝光/色温 LUT、恒等曲线、18 滤镜逐个、旋转/翻转/裁剪/畸变/波浪、PNG/JPG/BMP/GIF/TIFF/PPM/PGM 往返、直方图统计、GrabCut 小图抠图）。
- GrabCut 子模块自测：96×96 合成图前景/背景像素全对（74ms）；480×480 三次迭代 720ms。
- UI 截图验收（Xvfb + Robot 截屏）：深色主题、菜单栏、工具栏、滑杆行、标签页均按设计渲染；示例图加载、状态栏正常。验收中修掉 4 个真 bug：①Swing 委托类缺 createUI 工厂导致主题整体失效；②Metal 菜单栏自带浅色渐变（已自写 FlatMenuBarUI）；③长提示行撑宽滚动面板致滑杆行错位（已拆短行+视口宽度跟踪面板 TrackPanel）；④曲线样条端点处理使恒等曲线改像素（已用反射端点修正）。

## 推送记录

- 2026-11-18 首次推送：commit `b5b7583078bcdabb255a998a03f138e1c4f5a5ed`（45 个文本文件），读回验证一致。
- 2026-11-18 最终推送：全部源码（含 flatui 修复、TrackPanel、FlatMenuBarUI、SmokeTest、本文件），提交号见仓库 main 最新记录。

## 遗留问题

- ✅ **二进制文件已补齐**（2026-11-18 17:31，主代理）：经 Git Data API（凭据走保险库替身注入，全程无审批卡）一次提交 `4b06169544f3` 推入 meowtu.jar、web/meowtu.jar、web/hello.jar、assets 两张 LOGO 与 web LOGO，blob SHA 与本地逐个核对一致、已读回验证。
- ⏳ **浏览器实测待主代理**：CheerpJ 在真实浏览器打开 `web/index.html`/`web/spike.html` 是否顺利加载 JAR、文件打开/保存对话框是否可用（沙盒无头验证 ≠ 浏览器结论）。
- 已知取舍：JAR 内含 1.46MB 的 LOGO 资源（运行时顶栏/关于页显示用）；抠图大图蒙版上限边长 720；CheerpJ 若整包加载 JAR 失败，备选把 JAR 放 R2 并用 Pages Function 支持 Range 转发。

## 浏览器实测（2026-11-18 晚，主代理，真实浏览器）

- 测试站：GitHub Pages（gh-pages 分支）https://vagureconnor.github.io/MeowTu/
- 踩到两个真坑并已修复：①CheerpJ 的 /app 是网站根目录，子路径部署须带子目录名（测试页已处理；正式站 Cloudflare 在根目录，无此问题）；②必须调用 cheerpjCreateDisplay 创建显示区，否则 JAR 能启动但窗口不渲染——web/index.html 与 spike.html 已补上并推送（main 提交 1b06d4e）。
- 试跑件实测通过：Swing 窗口出现（标题「喵图 MeowTu · CheerpJ 试跑」），点按钮后标签变为「按钮可点，Swing 运行正常 ✔」。
- 正式版实测通过：主窗口完整渲染（菜单/工具栏/左侧栏/画布/右侧调节面板 13 个滑杆/状态栏）；点「示例图」画布出图（960×640）；点「复古」滤镜画面立即变色且稳定。无报错弹窗。
- 打开/保存走 CheerpJ 虚拟文件系统（页面已有提示），未做真人文件选择器全流程实测。
- 剩：Cloudflare Pages 正式部署（meowtu.pages.dev）需 Chong 在 Cloudflare 控制台把 GitHub 仓库接上（或给 API 令牌），Meow 无 Cloudflare 账号权限。

## 上线与收尾（2026-11-18 18:16–18:33）

- Chong 指出顶栏 LOGO 纵向拉伸：原图 1195×969 被强行缩成 30×30。已改 MainFrame 按原图比例缩放（高 30、宽等比），网页页眉图同步改等比；重打 JAR（1602458 字节），冒烟 29 项仍全过，Xvfb 截图与线上像素实测均确认宽>高（页眉 39×32、应用内约 33×29）。
- Chong 要求网页版极简：index.html 只留 LOGO，删标题/副标题/提示行，线上已核实。
- Cloudflare：Chong 将账户级 API 令牌存入保险库（custom.cloudflare，账号级 verify=active）。Meow 以 wrangler（替身令牌经出口换真值）建项目 meowtu 并部署两次，生产地址 https://meowtu.pages.dev ，真实浏览器实测主应用完整打开。
- GitHub main 至 676d885（极简页），gh-pages 测试站同步。
- 2026-11-18 19:00 轮（瘦身+布局+Safari+合并）：JAR 内嵌 LOGO 换 256px 小图，JAR 1.6MB→212KB；网页删整个页眉横栏，应用全屏，LOGO 只在应用顶栏内 + favicon；favicon 改方形留白版（防 Safari 标签页拉伸）；站点加 COOP/COEP 跨源隔离头（web/_headers），CheerpJ 走快速通道，Chrome 冷启动 ~60s→~30s；页面加 cj3.wasm 与 JAR 的 preload 预加载；曲线、直方图两个标签页取消，以分区形式并入「调节」页同一滚动列（AdjustPanel.addSection），右侧剩 5 个标签：调节/滤镜/几何/文字/抠图，本地截图核验合并渲染正常。main 提交至 90f338b，Cloudflare 部署 088218ab。
- 2026-11-18 19:19 更正轮：19:01 汇报的「顶栏已去掉」是错的——去掉的只是网页页眉，软件内 buildTopBar 顶栏仍在已部署的 JAR 里（解压查 class 确认）。已真删：buildTopBar/topBtn/sep 全部删除，LOGO 移到左栏顶部（按比例缩到宽 44），打开/保存/导出/示例图/撤销/重做/对比/适配竖排进左栏，对比下拉框改循环按钮；顺手修了合并后错位的 TAB 常量（点裁剪会跳错页的 bug）；favicon 改名 meowtu-logo-v2.png 防 Safari 缓存旧图；线上响应头已实测 COOP/COEP 齐全。main 提交 4e871de，待线上复测后报数。
- 2026-11-18 19:40 线上复测（无顶栏版）：三项全过——应用内无横向顶栏、LOGO 在左栏顶部、左栏「示例图」出图正常。另发现加载不稳定：首个标签页在 "Graphics system is initializing" 卡了约 16 分钟（含一次重载），换新标签页后 2 分钟内加载成功；与 19:01 那次卡 10 分钟同类现象，原因未定（对照站无 COOP/COEP 也能 30 秒开，头不是必需项）。已如实告知 Chong：卡住别干等，关标签重开。
- 2026-11-18 22:35–23:37 卡死根因轮：本地 Puppeteer 冷加载 rig 复现并抓到控制台实错——"Network error for /meowtu.jar: HTTP server does not support the 'Range' header. CheerpJ cannot run."。curl 对照实测：Cloudflare Pages 对 meowtu.jar 的 Range 请求 5/5 返回 200 全量、无 Content-Range；GitHub Pages 返回标准 206——这就是测试站稳、正式站时好时坏的原因（赶上边缘缓存状态好时偶能开）。修复：runJar 改走 /app/dl/meowtu.jar，同域加 web/_worker.js（Pages 高级模式；注：functions/ 目录部署被 wrangler 静默忽略，实测 "No Functions"，故改 _worker.js）只接管该路径、自己实现 206 分段，curl 实测 Content-Range 正确、206 到位。另按 CheerpJ 官方指南生成 preloadResources（cjGetRuntimeResources 抓取，25 组资源含两个 NotoSansCJK 字体包）写入 web/preload-resources.js 并接入 cheerpjInit；撤掉原 JAR 的 link preload（会全量拉取且被浏览器警告未使用）。修复后限速 VM 冷加载 4 连成（截图 rig 两轮 + 抓清单一轮 + 预加载验证一轮），控制台 0 报错，示例图点击出图正常；本 VM 慢在 CPU（WASM 编译+软件渲染），预加载的网络收益在此环境测不出量级，真实浏览器以 Chong 体感为准。Safari 本体仍待 Chong 自测。
- 2026-11-19 00:22–02:12 双方案轮（Chong 要求：再提速、全浏览器可开、减压、懒加载界面优先、手机适配；服务器版部署 meowtu.duckdns.org，明早交付两网址）：
  - **新外壳**（web/index.template.html 生成 Pages/服务器两变体）：纯 HTML 骨架秒出（界面框架+大 LOGO+真实下载进度条，进度由 preloadProgress 驱动），Java 就绪后像素探测自动淡出切换（探测阈值实测修正：标题栏蓝+颜色数≥12）；cheerpjInit 改 status:'none'，触屏自动 disableScaling；加载失败显示原因+重试按钮，根除无声卡死；手机 ≤760px 隐藏右栏+竖屏横屏提示。Pages 版已部署：限速 VM 冷加载实测——Chrome 骨架 4s、应用 188s 出窗、0 报错；**WebKit 引擎（Playwright，Safari 同引擎）246s 出窗、0 报错、截图完整**——撤 COOP/COEP 后图形阶段不再卡死（iOS 真机仍待 Chong 终验）。
  - **运行时自托管之谜解开**：浏览器实抓 URL 证明真实路径是 /5.0/{17,fc,etc}/...（VFS 的 /lt 前缀不进 URL，旧镜像清单全错）；该 CDN 对不存在路径回 204 而非 404，CheerpJ 以 204 为「无此文件」语义、404 则硬失败；目录探测：/fc/ttf/ 回 231 空体、/17/lib/fonts 回 204。镜像按正确清单下齐 31 文件共 105,547,324 字节，大文件与官方 Content-Range 总长逐个核对一致。
  - **服务器版已部署并端到端验证**：文件在 C:\MeowTuWeb（index 服务器变体+JAR+preload+LOGO），运行时镜像在 C:\MeowTuWeb\cj\5.0（分片 SCP 上传，整包 SHA256 与本地一致后解压）；Caddy 新增 meowtu.duckdns.org 站点块（不动 CCstation，reload 后现网复测 200），块内复刻 CDN 语义：目录探测回 231/204、/cj/* 缺失文件 try_files =204、/cj/* 一年 immutable 缓存、JAR max-age=600。验证法：SSH 隧道+host-resolver 直连服务器、拦截全部 cjrtnc 请求——**应用 76s 出窗（同 VM 比 CDN 版 188s 快一倍多）、297 个请求全走服务器、CDN 尝试 0 次、控制台 0 报错、截图与正版一致**。首测曾因目录探测 404 致 fontconfig 初始化失败，已由上述 Caddy 语义复刻修复并复测通过。
  - **唯一未决：域名指错**。meowtu.duckdns.org 公网解析为 167.253.96.196（疑 Chong 开域名时 DuckDNS 自动填了当时出口 IP），应为服务器 39.105.35.121（ccstation 同法正常）。服务器无 DuckDNS 更新器，此记录只能 Chong 在 DuckDNS 面板改；改后 Caddy 会自动重试签发 Let's Encrypt 证书（后台重试中），站点随即对外可用，无需其他操作。已写入晨报。
  - GitHub main 至 e78a4182（新外壳模板、两变体、_headers、preload-resources.js）。
- 2026-11-19 第三轮（手机适配本体，已部署）：模板 <head> 内联脚本——粗指针且 screen.width<=1024 时把 viewport 改为 width=1320 等比缩放（scale≈0.295），三栏（左栏+画布+右面板）全入 390px 屏、桌面端不变。**关键真 bug**：原为触屏开的 disableScaling:true 在 DPR>1 设备上把 CheerpJ 指针坐标按 DPR 倍错位（实测点按落到 1/3 处），已改 false 并在模板注明。验证：Chromium 手机仿真（布局✓、点示例图✓、滑杆拖动在拖动中强制出帧时✓ 曝光→2.4/亮度→79；无头测试台帧饥饿时拖动事件偶被吞，属测试台伪影）；WebKit（Safari 同引擎）真触摸点按示例图✓出图；服务器版经 SSH 隧道实测 85–95s 出窗、phonefit 生效、点按出图、0 报错。Pages 线上 HTML 经 curl 核对为新版（本 VM 的 Chrome 与出口代理隧道不通，未能在线上 Pages 做交互复测，字节与本地已验版一致）。GitHub main 至 a37a70aa；Pages 已部署（e9527eac）；服务器 C:\MeowTuWeb\index.html 已换（SHA256 与本地一致）。iOS 真机为最终裁判。

## 第四轮（2026-11-19 上午）：真竖屏布局 + 运行环境瘦身
- Chong 否决整体缩放，要求真竖屏：左栏→顶部、右面板→底部；并要求删表情字体与日韩字形、只留中文。
- Java（MainFrame）：按屏幕尺寸判竖屏（宽≤760 或宽<高），竖屏时 setSize=屏幕尺寸、最小 300×420；工具栏改顶部两行 GridLayout（14 个按钮全可见，不用横滑）、标签页移到底部限高 288、状态栏在底部容器最下方；窗口 resize 跨阈值自动切换布局；桌面 1320×840 不变。外壳：手机分支不再改 viewport 缩放，只加 phonemax 类关横屏提示。
- 字体瘦身（仅服务器版自托管镜像）：删 NotoColorEmoji.ttf（10.7MB）；两套 NotoSansCJK.ttc 用 fonttools 子集化——只留 SC 字面，字符集=拉丁+拼音+标点符号+CJK 扩展A/统一/兼容汉字+全角（去假名/谚文/半角假名），保留 29,010 字（陈翀喵图龘均验在），每套 19.5/20MB→6.73MB；preload 相应删表情条目、两套字体改整文件分块预载。运行环境 105.5MB→68.7MB。原字体备份在 mirror-orig-ttf/。
- 本地验收（390×844 真实尺寸，DSF3）：24s 出窗；顶栏两行全按钮、画布、底部面板成型；点示例图准；亮度拖动跟随至 47、松手「调节已应用」且画面亮度实测 201.7→235.7（归零是本软件松手即应用的设计，与桌面一致）；中文字体清晰无豆腐；桌面 1400×900 回归无变化；冒烟 29 项全过。
- 部署：GitHub main 至 bf2b7c4c（MainFrame.java、模板、两变体、preload、meowtu.jar 213,858B）；Pages 部署 72050419（curl 验：新 index/preload 在线、/dl/meowtu.jar Range 回 206 且字节与本地一致）；服务器 C:\MeowTuWeb 全量换新（index/jar/preload/两套子集字体 SHA256 全对、服务器表情字体已删）；隧道实测服务器版竖屏 100s 出窗（首启含字体缓存重扫）、点示例图出图、0 报错。iOS 真机待 Chong 复验。

## 第五轮（2026-11-23）：网站改网页原生版，CheerpJ 退居 /java
- Chong 截图否决 CheerpJ 体验（窗口不全屏、图标错位、JFileChooser 打不开本地文件），要求网页原生工具体验；11-18「不 JS 重写」边界就此被他的新指令取代，Java 本体边界不变。
- 新建 webapp/（纯原生 JS 零依赖）：engine.js（调节13项/曲线 Catmull-Rom/直方图/几何/文字/撤销12步/全分辨率导出，算法照 Java core 移植，曝光范围对齐 Java 的 ±3 EV）、filters.js（18 滤镜逐行移植，与真 Java 编译版同图对拍**逐字节全一致**）、grabcut.js（GMM+Dinic+引导滤波移植，降采样≤480、无画笔硬约束，Node 自测全 PASS）、app.js+index.html+style.css（全屏布局、内联 SVG 图标、打开三通道=选文件/拖拽/粘贴、导出下载、桌面右面板+手机底部面板；透视按钮暂为占位提示）。
- 真浏览器验收（本地同文件，Puppeteer）：桌面打开真 JPG→UI 显 800×600；亮度滑杆鼠标真拖 96→132；复古滤镜生效；导出下载得真 PNG 281,326B（魔数 89504e47）；手机 390×844 布局成型、示例图 960×640；全程 0 报错。修了手机顶栏 LOGO 被按钮遮住的问题（窄屏隐藏品牌区、按钮行可横滑）。
- 部署：Pages 部署 77b586bc（新首页与 js/css/logo 全 200，/java 经 308 到 /java 200 含 cheerpjRunJar）；服务器 C:\MeowTuWeb 换新首页+js/+assets/（SHA256 与本地全对，旧首页存为 java.html；服务器本地 curl 首页 200 且含 js/engine.js、java.html 200）；GitHub main 至 463ea09（15 文件 blob SHA 全核对）。注：本 VM 到服务器的 SSH 隧道转发本次取不到响应（服务器只听 443、无 18443），服务器侧改以本地 curl+哈希双证，未做隧道内浏览器实测；iPhone/iPad 真机待 Chong 复验。
- 复查轮（2026-11-23 午后，Chong 要求再查文件打开与全部功能）：真浏览器 21 项逐项实测（rig52–56）。首轮 18/21，查出 2 个真 bug 并已修复：① 曲线无效——app 把 256 长 LUT 数组传给只收控制点的 engine.setCurves，已改传控制点（引擎 Catmull-Rom 生成 LUT）；② 重做失效——afterOp 的无参 refresh() 把重做按钮误置禁用，已改沿用最近引擎状态（lastState），顺带 call() 透传引擎 false 返回。另 1 项（抠图）首轮 FAIL 系测试读数过早，耐心轮询后应用内透明与导出 PNG 均验通（角 alpha=0、太阳 255）。曲线真鼠标拖动（元素滚入视口后）复测 PASS。修复版 app.js 已三处同步：Pages 部署 10244fed（线上 js/app.js SHA256 与本地一致 bfcee9e8…）、服务器 SHA256 同值、GitHub main 至 a5373e1。

## 四路并行复查轮（2026-11-23 12:50，Chong 要求「再多派几个人同时查，别漏了」）
四路子智能体并行（rigA 细节/rigB 边界/rigC WebKit/rigD 手机触摸），本地同文件实测：
- A 交互细节 8 项：曲线四通道、文字字号/颜色/粗体/多条/删除、垂直翻转、关比例改尺寸、滤镜叠加、三步撤销链、滑杆提交行为全过；曲线双击删点逻辑对但真鼠标双击在无头台没触发 → 已加兜底：选中点后 Delete/Backspace 删点（rig57 复测 PASS），提示文案同步更新。
- B 边界 7 项全过：无图乱点 0 报错、非图片拒绝、6000×4000 大图打开 1.2s+全尺寸导出、选框取消、输入框快捷键不误触、连点 5 滤镜稳定、坏图不崩。瑕疵：坏图提示曾显示「[object Event]」→ 已修为「图片已损坏或格式不支持」（rig57 复测 PASS）。
- C WebKit 9 项全过：加载/示例/打开/滑杆/黑白滤镜/抠图小图/PNG 导出真落盘/iPad 横屏 1180×820 铺满。瑕疵：格式下拉框 WebKit 下白底看不见字 → :root 加 color-scheme:dark 已修。
- D 手机触摸 8 项全过（真触摸事件）：打开/五标签/触摸拖滑杆/滤镜/触摸裁剪/导出 JPEG 落盘/顶栏横滑点保存/旋转。裁剪 400×301 对 400×300 的 1px 取整差，判为坐标映射取整、非故障，未改。
- 另一显示修正：调节滑杆提交后曾停留在拖动值（引擎内部已归零）→ 改为提交后滑杆同步归零，与 Java 版松手归零一致（rig57 复测：归零+效果保留+撤销还原全 PASS）。
- 三处同步：Pages 部署 33638a48；服务器 C:\MeowTuWeb 四文件 SHA256 与本地全对；GitHub main 至 658c56d（8 blob 全 OK）。

## 2026-11-27 「反人类设计」核查修复轮（Chong 派单：松手归零类问题普遍存在，须仔细核查修复）
审计出并修复（仅网页版 webapp/，Java 版未动）：
- 滑杆模型重做：松手不再烘焙+归零，数值常驻=当前效果，随时可拖回微调；松手/曲线拖完记一个「调节检查点」，Ctrl+Z 可逐步退回调节（重置全部也可撤销）。撤销/重做改为恢复完整状态（底图+全部参数+曲线+文字），不再只恢复像素。
- 曲线不再被滑杆提交连带烘焙（此前界面点还在、引擎已清零，再动会二次叠加）。
- 抠图改为全分辨率输入+结果作为一步可撤销操作（此前走降采样预览且清掉全部历史，大图抠完尺寸缩水）。
- 坐标系大 bug：裁剪/文字/抠图选框此前用预览坐标（≤1100）直接作用于全分辨率原图，超过 1100px 的图全部错位；现统一原图坐标（2000×1500 图裁剪后用 PIL 抽样验证红方块位置精确命中）。
- 对比原图快照不再被每次操作刷新覆盖（此前「看原图」看的是上一步结果）。
- 打开新图/示例图会先弹确认（改过没导出时），关页有未导出修改也提醒；导出加忙碌态。
- 透视矫正从占位按钮改为真实现（拖四角+单应变换+凸性校验）；选框显示原图尺寸；Esc 退出选框模式；改尺寸加护栏（单边≤12000、总像素≤1亿）；清晰度滑杆范围与引擎对齐为 -100..100；曲线编辑器画线改用与引擎同款 Catmull-Rom（此前画的线不是实际的线）。
验证（全部本地无头实测，非真机）：rig58 新行为 25/25、rig52 基础全功能 21/21、rig54 4/4、rig56 全过、rigB 边界 7/7、rigC WebKit 9/9；rigD 手机仅裁剪 400×301 的 1px 取整差（与上轮相同，非回归）。回归中出现的 FAIL 已逐项查明均为测试侧问题（/tmp 素材被清、测试未处理新增的丢图确认框、曲线画布未滚动入视口、纯色小图 GrabCut 无前景可分），应用侧无一真回归。
三处同步：Pages 部署 d1441a96（线上 4 文件哈希与本地全对）；服务器 C:\MeowTuWeb 四文件 SHA256 双向核对一致（服务器外网 HTTP 回读因本机出口超时未做，以 SSH 哈希为准）；GitHub main 至 40700fb（blob 全 OK）。
待 Chong 定：Java 桌面版滑杆是否同步改成「数值常驻+检查点撤销」模型（现仍为松手烘焙归零）。

## 2026-11-27 续：Java 桌面版同步 + 网页版手机手感适配（Chong 17:37 派单）
- Java 桌面版已同步新滑杆模型：新增 Editor 引擎类（与网页版 engine.js 同构：完整状态快照/检查点/bakeCurrent），MainFrame/AdjustPanel/CurvesPanel/GeometryPanel/CutoutPanel/CanvasPanel 相应改造；顺带修了大图预览期选框坐标换算。冒烟 42 项全 PASS（原 29+新 13，含数值常驻、检查点撤销恢复参数/曲线/文字）；新 JAR 217,661 字节。两处与网页版的有意差异：历史上限 20 步（网页 12）、曲线重置为四通道全重置（网页为当前通道）。UI 手感待 Chong 在电脑上打开 JAR 亲验。
- 网页版手机手感适配（只改 style.css+app.js）：滑杆 touch-action:pan-y 防面板抢手势、曲线补 pointercancel；粗指针下按钮/标签/选框按钮 ≥44px、滑杆行 40px、拇指 28px；透视手柄触摸命中半径 32px（鼠标 20）、曲线抓点按显示像素触摸 34px（此前折合仅约 13.6px）；安全区改为高度 calc 含 env(safe-area-inset)；面板 overscroll-behavior 防穿透。新增 rigE-touch 7/7、rigD 8/9（1px 旧伪影）、rig52 21/21。
- 上线：Pages 部署 61d2d886（style.css/app.js/新 JAR 线上哈希全对，/dl/meowtu.jar 已是新版）；服务器 C:\MeowTuWeb 的 style.css、js\app.js、meowtu.jar（java.html 的 CheerpJ 直接加载它，服务器「Java 原版」也已是新模型）哈希全对；GitHub main 至 2f180b3（网页 4284847 + Java 源码/JAR 2f180b3，blob 全 OK）。

## 2026-12-15 Studio 优化版合并（Chong 转交另一 AI 的优化，经评估后合并）
- 合并范围：Java 源码改动 14 文件 + 新增 StudioHome（启动页/示例「暮色湖畔」黑金调色）+ CompareShow（F8 原图对比播放/保存对比图）+ test/PreviewTest、PreviewBench + Start-MeowTu.cmd + README「桌面优化版」段；全部 CRLF 转 LF。webapp/ 与 web/ 网页版未动（web/meowtu.jar 随构建同步）。
- 验证：JDK 17 编译通过（2 个存量 cast 警告）；smoke 105 项全 PASS；PreviewTest PASS；meowtu.jar 重打 385,390 字节。
- 界面手感未验：启动页、F8 对比、黑金示例的实际观感与操作待 Chong 在电脑上打开 JAR 亲验。

## 桌面端审计大修（2026-12-15 晚）

- 示例图换真实摄影「山湖日落」（摄影 Johannes Plenio，来源 Pexels）：原图 5632×4096 缩到 1920×1396 内嵌 `src/meowtu/SamplePhoto.java`（Base64，单 JAR 离线可用，不外链）；预设改青橙 100，实测平均像素差 11.6（黑金 21.7 但画面发灰，青橙更醒目好看，已目检渲染图）。
- F8 对比：改用最长边 2400 的合成图（不再是 1100 预览图）；未编辑先提示确认；裁剪改尺寸后两图等比适配对比并注明尺寸，不再永久失效；画布三对比模式同口径。无图按 F8 只提示，不自动开示例。
- 补齐无 UI 功能：「绘画」页（画笔/橡皮/形状/矩形选区填充擦除复制/自由变换数值+拖动/蒙版添加反相启停删除+蒙版笔/换背景入口）、图层可见开关、9 种图层样式对话框（数据驱动、实时预览、取消还原）、抠图换背景（纯色/渐变/虚化/自选图，应用连背景落活动层）。新建空层自动切画笔。
- 引擎修复：调整层滤镜/混合/蒙版/样式全生效；参数滤镜强度滑杆真混合、中文参数名、对话框回填、当前滤镜明示；智能优化改底图算目标值设定（不再叠加冲上限振荡）；工程/配方保留 filterStrength、坏配方不污染历史；畸变负值有界（-100 透明 19.7%，原 40-55%）；几何带文字、180°不多 1px、透视不少 1px；文字多行/bounds/历史；NL 绝对值不钳 60、曝光 EV 单位、负号、执行按当前句子、unsupported 不报已执行；dissolve 真抖动；GIF 保透明、jpeg/tif 扩展名归一、webp 明确不支持；GrabCut 均匀色兜底框内前景；历史有操作名；合并隐藏层保留像素；LUT DOMAIN/INPUT_RANGE 生效；surfaceBlur 半径100 / motionBlur 距离2000 在 960×720 约 154/123ms。
- 测试：新增 `test/PixelTest.java` 73 项像素/数值断言全过；原 SmokeTest 105 项、PreviewTest 全过；离屏渲染目检启动页/绘画页/图层页/对比窗。
- 未推仓库（等统一推送）；未动 webapp/ web/ build.sh。注意：示例图已内嵌源码，现有 build.sh 无需改动即可打进 JAR。

## 2026-12-16 智能优化因图而异（Chong 指出变化量每次一样）
- 根因：旧算法阈值台阶+硬封顶，多图顶到同一数值；饱和靠跨度猜、偏色用全图均值；两端公式还不一致。
- 新算法两端同公式：量均值/中位亮度、p5-p95跨度、暗亮溢出、实测饱和度、加权判偏色（低饱和权重高、天空蓝草地绿降权），算与目标差，连续函数+tanh软封顶，差大调多、达标近0；新增色调/自然饱和/白黑场/清晰度参与。Java目标值语义连点不叠加，网页按当前图算增量自收敛。
- 实测 test/SmartOptimizeTest 八状态（正常/暗/更暗/过亮/偏黄/偏蓝/灰雾/过艳）方向全对、数值各异、渲染亮度接近目标；Smoke105/Pixel73/Preview全过。部署 3310a6c4，commit 5e1148d。

## 2026-12-18 Review100 包合并（Chong 交来）
- 包基于 4f58b79（蓝版纸面风），网页版逐项处理 100 项（智能输入否定/数值、调整层蒙版合成、工程校验、Worker 抠图/序列化、历史内存预算、移动端入口恢复、无障碍等），新增 cut-worker/project-worker 与 test/web-review.js、run_web.py。
- Java：CompareShow 速度切换与居中、Editor 合成少复制、MainFrame/StudioHome 双示例（橘猫青橙/暮色湖畔黑金）。
- 合并保留现行 PROGRESS 智能优化记录；web/ 补回 java.html 等缺失文件。

## 2026-12-18 200项更新包合并（Chong 交来 MeowTu-200-Update.zip）
- 包基于 9125ee6（蓝版纸面风+手机顶栏更多+否定句回话），未回退现行改动；200项中已实现71、专项通过47、部分处理16、待处理65（见 200项实施记录.md）。
- 合并：网页新增 presets/workspace/archive 与 presets.css，app/engine/brush/nl/nledit 更新；Java Cutout/Editor/Geometry/MainFrame/ProjectIO/Formats/Geometry/PpmCodec 更新；新增三套网页断言与审查文档。
- 验证：Java 编译、Smoke105/Pixel73/Preview/SmartOptimize 全过；网页 web-review 93、web-checklist 47、presets-review 18 三尺寸全过，零页面报错；桌面/手机截图确认蓝版纸面风与手机「更多」入口。

## 2026-12-22 Workspace-Fixes 补丁包合并（Chong 交来 MeowTu-Workspace-Fixes.zip）
- 包基于 200 项版（38b7a25）、不含 12-19 手机四修复（c558c72）；合并时补回：手机隐藏快捷键按钮、9 标签首屏均分、自动保存恢复点默认开；包内 presets 重加的重复 ZIP 按钮已去掉（只留打包下载 ZIP 一个）。Java 源码与现行版一致，未动。
- 改动（网页）：工作区重组——选区页并入「图层与蒙版」（局部蒙版折叠区+局部调整滑杆+createLocalMask）、智能页改名「一句话修图」前移、删工具栏 toolrail 与原尺寸校样 proof（重复入口）；裁剪默认全图框+比例选择+拖角/拖框移动；文字样式（简洁/描边/投影/带底色）+字体+斜体，样式随工程保存；智能优化只执行一次（autoOptimized 标记随工程/撤销）；抠图后换背景衔接、虚化背景 cover 填充；replaceActiveCanvas 可烘焙蒙版。
- 验证：网页 web-review 101、web-checklist 47、presets-review 18 三尺寸（1300×900/390×844/720×420）全过零报错；手机 390 宽 9 标签首屏全露（右缘 388）、快捷键按钮隐藏、ZIP 按钮仅一个；Java 编译+Smoke105/Pixel/Preview/SmartOptimize 全过，JAR 671,418 字节（与现行版同大小）。

## 2026-12-22 示例图更换（Chong 提供橘猫方图）
- 示例图换为 Chong 上传的橘猫方图 1206×1206（244,197 字节）：网页 webapp/assets/sample-cat.jpg 与 web 镜像、Java SamplePhoto.java Base64 内嵌同步同一张，署名「Chong 提供」。

## 2026-12-22 Complete_1 完整版替换（Chong 交来 MeowTu-Complete_1.zip）
- 包基于 Workspace-Fixes 前后状态、未含示例图更换与 12-19 手机四修复中的三项；合并时补回：示例图保持 Chong 橘猫方图（网页/Java/署名）、自动保存恢复点默认开、手机隐藏快捷键按钮、8 标签首屏均分。PROGRESS 保留现行版追加本记录（包内版缺 200 项后记录）。
- 改动（网页）：新增蒙版编辑器（mask-editor/mask-shapes：画笔/线性/径向渐变/颜色范围/亮度范围/矩形/椭圆/套索、添加/减去/相交、羽化、颜色填充、工程往返）；「图层与蒙版」改「蒙版」页、图层管理折叠；一句话修图并入调节页（智能优化下方）+ 内置效果预设（nl-presets，光线/色彩/风格）；智能优化整图一次；删自定义配方收藏/批量 ZIP 入口（只留内置效果）；新增《蒙版演示与操作.md》。Java 源码除示例图外与现行一致。
- 验证：Java 编译+Smoke105/Pixel73/Preview/SmartOptimize 全过（PixelTest 示例图断言改 1206×1206），JAR 709,667 字节；网页 web-review 105、web-checklist 47、presets-review 16 三尺寸全过零报错；桌面/手机 390 效果实测示例图、蒙版工具、一句话预设正常，手机 8 标签首屏全露（右缘 388）、快捷键隐藏。

## 2026-12-22 夜大修（Chong 指出滤镜局部/自定义/健壮性）
- 全局作用域路由：活动层带蒙版（局部蒙版/图层蒙版）时，全局调节/曲线/滤镜/高级调整/LUT/重置改写栈顶「全图调整」层，不再只在蒙版区域生效；蒙版面板局部滑杆走 {local:true} 仍只影响蒙版内；全局 getter/状态只读全图层。createLocalMask 补 scope='local'。
- 删除自定义保存类：曲线收藏、滤镜收藏、最近使用、LUT 收藏、笔尖预设、文字样式模板、本图调色快照、本图选区记录、复制/粘贴调节、修图配方 API（网页无入口死代码）；旧 localStorage meowtu-presets-v1 清除。内置保留：滤镜搜索/分类、LUT 强度快捷键、打印尺寸预览、内置效果、内置 LUT/滤镜、曲线编辑本身。
- 形状健壮性：松手坐标参与提交、双指 pinch 清除形状拖动、变换/裁剪退出按当前标签恢复模式、细长形状可画、画布外/隐藏层/0 不透明度预检提示、stampCanvas 统计真实变化像素（选区外诚实报错不假成功、不入撤销栈）、画到蒙版时明说、roundRect 降级。
- 蒙版移动/缩放：蒙版页新增「移动/缩放蒙版」拖框/拖角边 + X/Y/宽/高数值应用（栅格整体变换，一步撤销；局部蒙版填黑、图层蒙版填四角平均）。
- 验证：效果实测蒙版后黑白滤镜左右饱和度均归零、全局滑杆影响蒙版外、形状快拖落笔/选区外诚实失败、蒙版拖移与数值缩放；断言 web-review 106、web-checklist 47、presets-review 26 三尺寸全过零报错。

## 2026-12-23 1222 新版包合并（Chong 交来 -MeowTu-1222.zip）
- 包基于 82ff3c1 夜大修版：示例图橘猫、手机修复、滤镜全局、删自定义、蒙版移动均在，无回退补回。Java 源码与 JAR 与现行一致。
- 改动（网页）：蒙版快捷工具条吸顶、调色时自动隐藏红色覆盖（移动时恢复）、移动/缩放按钮并入范围操作区且可切换/Esc 取消拖动、全局路由再收紧（隐藏/0 不透明/剪贴的全图层不承接全局调节，带蒙版层 scope 归 local）、智能优化完成后按钮禁用并改「已完成智能优化」、标签页滚动位置记忆、快速导出沿用详细导出质量、桌面标签均分；新增 Windows 双击启动网页版 Start-MeowTu-Web.cmd + start_web.py；web-review 新增对应断言。

## 2026-12-23 GrabCut 抠图新版包合并（Chong 交来）
- 包基于 2b175ec：示例图橘猫、手机修复、滤镜全局、删自定义、蒙版移动均在，无回退；PROGRESS 保留现行版追加本记录。Java 源码与现行一致。
- 改动（网页）：抠图页新增选区工具 cut-tools.js（自由套索/椭圆/画笔涂选/魔棒选色/矩形/智能框选，选区操作补选/减去/相交、笔径/容差/羽化、撤回一笔、反选）；粗选后「智能抠图」GrabCut 按不规则选区内外采样识别边缘（grabcut refine，选区外确定背景、保留镂空），也可直接确认保留所选；蒙版面板改版（添加/减去/相交/替换按钮组、绘制/调色/填充/位置分页、画笔 Alt 擦除与 [ ] 调径）。

## 2026-12-25/26 示例图与智能优化收尾（最终版）
- 示例图换为 Chong 提供的暗版橘猫图（网页 webapp/web 与 Java SamplePhoto 同步）；智能优化算法按图测量改进：黑场健康的图不提阴影、预估提亮对饱和的放大再决定加减饱和、偏暖图大提亮时预冷色温、高光/白场补足、清晰度收敛，网页 adjust.js 与 Java AdvAdjust 同公式。示例图一键优化后接近手动调版（逐像素平均差 0.0224），五类图（过曝/正常/极暗/逆光/示例）实测均正常；手动成品目标图已删除，算法不依赖它。
- JAR 重打 652,791 字节；Java SmartOptimizeTest、Smoke105 全过，浏览器真点实测零报错。已部署 Pages，2026-12-26 推 GitHub 并打包最终版。项目答辩完成，告一段落。
