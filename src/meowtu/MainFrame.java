package meowtu;

import meowtu.core.*;
import meowtu.filters.Filters;
import meowtu.flatui.FlatIcons;
import meowtu.flatui.FlatTheme;
import meowtu.flatui.FlatWidgets;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.util.List;

/**
 * 主窗口：顶部命令栏、左侧工具栏、中央画布、右侧参数页和底部状态栏。
 * 编辑状态（底图/常驻调节参数/曲线/文字/完整状态历史）由 Editor 持有，本类负责布局与 UI 同步。
 */
public class MainFrame extends JFrame {
    private static final long serialVersionUID = 1L;
    public static final int TAB_ADJUST = 0, TAB_FILTERS = 1, TAB_GEOMETRY = 2,
            TAB_TEXT = 3, TAB_PAINT = 4, TAB_CUTOUT = 5, TAB_LAYERS = 6, TAB_ADV = 7, TAB_SMART = 8;
    private static final String[] COMPARE_NAMES = {"不对比", "左右分屏", "滑块擦除", "长按原图"};
    private int compareIndex = 0;
    private JButton compareBtn;
    private boolean rendering, pending, showAfterRender;
    private long revision;
    private long editRevision;

    long editRevision() { return editRevision; }
    private final JLabel progress = new JLabel();
    private final JButton showBtn = new JButton("对比演示  F8");

    private final CanvasPanel canvas = new CanvasPanel();
    private final JTabbedPane tabs = new JTabbedPane(JTabbedPane.TOP, JTabbedPane.SCROLL_TAB_LAYOUT);
    private final JLabel statusLabel = new JLabel("就绪");
    private final JLabel infoLabel = new JLabel("");
    private final JButton undoBtn = new JButton("撤销", FlatIcons.undo(16));
    private final JButton redoBtn = new JButton("重做", FlatIcons.redo(16));

    private final Editor editor = new Editor();
    private boolean projectDirty;
    private String fileName = "";

    private AdjustPanel adjustPanel;
    private CurvesPanel curvesPanel;
    private FiltersPanel filtersPanel;
    private HistogramPanel histogramPanel;
    private TextPanel textPanel;
    private LayersPanel layersPanel;
    private HistoryPanel historyPanel;
    private SmartPanel smartPanel;
    private AdvPanel advPanel;
    private final JToggleButton[] toolButtons = new JToggleButton[6];
    private PaintPanel paintPanel;

    // 响应式布局：窄/竖窗口（手机竖屏）时左栏变顶部横条、右面板移到底部
    private JPanel rootPanel, toolbarPanel, rightWrap, statusBarPanel;
    private boolean portrait;
    private boolean layoutReady;

