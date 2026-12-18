package meowtu;

import meowtu.core.Formats;
import meowtu.core.Img;
import meowtu.grabcut.GrabCut;

import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * 抠图面板：矩形框选主体 → GrabCut 图割 →（可选）前景/背景画笔修补后重算 →
 * 透明预览/换背景预览 → 应用为当前图或导出透明 PNG。
 */
public class CutoutPanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private final MainFrame frame;
    private final JLabel status = new JLabel("先点「框选主体」，在画布上拖出矩形");
    private BufferedImage resultImage;   // 带 alpha 的抠图结果（文档尺寸，活动层内容）
    private Color bgColor;               // null=透明预览
    private BufferedImage bgImage;       // 自选背景图（非 null 时优先于 bgColor）
    private JButton applyBtn;
    private long cutTicket;
    private long resultRevision;
    private Editor.Layer resultLayer;
    private BufferedImage resultSource;

    private boolean hasCurrentResult() {
        return resultImage != null && resultRevision == frame.editRevision() &&
                resultLayer == frame.editor().activeLayer();
    }

    public CutoutPanel(MainFrame frame) {
        super(new BorderLayout(0, 6));
        this.frame = frame;
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel body = new JPanel();
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setOpaque(false);

        status.setForeground(meowtu.flatui.FlatTheme.TEXT_DIM);
        status.setFont(status.getFont().deriveFont(12f));
        body.add(status);
        body.add(Box.createVerticalStrut(6));

        ButtonGroup group = new ButtonGroup();
        JPanel tools = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        tools.setOpaque(false);
        JToggleButton rectBtn = toolBtn("框选主体", group, () -> frame.setTool(CanvasPanel.Tool.CUTOUT_RECT));
        JToggleButton fgBtn = toolBtn("补前景笔", group, () -> frame.setTool(CanvasPanel.Tool.CUTOUT_FG));
        JToggleButton bgBtn = toolBtn("补背景笔", group, () -> frame.setTool(CanvasPanel.Tool.CUTOUT_BG));
        rectBtn.setSelected(true);
        tools.add(rectBtn); tools.add(fgBtn); tools.add(bgBtn);
        body.add(tools);
        body.add(leftRow(btn("清除框与画笔", () -> { frame.canvas().clearCutout(); frame.canvas().setOverlayImage(null); resultImage = null; cutTicket++; })));

        JButton run = new JButton("执行抠图");
        run.putClientProperty("flat.primary", Boolean.TRUE);
        run.addActionListener(e -> runCutout());
        body.add(leftRow(run));
        JLabel tip = new JLabel("框不准或边缘有误时，用画笔在错处涂抹后再次执行");
        tip.setForeground(meowtu.flatui.FlatTheme.TEXT_FAINT);
        tip.setFont(tip.getFont().deriveFont(11f));
        body.add(tip);
        body.add(Box.createVerticalStrut(8));

        body.add(meowtu.flatui.FlatWidgets.section("预览背景"));
        JPanel bgRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        bgRow.setOpaque(false);
        bgRow.add(btn("透明", () -> { bgColor = null; showPreview(); }));
        bgRow.add(btn("白色", () -> { bgColor = Color.WHITE; showPreview(); }));
        bgRow.add(btn("黑色", () -> { bgColor = Color.BLACK; showPreview(); }));
        bgRow.add(btn("蓝色", () -> { bgColor = new Color(0x4A9EFF); showPreview(); }));
        bgRow.add(btn("自选…", () -> {
            Color c = JColorChooser.showDialog(this, "选择背景色", Color.WHITE);
            if (c != null) { bgColor = c; showPreview(); }
        }));
        body.add(bgRow);
        JPanel bgLib = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        bgLib.setOpaque(false);
        for (meowtu.nl.NlEdit.Bg bg : meowtu.nl.NlEdit.BACKGROUNDS) {
            bgLib.add(btn(bg.name, () -> { bgImage = null; bgColor = null; showPreview(bg); }));
        }
        bgLib.add(btn("自选背景图…", this::chooseBgImage));
        body.add(bgLib);
        body.add(Box.createVerticalStrut(8));

        JPanel acts = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        acts.setOpaque(false);
        JButton apply = new JButton("应用到活动层");
        applyBtn = apply;
        apply.addActionListener(e -> {
            if (!hasCurrentResult()) { frame.setStatus("请在当前图层重新执行抠图"); return; }
            frame.canvas().setOverlayImage(null);
            // 应用的是预览所见：选了背景就连背景一起应用到活动层，其余图层/文字不受影响
            BufferedImage out = composedResult();
            if (frame.editor().replaceActiveCanvas(out, bgImage != null || bgColor != null ? "抠图换背景" : "抠图")) {
                frame.afterLayerChange();
                frame.setStatus("抠图已应用到活动层（可撤销）");
            } else frame.setStatus("活动层是调整层，请先选中像素图层");
        });
        JButton export = new JButton("导出透明 PNG");
        export.addActionListener(e -> exportPng());
        acts.add(apply); acts.add(export);
        body.add(acts);

        add(body, BorderLayout.NORTH);
    }

    private JToggleButton toolBtn(String text, ButtonGroup g, Runnable r) {
        JToggleButton b = new JToggleButton(text);
        g.add(b);
        b.addActionListener(e -> { if (frame.hasImage()) r.run(); });
        return b;
    }

    private JButton btn(String text, Runnable r) {
        JButton b = new JButton(text);
        b.addActionListener(e -> r.run());
        return b;
    }

    private JPanel leftRow(JComponent c) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        p.setOpaque(false);
        p.add(c);
        return p;
    }

    /** 执行 GrabCut：降采样算蒙版 → 放大 alpha → 合成结果。 */
    private void runCutout() {
        if (!frame.hasImage()) { frame.setStatus("先打开一张图片"); return; }
        Rectangle rect = frame.canvas().getCutoutRect();
        if (rect == null) { frame.setStatus("还没有框选：先在画布上拖出主体矩形"); return; }
        Editor.Layer active = frame.editor().activeLayer();
        if (active == null || active.canvas == null) {
            frame.setStatus("活动层是调整层，抠图请先选中像素图层"); return;
        }
        Editor snapshot = frame.editor().copyForFileTask();
        long revision = frame.editRevision(), ticket = ++cutTicket;
        List<Point> foreground = scalePoints(frame.canvas().getFgStrokes(),1,1,2);
        List<Point> background = scalePoints(frame.canvas().getBgStrokes(),1,1,2);
        resultImage = null;
        frame.canvas().setOverlayImage(null);
        status.setText("抠图计算中…（大图会先缩小计算）");
        frame.setStatus("抠图计算中…");
        new SwingWorker<BufferedImage, Void>() {
            private BufferedImage base;

            @Override protected BufferedImage doInBackground() {
                base = snapshot.renderActiveLayerCanvas();
                BufferedImage small = Img.downscale(base, 460);
                double fx = (double) small.getWidth() / base.getWidth();
                double fy = (double) small.getHeight() / base.getHeight();
                Rectangle sr = new Rectangle(
                        (int) (rect.x * fx), (int) (rect.y * fy),
                        Math.max(2, (int) (rect.width * fx)), Math.max(2, (int) (rect.height * fy)));
                List<Point> fg = scalePoints(List.of(foreground), fx, fy, 1);
                List<Point> bg = scalePoints(List.of(background), fx, fy, 1);
                int[] alphaSmall = GrabCut.alpha(small, sr, fg, bg, 3);
                // alpha 放大到原图尺寸
                BufferedImage aImg = new BufferedImage(small.getWidth(), small.getHeight(), BufferedImage.TYPE_INT_ARGB);
                int[] ap = new int[alphaSmall.length];
                for (int i = 0; i < ap.length; i++) ap[i] = (alphaSmall[i] << 24) | 0xFFFFFF;
                aImg.setRGB(0, 0, small.getWidth(), small.getHeight(), ap, 0, small.getWidth());
                BufferedImage aFull = Img.resize(aImg, base.getWidth(), base.getHeight());
                int[] basePx = Img.pixels(base);
                int[] alphaPx = Img.pixels(aFull);
                for (int i = 0; i < basePx.length; i++) {
                    int a = ((alphaPx[i] >>> 24) * (basePx[i] >>> 24) + 127) / 255;
                    basePx[i] = (a << 24) | (basePx[i] & 0xFFFFFF);
                }
                return Img.fromPixels(base.getWidth(), base.getHeight(), basePx);
            }

            @Override protected void done() {
                if (ticket != cutTicket) return;
                if (revision != frame.editRevision() || active != frame.editor().activeLayer()) {
                    status.setText("文档或活动图层已变更，请重新抠图");
                    return;
                }
                try {
                    resultImage = get();
                    resultLayer = active;
                    resultRevision = revision;
                    resultSource = base;
                    status.setText("抠图完成：可换背景预览、应用或导出");
                    frame.setStatus("抠图完成");
                    showPreview();
                } catch (Exception ex) {
                    status.setText("抠图失败：" + ex.getCause());
                    frame.setStatus("抠图失败");
                }
            }
        }.execute();
    }

    private List<Point> scalePoints(List<List<Point>> strokes, double fx, double fy, int step) {
        List<Point> out = new ArrayList<>();
        for (List<Point> stroke : strokes) {
            // 采样：每隔几个点取一个即可代表笔画
            for (int i = 0; i < stroke.size(); i += step) {
                Point p = stroke.get(i);
                out.add(new Point((int) (p.x * fx), (int) (p.y * fy)));
            }
        }
        return out;
    }

    /** 当前预览所见的活动层结果：透明主体，或主体合成到所选背景上。 */
    private BufferedImage composedResult() {
        if (bgImage != null) {
            BufferedImage bg = coverResize(bgImage, resultImage.getWidth(), resultImage.getHeight());
            return meowtu.nl.NlEdit.compositeOver(resultImage, bg);
        }
        if (bgColor == null) return Img.copy(resultImage);
        BufferedImage comp = new BufferedImage(resultImage.getWidth(), resultImage.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = comp.createGraphics();
        g.setColor(bgColor);
        g.fillRect(0, 0, comp.getWidth(), comp.getHeight());
        g.drawImage(resultImage, 0, 0, null);
        g.dispose();
        return comp;
    }

    private void showPreview() { showPreview(null); }

    private void showPreview(meowtu.nl.NlEdit.Bg libBg) {
        if (!hasCurrentResult()) {
            frame.setStatus("请在当前图层重新执行抠图");
            return;
        }
        if (libBg != null) {
            BufferedImage blur = libBg.type.equals("blur")
                    ? meowtu.nl.NlEdit.blurredCopy(resultSource, 12) : null;
            bgImage = meowtu.nl.NlEdit.renderBackground(libBg, resultImage.getWidth(), resultImage.getHeight(), blur);
            bgColor = null;
        }
        // 预览 = 把结果放回活动层位置与整幅文档合成（多图层/文字都在），不是孤零零一张覆盖图
        frame.canvas().setOverlayImage(frame.editor().compositeWithActiveReplaced(composedResult()));
        if (applyBtn != null) applyBtn.setText(bgImage != null || bgColor != null ? "应用抠图+背景到活动层" : "应用到活动层");
    }

    private void chooseBgImage() {
        JFileChooser fc = new JFileChooser();
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("图片文件", "png", "jpg", "jpeg", "bmp", "gif", "tiff", "tif"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try {
            bgImage = Formats.load(fc.getSelectedFile());
            bgColor = null;
            showPreview();
        } catch (Exception ex) {
            frame.setStatus("背景图打开失败：" + ex.getMessage());
        }
    }

    /** 背景图等比放大铺满画布（cover，居中裁剪）。 */
    private static BufferedImage coverResize(BufferedImage img, int w, int h) {
        double sc = Math.max((double) w / img.getWidth(), (double) h / img.getHeight());
        int dw = Math.max(w, (int) Math.round(img.getWidth() * sc));
        int dh = Math.max(h, (int) Math.round(img.getHeight() * sc));
        BufferedImage scaled = Img.resize(img, dw, dh);
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(scaled, (w - dw) / 2, (h - dh) / 2, null);
        g.dispose();
        return out;
    }

    private void exportPng() {
        if (!hasCurrentResult()) { frame.setStatus("请在当前图层重新执行抠图"); return; }
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new File("meowtu-cutout.png"));
        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                Formats.save(fc.getSelectedFile(), resultImage, "png", 1f, 100);
                frame.setStatus("已导出透明 PNG：" + fc.getSelectedFile().getName());
            } catch (Exception ex) {
                frame.setStatus("导出失败：" + ex.getMessage());
            }
        }
    }
}
