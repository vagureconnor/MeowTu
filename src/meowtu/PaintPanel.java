package meowtu;

import meowtu.flatui.FlatTheme;
import meowtu.flatui.FlatWidgets;

import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * 绘画页：画笔/橡皮/形状/矩形选区/自由变换/蒙版编辑/换背景的最小可用 UI。
 * 绘画落到活动像素层（调整层会明确提示先选像素层），每笔一步可撤销。
 */
public class PaintPanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private final MainFrame frame;
    private final Editor editor;
    private final JButton colorBtn = new JButton("颜色");
    private final JLabel layerHint = new JLabel("");

    public PaintPanel(MainFrame frame, Editor editor) {
        super(new BorderLayout());
        this.frame = frame;
        this.editor = editor;
        setOpaque(false);
        JPanel body = new TrackPanel();
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setOpaque(false);
        body.setBorder(BorderFactory.createEmptyBorder(4, 10, 10, 10));

        layerHint.setForeground(FlatTheme.TEXT_FAINT);
        layerHint.setFont(layerHint.getFont().deriveFont(11f));
        body.add(layerHint);

        body.add(FlatWidgets.section("画笔与形状"));
        JPanel tools = new JPanel(new GridLayout(2, 3, 6, 4));
        tools.setOpaque(false);
        ButtonGroup group = new ButtonGroup();
        tools.add(toolBtn("画笔", group, CanvasPanel.Tool.BRUSH));
        tools.add(toolBtn("橡皮", group, CanvasPanel.Tool.ERASER));
        tools.add(toolBtn("形状", group, CanvasPanel.Tool.SHAPE));
        tools.add(toolBtn("选区", group, CanvasPanel.Tool.SELECT));
        tools.add(toolBtn("移动层", group, CanvasPanel.Tool.TRANSFORM));
        tools.add(toolBtn("蒙版笔", group, CanvasPanel.Tool.MASK_PAINT));
        body.add(tools);

        JPanel colorRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        colorRow.setOpaque(false);
        colorBtn.addActionListener(e -> {
            Color c = JColorChooser.showDialog(this, "选择画笔颜色", frame.canvas().paintColor);
            if (c != null) { frame.canvas().paintColor = c; syncColorBtn(); }
        });
        colorRow.add(colorBtn);
        for (int rgb : new int[]{0xFF3B30, 0xFF9500, 0xFFCC00, 0x34C759, 0x0A84FF, 0xBF5AF2, 0xFFFFFF, 0x000000}) {
            JButton sw = new JButton();
            sw.setBackground(new Color(rgb));
            sw.setPreferredSize(new Dimension(22, 22));
            sw.addActionListener(e -> { frame.canvas().paintColor = new Color(rgb); syncColorBtn(); });
            colorRow.add(sw);
        }
        body.add(colorRow);

        FlatWidgets.SliderRow size = new FlatWidgets.SliderRow("笔宽", 1, 200, 24, 1);
        size.slider.addChangeListener(e -> frame.canvas().brushSize = (int) size.value());
        body.add(size);

        JPanel shapeRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        shapeRow.setOpaque(false);
        JComboBox<String> shapeBox = new JComboBox<>(new String[]{"矩形", "椭圆", "直线"});
        shapeBox.addActionListener(e -> frame.canvas().shapeKind =
                switch (shapeBox.getSelectedIndex()) { case 1 -> "ellipse"; case 2 -> "line"; default -> "rect"; });
        JCheckBox fillBox = new JCheckBox("填充", true);
        fillBox.setOpaque(false);
        fillBox.addActionListener(e -> frame.canvas().shapeFill = fillBox.isSelected());
        shapeRow.add(new JLabel("形状"));
        shapeRow.add(shapeBox);
        shapeRow.add(fillBox);
        body.add(shapeRow);
        body.add(hint("在画布上拖动绘画；新建空层后直接画即可"));

        body.add(FlatWidgets.section("选区（先用「选区」工具拖框）"));
        JPanel selRow = new JPanel(new GridLayout(2, 3, 6, 4));
        selRow.setOpaque(false);
        selRow.add(btn("填充选区", () -> selOp("fill")));
        selRow.add(btn("擦除选区", () -> selOp("erase")));
        selRow.add(btn("擦除选区外", () -> selOp("eraseOutside")));
        selRow.add(btn("复制为新层", () -> {
            Rectangle r = frame.canvas().getSelectionRect();
            if (r == null) { frame.setStatus("还没有选区：先拖出选框"); return; }
            if (editor.copySelectionToLayer(r)) { frame.afterLayerChange(); frame.setStatus("选区已复制为新图层"); }
            else frame.setStatus("活动层是调整层，请先选中像素图层");
        }));
        selRow.add(btn("取消选区", () -> frame.canvas().clearSelection()));
        body.add(selRow);

        body.add(FlatWidgets.section("自由变换（活动层内容）"));
        FlatWidgets.SliderRow dx = new FlatWidgets.SliderRow("水平位移", -500, 500, 0, 1);
        FlatWidgets.SliderRow dy = new FlatWidgets.SliderRow("垂直位移", -500, 500, 0, 1);
        FlatWidgets.SliderRow sc = new FlatWidgets.SliderRow("缩放%", 10, 300, 100, 1);
        FlatWidgets.SliderRow ang = new FlatWidgets.SliderRow("旋转°", -180, 180, 0, 1);
        body.add(dx); body.add(dy); body.add(sc); body.add(ang);
        body.add(leftRow(btn("应用变换", () -> {
            if (editor.transformActiveLayer(dx.value(), dy.value(), sc.value(), ang.value())) {
                frame.afterLayerChange();
                frame.setStatus("自由变换已应用（可撤销）");
            } else frame.setStatus("活动层是调整层，请先选中像素图层");
        })));
        body.add(hint("或用「移动层」工具在画布上拖动"));

        body.add(FlatWidgets.section("图层蒙版"));
        JPanel maskRow = new JPanel(new GridLayout(2, 3, 6, 4));
        maskRow.setOpaque(false);
        maskRow.add(btn("添加白蒙版", () -> maskOp("addWhite")));
        maskRow.add(btn("添加黑蒙版", () -> maskOp("addBlack")));
        maskRow.add(btn("反相蒙版", () -> maskOp("invert")));
        maskRow.add(btn("启用/停用", () -> maskOp("toggle")));
        maskRow.add(btn("删除蒙版", () -> maskOp("delete")));
        body.add(maskRow);
        JPanel maskBrushRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        maskBrushRow.setOpaque(false);
        JToggleButton black = new JToggleButton("涂黑（隐藏）", true);
        JToggleButton white = new JToggleButton("涂白（显现）");
        ButtonGroup mg = new ButtonGroup();
        mg.add(black); mg.add(white);
        black.addActionListener(e -> { frame.canvas().maskWhite = false; frame.setTool(CanvasPanel.Tool.MASK_PAINT); });
        white.addActionListener(e -> { frame.canvas().maskWhite = true; frame.setTool(CanvasPanel.Tool.MASK_PAINT); });
        maskBrushRow.add(black);
        maskBrushRow.add(white);
        body.add(maskBrushRow);
        body.add(hint("蒙版笔涂抹：黑=隐藏，白=显现"));

        body.add(FlatWidgets.section("换背景（抠图后）"));
        body.add(hint("先到「抠图」页执行抠图，再选背景应用"));
        body.add(leftRow(btn("去抠图页换背景", () -> frame.setTool(CanvasPanel.Tool.CUTOUT_RECT))));

        JScrollPane sp = new JScrollPane(body);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sp.getVerticalScrollBar().setUnitIncrement(16);
        add(sp, BorderLayout.CENTER);
        syncColorBtn();
    }

    private void syncColorBtn() {
        Color c = frame.canvas().paintColor;
        colorBtn.setText(String.format("颜色 #%02X%02X%02X", c.getRed(), c.getGreen(), c.getBlue()));
    }

    private JToggleButton toolBtn(String text, ButtonGroup g, CanvasPanel.Tool t) {
        JToggleButton b = new JToggleButton(text);
        g.add(b);
        b.addActionListener(e -> frame.setTool(t));
        return b;
    }

    private JButton btn(String text, Runnable r) {
        JButton b = new JButton(text);
        b.addActionListener(e -> { if (frame.hasImage()) r.run(); else frame.setStatus("先打开一张图片"); });
        return b;
    }

    private JPanel leftRow(JComponent c) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        p.setOpaque(false);
        p.add(c);
        return p;
    }

    private JLabel hint(String text) {
        JLabel l = new JLabel(text);
        l.setForeground(FlatTheme.TEXT_FAINT);
        l.setFont(l.getFont().deriveFont(11f));
        return l;
    }

    private void selOp(String op) {
        Rectangle r = frame.canvas().getSelectionRect();
        if (r == null) { frame.setStatus("还没有选区：先用选区工具拖出选框"); return; }
        if (editor.selectionOp(r, op, frame.canvas().paintColor)) {
            frame.afterLayerChange();
            frame.setStatus("选区操作已应用（可撤销）");
        } else frame.setStatus("活动层是调整层，请先选中像素图层");
    }

    private void maskOp(String op) {
        if (editor.maskOp(op)) {
            frame.afterLayerChange();
            frame.setStatus("蒙版已更新（可撤销）");
            syncFromEngine();
        }
    }

    public void syncFromEngine() {
        Editor.Layer a = editor.activeLayer();
        if (a == null) { layerHint.setText(""); return; }
        layerHint.setText("当前层：" + a.name + (a.kind.equals("adj") ? "（调整层，绘画请选像素层）" : "")
                + (a.mask == null ? " · 无蒙版" : a.maskEnabled ? " · 蒙版启用中" : " · 蒙版已停用"));
    }
}