    public MainFrame() {
        super("喵图 MeowTu");
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent event) {
                if (confirmDiscard()) dispose();
            }
        });
        Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
        portrait = screen.width <= 760 || screen.width < screen.height;
        if (portrait) {
            setSize(Math.max(320, screen.width), Math.max(480, screen.height));
            setMinimumSize(new Dimension(300, 420));
        } else {
            Rectangle work = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
            setSize(Math.min(work.width, 1320), Math.min(work.height, 840));
            setMinimumSize(new Dimension(980, 620));
        }
        setLocationRelativeTo(null);
        loadWindowIcon();
        buildMenu();
        undoBtn.addActionListener(e -> undo());
        redoBtn.addActionListener(e -> redo());
        showBtn.addActionListener(e -> showComparison());
        buildLayout();
        setContentPane(new StudioHome(this::openFile, this::openProject, this::makeSampleImage, this::makeLandscape));
        canvas.setListener(new CanvasPanel.Listener() {
            @Override public void onInteractionEnd() { checkpoint("移动文字"); updateInfo(); }
            @Override public void onZoomChanged() { updateInfo(); }
            @Override public void onPerspectivePointsChanged() {
                setStatus("已点选 " + canvas.getPerspectivePoints().size() + " / 4 个透视点");
            }
            @Override public void onPaintAction(CanvasPanel.PaintAction a) { applyPaintAction(a); }
        });
        canvas.setTextObjects(editor.texts());
        updateHistoryButtons();
    }

    private void loadWindowIcon() {
        try (InputStream in = getClass().getResourceAsStream("/meowtu-logo-final.png")) {
            if (in == null) return;
            BufferedImage img = ImageIO.read(in);
            if (img == null) return;
            // 原图非正方形，直接设图标会被系统在方形图标位挤压：先居中贴到正方形透明画布
            int side = Math.max(img.getWidth(), img.getHeight());
            if (side != img.getWidth() || side != img.getHeight()) {
                BufferedImage sq = new BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = sq.createGraphics();
                g.drawImage(img, (side - img.getWidth()) / 2, (side - img.getHeight()) / 2, null);
                g.dispose();
                img = sq;
            }
            setIconImage(img);
        } catch (Exception ignored) { /* 无图标不影响使用 */ }
    }

    // ---------- 布局 ----------
    private void buildMenu() {
        JMenuBar bar = new JMenuBar();
        bar.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));
        JMenu file = new JMenu("文件");
        file.add(item("打开…", "ctrl O", e -> openFile()));
        file.add(item("保存", "ctrl S", e -> saveFile()));
        file.add(item("导出…", null, e -> exportFile()));
        file.add(item("示例 · 橘猫", null, e -> makeSampleImage()));
        file.add(item("示例 · 暮色湖畔", null, e -> makeLandscape()));
        file.addSeparator();
        file.add(item("打开工程…（.meowtu）", null, e -> openProject()));
        file.add(item("保存工程…（.meowtu）", null, e -> saveProject()));
        file.add(item("导出配方…", null, e -> saveRecipe()));
        file.add(item("套用配方…", null, e -> applyRecipeFile()));
        file.addSeparator();
        file.add(item("退出", null, e -> { if (confirmDiscard()) dispose(); }));
        JMenu edit = new JMenu("编辑");
        edit.add(item("撤销", "ctrl Z", e -> undo()));
        edit.add(item("重做", "ctrl Y", e -> redo()));
        edit.add(item("对比演示", "F8", e -> showComparison()));
        JMenu help = new JMenu("帮助");
        help.add(item("关于喵图", null, e -> showAbout()));
        bar.add(file); bar.add(edit); bar.add(help);
        setJMenuBar(bar);
    }

    private JMenuItem item(String text, String accel, java.awt.event.ActionListener l) {
        JMenuItem mi = new JMenuItem(text);
        if (accel != null) mi.setAccelerator(KeyStroke.getKeyStroke(accel));
        mi.addActionListener(l);
        return mi;
    }

    private void buildLayout() {
        rootPanel = new JPanel(new BorderLayout());
        rootPanel.setBackground(FlatTheme.BG);
        canvas.setBorder(BorderFactory.createEmptyBorder());
        rightWrap = buildRightPanel();
        statusBarPanel = buildStatusBar();
        applyLayout();
        setContentPane(rootPanel);
        layoutReady = true;
        // 窗口尺寸跨过阈值时自动切换布局（手机旋转、浏览器窗口缩放）
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent e) {
                if (!layoutReady) return;
                boolean want = getWidth() <= 760 || getWidth() < getHeight();
                if (want != portrait) { portrait = want; applyLayout(); }
            }
        });
    }

    /** 按当前横/竖模式装配根布局：横=左栏+右面板；竖=顶部横条（可横滑）+底部面板。 */
    private void applyLayout() {
        toolbarPanel = buildToolBar(portrait);
        rootPanel.removeAll();
        if (portrait) {
            tabs.setPreferredSize(new Dimension(0, 288));
            rootPanel.add(toolbarPanel, BorderLayout.NORTH);
            rootPanel.add(canvas, BorderLayout.CENTER);
            JPanel bottom = new JPanel(new BorderLayout());
            bottom.setBackground(FlatTheme.BG);
            bottom.add(rightWrap, BorderLayout.CENTER);
            bottom.add(statusBarPanel, BorderLayout.SOUTH);
            rootPanel.add(bottom, BorderLayout.SOUTH);
        } else {
            tabs.setPreferredSize(new Dimension(392, 0));
            rootPanel.add(commandBar, BorderLayout.NORTH);
            rootPanel.add(toolbarPanel, BorderLayout.WEST);
            rootPanel.add(canvas, BorderLayout.CENTER);
            rootPanel.add(rightWrap, BorderLayout.EAST);
            rootPanel.add(statusBarPanel, BorderLayout.SOUTH);
        }
        updateHistoryButtons();
        setTool(canvas.getTool());
        if (compareBtn != null)
            compareBtn.setToolTipText("对比模式：" + COMPARE_NAMES[compareIndex] + "（点一下切换）");
        rootPanel.revalidate();
        rootPanel.repaint();
    }

    /** 对比模式循环切换（原顶栏下拉框改为左栏按钮，点一下换一种）。 */
    private void cycleCompare() {
        compareIndex = (compareIndex + 1) % COMPARE_NAMES.length;
        CanvasPanel.Compare mode = switch (compareIndex) {
            case 1 -> CanvasPanel.Compare.SPLIT;
            case 2 -> CanvasPanel.Compare.SLIDE;
            case 3 -> CanvasPanel.Compare.HOLD;
            default -> CanvasPanel.Compare.OFF;
        };
        canvas.setCompare(mode);
        compareBtn.setText(compareIndex == 0 ? "对比" : COMPARE_NAMES[compareIndex]);
        compareBtn.setToolTipText("对比模式：" + COMPARE_NAMES[compareIndex] + "（点一下切换）");
        if (mode == CanvasPanel.Compare.HOLD) setStatus("在画布上按住鼠标即可查看原图");
    }

    private JPanel commandBar;

    private JPanel buildToolBar(boolean horizontal) {
        JPanel bar = new JPanel(horizontal ? new GridLayout(2, 0, 3, 3) : null);
        if (!horizontal) bar.setLayout(new BoxLayout(bar, BoxLayout.Y_AXIS));
        bar.setBorder(BorderFactory.createEmptyBorder(8, 6, 8, 6));
        commandBar = new JPanel();
        commandBar.setLayout(new BoxLayout(commandBar, BoxLayout.X_AXIS));
        commandBar.setBorder(BorderFactory.createEmptyBorder(9, 14, 9, 14));
        commandBar.setBackground(FlatTheme.BG_PANEL);
        JPanel row = horizontal ? bar : commandBar;
        if (!horizontal) {
            JLabel brand = new JLabel("MeowTu");
            brand.setForeground(FlatTheme.ACCENT);
            brand.setFont(brand.getFont().deriveFont(Font.BOLD, 19f));
            row.add(brand);
            row.add(Box.createHorizontalStrut(24));
        }
        JButton open = new JButton("打开", FlatIcons.open(16));
        open.addActionListener(e -> openFile());
        JButton save = new JButton("保存", FlatIcons.save(16));
        save.addActionListener(e -> saveFile());
        JButton export = new JButton("导出", FlatIcons.exportIcon(16));
        export.putClientProperty("flat.primary", true);
        export.addActionListener(e -> exportFile());
        compareBtn = new JButton(compareIndex == 0 ? "对比" : COMPARE_NAMES[compareIndex], FlatIcons.image(16));
        compareBtn.addActionListener(e -> cycleCompare());
        JButton fit = new JButton("适配", FlatIcons.rect(16));
        fit.addActionListener(e -> canvas.fitZoom());
        showBtn.setText(horizontal ? "演示" : "对比演示  F8");
        for (JButton b : new JButton[]{open, save, undoBtn, redoBtn, fit, compareBtn, showBtn, export}) {
            b.setVerticalTextPosition(horizontal ? SwingConstants.BOTTOM : SwingConstants.CENTER);
            b.setHorizontalTextPosition(horizontal ? SwingConstants.CENTER : SwingConstants.RIGHT);
            b.setBorder(BorderFactory.createEmptyBorder(6, horizontal ? 1 : 12, 6, horizontal ? 1 : 12));
            b.setFont(b.getFont().deriveFont(horizontal ? 11f : 13f));
            if (!horizontal && b == fit) row.add(Box.createHorizontalGlue());
            if (!horizontal && b == undoBtn) row.add(Box.createHorizontalStrut(16));
            row.add(b);
            if (!horizontal && b != export) row.add(Box.createHorizontalStrut(6));
        }
        ButtonGroup group = new ButtonGroup();
        CanvasPanel.Tool[] tools = {CanvasPanel.Tool.BROWSE, CanvasPanel.Tool.CROP, CanvasPanel.Tool.TEXT,
                CanvasPanel.Tool.BRUSH, CanvasPanel.Tool.CUTOUT_RECT, CanvasPanel.Tool.PERSPECTIVE};
        String[] names = {"浏览", "裁剪", "文字", "画笔", "抠图", "透视"};
        Icon[] icons = {FlatIcons.move(20), FlatIcons.crop(20), FlatIcons.text(20), FlatIcons.wand(20), FlatIcons.wand(20), FlatIcons.rect(20)};
        String[] tips = {"浏览/平移/缩放（滚轮）", "裁剪：拖出选框后到几何页应用", "文字：添加后拖动定位", "画笔/形状/选区/蒙版：到绘画页选工具", "抠图：框选主体后到抠图页执行", "透视：点选四角后到几何页矫正"};
        for (int i = 0; i < tools.length; i++) {
            JToggleButton b = FlatWidgets.toolButton(names[i], icons[i], tips[i]);
            b.putClientProperty("rail", true);
            b.setAlignmentX(Component.CENTER_ALIGNMENT);
            group.add(b);
            CanvasPanel.Tool t = tools[i];
            b.addActionListener(e -> setTool(t));
            toolButtons[i] = b;
            bar.add(b);
            if (!horizontal) bar.add(Box.createVerticalStrut(4));
        }
        toolButtons[0].setSelected(true);
        return bar;
    }

    private JPanel buildRightPanel() {
        adjustPanel = new AdjustPanel(this);
        curvesPanel = new CurvesPanel(this);
        filtersPanel = new FiltersPanel(this);
        histogramPanel = new HistogramPanel();
        textPanel = new TextPanel(this);
        adjustPanel.addSection("曲线", curvesPanel);
        adjustPanel.addSection("直方图", histogramPanel);
        tabs.addTab("调节", adjustPanel);
        tabs.addTab("滤镜", filtersPanel);
        tabs.addTab("几何", new GeometryPanel(this));
        tabs.addTab("文字", textPanel);
        paintPanel = new PaintPanel(this, editor);
        tabs.addTab("绘画", paintPanel);
        tabs.addTab("抠图", new CutoutPanel(this));
        layersPanel = new LayersPanel(this, editor);
        historyPanel = new HistoryPanel(this, editor);
        JPanel layerTab = new JPanel(new BorderLayout());
        layerTab.setOpaque(false);
        layerTab.add(layersPanel, BorderLayout.CENTER);
        JPanel histWrap = new JPanel(new BorderLayout());
        histWrap.setOpaque(false);
        histWrap.setBorder(BorderFactory.createTitledBorder("历史记录"));
        histWrap.add(historyPanel, BorderLayout.CENTER);
        histWrap.setPreferredSize(new Dimension(0, 220));
        layerTab.add(histWrap, BorderLayout.SOUTH);
        tabs.addTab("图层", layerTab);
        advPanel = new AdvPanel(this, editor);
        tabs.addTab("高级", advPanel);
        smartPanel = new SmartPanel(this, editor);
        tabs.addTab("智能", smartPanel);
        tabs.setPreferredSize(new Dimension(304, 0));
        tabs.addChangeListener(e -> {
            if (tabs.getSelectedIndex() == TAB_FILTERS) filtersPanel.refreshThumbs(false);
            if (tabs.getSelectedIndex() == TAB_SMART && !rendering) smartPanel.refreshWall(canvas.getImage());
        });
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setBackground(FlatTheme.BG);
        wrap.add(tabs, BorderLayout.CENTER);
        return wrap;
    }

    private JPanel buildStatusBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(FlatTheme.BG_PANEL);
        bar.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
        statusLabel.setForeground(FlatTheme.TEXT_DIM);
        infoLabel.setForeground(FlatTheme.TEXT_FAINT);
        progress.setForeground(FlatTheme.ACCENT);
        progress.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 12));
        bar.add(progress, BorderLayout.WEST);
        bar.add(statusLabel, BorderLayout.CENTER);
        bar.add(infoLabel, BorderLayout.EAST);
        return bar;
    }

    private void showAbout() {
        JOptionPane.showMessageDialog(this,
                "喵图 MeowTu\n纯 Java 图像编辑工具（JDK 17，零第三方库）\n网页版由 CheerpJ 在浏览器中运行同一个 JAR。",
                "关于喵图", JOptionPane.INFORMATION_MESSAGE);
    }

    // ---------- 供面板调用的接口 ----------
    public boolean hasImage() { return editor.hasImage(); }
    public BufferedImage baseImage() { return editor.base(); }
    public CanvasPanel canvas() { return canvas; }
    public Curves curves() { return editor.curves(); }
    public List<TextObject> textObjects() { return editor.texts(); }
    public AdjustParams adjustParams() { return editor.params(); }
    /** 当前完整效果（底图+调节+曲线+文字）的全分辨率合成，离散操作以此为输入。 */
    public BufferedImage bakeCurrent() { return editor.bakeCurrent(); }

    public void setStatus(String s) { statusLabel.setText(s); }

    public void setTool(CanvasPanel.Tool t) {
        canvas.setTool(t);
        CanvasPanel.Tool[] tools = {CanvasPanel.Tool.BROWSE, CanvasPanel.Tool.CROP, CanvasPanel.Tool.TEXT,
                CanvasPanel.Tool.BRUSH, CanvasPanel.Tool.CUTOUT_RECT, CanvasPanel.Tool.PERSPECTIVE};
        for (int i = 0; i < tools.length; i++) {
            CanvasPanel.Tool want = tools[i];
            boolean sel = want == t
                    || (want == CanvasPanel.Tool.CUTOUT_RECT
                        && (t == CanvasPanel.Tool.CUTOUT_FG || t == CanvasPanel.Tool.CUTOUT_BG))
                    || (want == CanvasPanel.Tool.BRUSH
                        && (t == CanvasPanel.Tool.ERASER || t == CanvasPanel.Tool.SHAPE
                            || t == CanvasPanel.Tool.SELECT || t == CanvasPanel.Tool.TRANSFORM
                            || t == CanvasPanel.Tool.MASK_PAINT));
            if (toolButtons[i] != null) toolButtons[i].setSelected(sel);
        }
        switch (t) {
            case CROP, PERSPECTIVE -> tabs.setSelectedIndex(TAB_GEOMETRY);
            case TEXT -> tabs.setSelectedIndex(TAB_TEXT);
            case BRUSH, ERASER, SHAPE, SELECT, TRANSFORM, MASK_PAINT -> tabs.setSelectedIndex(TAB_PAINT);
            case CUTOUT_RECT, CUTOUT_FG, CUTOUT_BG -> tabs.setSelectedIndex(TAB_CUTOUT);
            default -> { }
        }
    }

    /** 绘画动作落到活动层（画笔/橡皮/形状/蒙版笔/拖动变换），一步可撤销。 */
    private void applyPaintAction(CanvasPanel.PaintAction a) {
        if (!editor.hasImage()) return;
        boolean ok = switch (a.kind()) {
            case "brush" -> editor.paintStroke(a.points(), canvas.paintColor, canvas.brushSize, false);
            case "eraser" -> editor.paintStroke(a.points(), canvas.paintColor, canvas.brushSize, true);
            case "shape" -> editor.paintShape(a.rect(), canvas.shapeKind, canvas.paintColor, canvas.brushSize, canvas.shapeFill);
            case "mask" -> editor.maskStroke(a.points(), canvas.maskWhite, canvas.brushSize);
            case "transform" -> editor.transformActiveLayer(a.dx(), a.dy(), 100, 0);
            default -> false;
        };
        if (ok) {
            afterLayerChange();
            setStatus(switch (a.kind()) {
                case "brush" -> "画笔已落笔（可撤销）";
                case "eraser" -> "橡皮已擦除（可撤销）";
                case "shape" -> "形状已添加（可撤销）";
                case "mask" -> "蒙版已涂抹（可撤销）";
                default -> "图层已移动（可撤销）";
            });
        } else {
            setStatus("活动层是调整层，绘画请先在图层页选中像素图层");
        }
    }

    public void checkpoint(String label) {
        if (editor.checkpointAdjust(label)) {
            markEdited();
            updateHistoryButtons();
        }
    }

    /** 通用提交：把结果图设为当前图并入撤销栈（待生效的调节/曲线/文字已包含在结果里，随之归零）。 */
    public void applyCommitted(BufferedImage img, String label) {
        editor.commitImage(img, label);
        afterStateChange(true);
        setStatus(label + " 已应用");
    }

    /** 重新显示当前状态（标签页切换时调用：回到常驻状态的合成显示，滤镜是状态不会被切页清掉）。 */
    public void clearPreview() {
        refreshDisplay();
    }

    public String activeFilter() { return editor.activeFilter(); }
    public double filterStrength() { return editor.filterStrength(); }

    /**
     * 设定当前滤镜（状态式，与网页版同语义）：点选即生效，管线合成时应用恰好一次；
     * 重复点同一个不叠加、不重复入栈；点另一个直接替换。状态变化可撤销。
     */
    public void setFilter(String id, double strength) {
        if (!editor.hasImage()) return;
        if (!editor.setFilter(id, strength)) return;
        syncUIFromEngine();
        setStatus("滤镜：" + filterName(id) + "（再点不变，点其他滤镜替换）");
    }

    /** 设定带参数滤镜（FiltersX）：参数对话框确认后调用，一步可撤销。 */
    public void setFilterParams(String id, java.util.Map<String, Double> params) {
        if (!editor.hasImage()) return;
        if (!editor.setFilterParams(id, params)) return;
        syncUIFromEngine();
        setStatus("滤镜：" + filterName(id));
    }

    /** 取消滤镜，回到无滤镜状态（可撤销）。 */
    public void clearFilter() {
        if (!editor.hasImage()) return;
        if (!editor.clearFilter()) return;
        syncUIFromEngine();
        setStatus("已取消滤镜");
    }

    /** 滤镜强度拖动中：只改数值实时预览，不动历史栈；松手由 checkpoint() 记检查点。 */
    public void setFilterStrengthLive(double strength) {
        if (!editor.hasImage() || editor.activeFilter() == null) return;
        editor.setFilterStrengthLive(strength);
        refreshView();
    }

    private static String filterName(String id) {
        for (Filters.Def d : Filters.all()) if (d.id.equals(id)) return d.name;
        for (meowtu.filters.FiltersX.Def d : meowtu.filters.FiltersX.all()) if (d.id.equals(id)) return d.name;
        return id;
    }

    /** 把文字对象连同当前调节/曲线一起烘焙进底图并提交（对象列表随之清空）。 */
    public void rasterizeTexts() {
        if (!editor.hasImage() || editor.texts().isEmpty()) { setStatus("没有可栅格化的文字"); return; }
        editor.commitTexts();
        afterStateChange(false);
        setStatus("文字已栅格化到图像");
    }

    /** 当前完整效果的合成图（底图+调节+曲线+文字），保存/导出用。 */
    public BufferedImage composite() {
        return editor.bakeCurrent();
    }

    // ---------- 历史与视图同步 ----------
    public void undo() {
        if (!editor.undo()) return;
        afterStateChange(false);
        setStatus("已撤销");
    }

    public void redo() {
        if (!editor.redo()) return;
        afterStateChange(false);
        setStatus("已重做");
    }

    private void updateHistoryButtons() {
        undoBtn.setEnabled(editor.canUndo());
        redoBtn.setEnabled(editor.canRedo());
    }

    /** 按引擎当前状态重画画布（管线合成图）+ 直方图 + 历史按钮 + 信息栏。滑杆/曲线拖动时高频调用。 */
    public void refreshView() {
        markEdited();
        refreshDisplay();
    }

    private void markEdited() {
        if (!editor.hasImage()) return;
        projectDirty = true;
        editRevision++;
    }

    private void refreshDisplay() {
        if (!editor.hasImage()) {
            canvas.setImage(null);
            updateHistoryButtons();
            updateInfo();
            return;
        }
        if (getContentPane() != rootPanel) {
            setContentPane(rootPanel);
            revalidate();
        }
        Dimension doc = editor.getSize();
        canvas.setCoordSize(doc.width, doc.height);
        canvas.setOriginal(editor.original());
        updateHistoryButtons();
        updateInfo();
        if (tabs.getSelectedIndex() == TAB_FILTERS) filtersPanel.refreshThumbs(false);
        if (rendering) { pending = true; return; }
        startPreview();
    }

    // 同时最多一个渲染任务和一次待刷新请求。拖动时只计算最新参数。
    private void startPreview() {
        rendering = true;
        pending = false;
        progress.setText("预览中");
        long started = revision;
        var render = editor.previewTask();
        java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            BufferedImage view = render.get();
            return new Preview(view, Histogram.compute(view));
        }).whenCompleteAsync((result, error) -> {
            rendering = false;
            if (pending) {
                // 连续拖动仍逐帧显示，切图、撤销等离散操作后丢弃旧帧。
                if (started == revision && error == null) canvas.setImage(result.view());
                startPreview();
                return;
            }
            progress.setText("");
            if (error != null) {
                showAfterRender = false;
                canvas.setImage(null);
                setStatus("预览失败：" + error.getMessage());
                return;
            }
            canvas.setImage(result.view());
            histogramPanel.refresh(result.histogram());
            if (tabs.getSelectedIndex() == TAB_SMART) smartPanel.refreshWall(result.view());
            if (showAfterRender) {
                showAfterRender = false;
                if (isShowing()) showComparison();
            }
        }, SwingUtilities::invokeLater);
    }

    private record Preview(BufferedImage view, Histogram histogram) {}

    private void showComparison() {
        if (!hasImage()) {
            setStatus("先打开一张图片或体验示例图，再按 F8 对比");
            return;
        }
        if (rendering) { showAfterRender = true; return; }
        if (editor.original() == null) { setStatus("没有原图可对比"); return; }
        if (!editor.hasEdits()) {
            int choice = JOptionPane.showConfirmDialog(this,
                    "还没有做任何编辑，原图和当前图是一样的。\n先调几下再对比效果更明显。仍要打开对比吗？",
                    "前后对比", JOptionPane.YES_NO_OPTION);
            if (choice != JOptionPane.YES_OPTION) { setStatus("还没有编辑，先调几下再按 F8 对比"); return; }
        }
        // 用接近全分辨率的合成图对比（最长边 2400），不再拿 1100 预览图糊弄
        BufferedImage after = Img.downscale(editor.bakeCurrent(), 2400);
        BufferedImage before = Img.downscale(editor.original(), 2400);
        Dimension size = editor.getSize();
        String note = null;
        if (size.width != editor.original().getWidth() || size.height != editor.original().getHeight()) {
            note = "原图 " + editor.original().getWidth() + "×" + editor.original().getHeight()
                    + "  /  编辑后 " + size.width + "×" + size.height + "（尺寸不同，已等比适配）";
            setStatus("尺寸已变化，对比图已等比适配显示");
        }
        new CompareShow(before, after, note).present(this);
    }

    /** 引擎状态被离散操作/撤销/重做/载入改变后：同步全部 UI（滑杆、曲线、文字列表、滤镜缩略图）。 */
    private void afterStateChange(boolean fit) {
        canvas.setOverlayImage(null);
        syncUIFromEngine();
        if (fit) { canvas.setImage(null); canvas.fitZoom(); }
    }

    /** 把引擎里的参数/曲线/文字/滤镜回填到各面板——撤销后滑杆数值、曲线点、文字、当前滤镜能原样回来靠这里。 */
    private void syncUIFromEngine() {
        markEdited();
        syncControls();
    }

    private void syncControls() {
        revision++;
        adjustPanel.syncFromParams(editor.params());
        curvesPanel.refreshFromEngine();
        textPanel.refreshList();
        filtersPanel.syncFromEngine();
        if (layersPanel != null) layersPanel.syncFromEngine();
        if (paintPanel != null) paintPanel.syncFromEngine();
        if (historyPanel != null) historyPanel.syncFromEngine();
        if (advPanel != null) advPanel.syncFromEngine();
        refreshDisplay();
    }

    /** 活动层切换后：把新活动层的参数/曲线/滤镜等回填全部面板。 */
    public void onActiveLayerChanged() { canvas.setOverlayImage(null); syncControls(); }

    /** 图层结构/属性离散变化后：全量同步（与 afterStateChange 同路，另刷图层面板）。 */
    public void afterLayerChange() { afterStateChange(false); }

    /** 历史面板点击跳转后同步。 */
    public void afterHistoryJump() { afterStateChange(false); }

    /** 几何变换（尺寸可能变化）后：全量同步 + 重新适配画布显示。 */
    public void afterTransform() { afterStateChange(true); }

    /** 图层属性（不透明度等）拖动松手记检查点。 */
    public void checkpointLayerProps() { checkpoint(); }

    public Editor editor() { return editor; }

    /** 调节检查点（滑杆松手/曲线拖完/重置时调用）：把上个安定状态记入撤销栈。 */
    public void checkpoint() {
        if (editor.checkpointAdjust()) updateHistoryButtons();
    }

    /** 重置全部待生效调节（参数+曲线归零）；重置本身记检查点，可撤销回来。 */
    public void resetAllAdjustments() {
        if (!editor.hasImage()) return;
        editor.resetAdjust();
        syncUIFromEngine();
        checkpoint();
        setStatus("已重置全部调节（可撤销恢复）");
    }

    private void updateInfo() {
        if (!editor.hasImage()) { infoLabel.setText(""); return; }
        java.awt.Dimension doc = editor.getSize();
        infoLabel.setText(String.format("%s · %d×%d · 缩放 %.0f%%",
                fileName, doc.width, doc.height, canvas.getZoom() * 100));
    }

    // ---------- 文件操作 ----------
    private boolean confirmDiscard() {
        return !projectDirty || JOptionPane.showConfirmDialog(this,
                "工程有尚未保存的修改，继续后将离开当前编辑？",
                "未保存的工程", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
    }

    private <T> void fileTask(String message, java.util.concurrent.Callable<T> action,
                              java.util.function.Consumer<T> completed) {
        JDialog dialog = new JDialog(this, message, Dialog.ModalityType.DOCUMENT_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));
        content.add(new JLabel(message + "…"), BorderLayout.NORTH);
        JProgressBar bar = new JProgressBar();
        bar.setIndeterminate(true);
        content.add(bar, BorderLayout.CENTER);
        dialog.setContentPane(content);
        dialog.pack();
        dialog.setLocationRelativeTo(this);
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return action.call(); }
            @Override protected void done() {
                dialog.dispose();
                try {
                    completed.accept(get());
                } catch (Exception error) {
                    Throwable cause = error.getCause() != null ? error.getCause() : error;
                    JOptionPane.showMessageDialog(MainFrame.this, message + "失败：" + cause.getMessage(),
                            "喵图", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
        dialog.setVisible(true);
    }

    private void openFile() {
        JFileChooser fc = new JFileChooser();
        fc.setFileFilter(new FileNameExtensionFilter("图片文件", "png", "jpg", "jpeg", "bmp", "gif", "tiff", "tif", "ppm", "pgm"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION || !confirmDiscard()) return;
        File file = fc.getSelectedFile();
        fileTask("打开图片", () -> Formats.load(file), image -> {
            editor.setFreshImage(image);
            afterOpen(file);
        });
    }

    private void afterOpen(File file) {
        fileName = file.getName();
        canvas.clearCrop();
        canvas.clearCutout();
        canvas.clearPerspective();
        canvas.clearSelection();
        afterStateChange(true);
        projectDirty = false;
        setStatus("已打开 " + fileName);
    }

    private boolean confirmOverwrite(File file) {
        return !file.exists() || JOptionPane.showConfirmDialog(this, "覆盖 " + file.getName() + "？",
                "确认覆盖", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
    }

    private void saveFile() {
        if (!editor.hasImage()) { setStatus("先打开一张图片"); return; }
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File(fileName.isEmpty() ? "meowtu.png" : fileName));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File chosen = fc.getSelectedFile();
        String extension = Formats.normalizeFormat(Formats.extension(chosen));
        boolean supported = List.of(Formats.SAVE_FORMATS).contains(extension);
        String format = supported ? extension : "png";
        File file = supported ? chosen : new File(chosen.getParentFile(), chosen.getName() + ".png");
        if (!confirmOverwrite(file)) return;
        Editor snapshot = editor.copyForFileTask();
        fileTask("保存图片", () -> {
            Formats.save(file, snapshot.bakeCurrent(), format, 0.92f, 100);
            return file;
        }, saved -> {
            fileName = saved.getName();
            updateInfo();
            setStatus("已保存 " + fileName);
        });
    }

    private void exportFile() {
        if (!editor.hasImage()) { setStatus("先打开一张图片"); return; }
        JPanel options = new JPanel(new GridLayout(4, 2, 6, 6));
        JComboBox<String> formats = new JComboBox<>(Formats.SAVE_FORMATS);
        String sourceFormat = Formats.normalizeFormat(Formats.extension(new File(fileName)));
        if (List.of(Formats.SAVE_FORMATS).contains(sourceFormat)) formats.setSelectedItem(sourceFormat);
        JSlider quality = new JSlider(10, 100, 92);
        JSpinner scale = new JSpinner(new SpinnerNumberModel(100, 5, 400, 5));
        JLabel estimate = new JLabel(" ");
        Dimension size = editor.getSize();
        BufferedImage preview = canvas.getImage();
        long[] revision = {0};
        Timer estimator = new Timer(180, null);
        estimator.setRepeats(false);
        estimator.addActionListener(event -> {
            String format = (String) formats.getSelectedItem();
            long ticket = revision[0];
            float amount = quality.getValue() / 100f;
            long w = Math.max(1L, (long) size.width * (Integer) scale.getValue() / 100);
            long h = Math.max(1L, (long) size.height * (Integer) scale.getValue() / 100);
            if (preview == null || !("jpg".equals(format) || "png".equals(format))) {
                estimate.setText(w + " × " + h);
                return;
            }
            new SwingWorker<String, Void>() {
                @Override protected String doInBackground() throws Exception {
                    Formats.checkSize(w, h);
                    double fit = Math.min(1.0, 512.0 / Math.max(w, h));
                    BufferedImage sample = Img.resize(preview, Math.max(1, (int) Math.round(w * fit)),
                            Math.max(1, (int) Math.round(h * fit)));
                    long bytes = Formats.encodedSize(sample, format, amount);
                    double extrapolated = (double) bytes * w * h / sample.getWidth() / sample.getHeight();
                    return String.format("%d × %d，估计约 %.0f KB", w, h, extrapolated / 1024);
                }

                @Override protected void done() {
                    if (ticket != revision[0] || !options.isShowing()) return;
                    try { estimate.setText(get()); }
                    catch (Exception error) { estimate.setText("无法估算，请检查输出尺寸"); }
                }
            }.execute();
        });
        Runnable scheduleEstimate = () -> {
            revision[0]++;
            quality.setEnabled("jpg".equals(formats.getSelectedItem()));
            estimator.restart();
        };
        formats.addActionListener(event -> scheduleEstimate.run());
        quality.addChangeListener(event -> { if (!quality.getValueIsAdjusting()) scheduleEstimate.run(); });
        scale.addChangeListener(event -> scheduleEstimate.run());
        options.add(new JLabel("格式")); options.add(formats);
        options.add(new JLabel("JPEG 质量")); options.add(quality);
        options.add(new JLabel("缩放 %")); options.add(scale);
        options.add(new JLabel("输出")); options.add(estimate);
        scheduleEstimate.run();
        int answer = JOptionPane.showConfirmDialog(this, options, "导出选项", JOptionPane.OK_CANCEL_OPTION);
        estimator.stop();
        revision[0]++;
        if (answer != JOptionPane.OK_OPTION) return;
        int percent = (Integer) scale.getValue();
        try {
            Formats.checkSize(Math.max(1L, (long) size.width * percent / 100),
                    Math.max(1L, (long) size.height * percent / 100));
        } catch (java.io.IOException error) {
            setStatus("导出失败：" + error.getMessage());
            return;
        }
        JFileChooser chooser = new JFileChooser();
        String format = (String) formats.getSelectedItem();
        chooser.setSelectedFile(new File("meowtu-export." + format));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File chosen = chooser.getSelectedFile();
        File file = withExtension(chosen, format);
        if (!confirmOverwrite(file)) return;
        float amount = quality.getValue() / 100f;
        Editor snapshot = editor.copyForFileTask();
        fileTask("导出图片", () -> {
            Formats.save(file, snapshot.bakeCurrent(), format, amount, percent);
            return file;
        }, saved -> setStatus("已导出 " + saved.getName()));
    }

    private static File withExtension(File file, String extension) {
        if (Formats.normalizeFormat(Formats.extension(file)).equals(extension)) return file;
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        if (dot > 0) name = name.substring(0, dot);
        return new File(file.getParentFile(), name + "." + extension);
    }

    // ---------- 工程文件 / 配方 ----------
    private void openProject() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("喵图工程文件", "meowtu"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File file = chooser.getSelectedFile();
        fileTask("打开工程", () -> ProjectIO.readProject(ProjectIO.readFile(file.toPath(), 128)), document -> {
            if (!confirmDiscard()) return;
            document.apply(editor);
            afterOpen(file);
        });
    }

    private void saveProject() {
        if (!editor.hasImage()) { setStatus("先打开一张图片"); return; }
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("未命名.meowtu"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File file = withExtension(chooser.getSelectedFile(), "meowtu");
        if (!confirmOverwrite(file)) return;
        Editor snapshot = editor.copyForFileTask();
        fileTask("保存工程", () -> {
            ProjectIO.writeFile(file.toPath(), ProjectIO.exportProject(snapshot), 128);
            return file;
        }, saved -> {
            projectDirty = false;
            setStatus("工程已保存 " + saved.getName());
        });
    }

    private void saveRecipe() {
        if (!editor.hasImage()) { setStatus("先打开一张图片"); return; }
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("配方.meowtu-recipe"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File file = withExtension(chooser.getSelectedFile(), "meowtu-recipe");
        if (!confirmOverwrite(file)) return;
        Editor snapshot = editor.copyForFileTask();
        fileTask("导出配方", () -> {
            ProjectIO.writeFile(file.toPath(), ProjectIO.exportRecipe(snapshot), 32);
            return file;
        }, saved -> setStatus("配方已导出 " + saved.getName()));
    }

    private void applyRecipeFile() {
        if (!editor.hasImage()) { setStatus("先打开一张图片"); return; }
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("喵图配方文件", "meowtu-recipe"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File file = chooser.getSelectedFile();
        Dimension size = editor.getSize();
        int layerCount = editor.layerCount();
        fileTask("读取配方", () -> ProjectIO.readRecipe(ProjectIO.readFile(file.toPath(), 32),
                layerCount, size), recipe -> {
            int count = recipe.apply(editor);
            editor.settleAfterExternalChange();
            afterStateChange(false);
            setStatus("配方已套用 " + count + " 个图层");
        });
    }

    /** 示例图：真实摄影橘猫（内嵌，来源 Pexels），预设青橙调色。 */
    private void makeSampleImage() {
        loadSample(StudioHome.samplePhoto(), "橘猫.jpg", "tealOrange", "橘猫（" + SamplePhoto.CREDIT + "）· 青橙");
    }

    private void makeLandscape() {
        loadSample(StudioHome.landscape(), "暮色湖畔.png", "blackGold", "暮色湖畔 · 黑金");
    }

    private void loadSample(BufferedImage img, String name, String preset, String title) {
        if (!confirmDiscard()) return;
        editor.setFreshImage(img);
        canvas.clearCrop();
        canvas.clearCutout();
        canvas.clearPerspective();
        canvas.clearSelection();
        fileName = name;
        editor.setLut(new Lut.State(preset, 100));
        afterStateChange(true);
        setStatus(title + "    ·    F8 对比    /    Ctrl + Z 还原");
    }
}
