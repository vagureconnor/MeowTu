package meowtu;

import meowtu.core.Img;
import meowtu.filters.Filters;
import meowtu.flatui.FlatWidgets;

import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/**
 * 滤镜面板：缩略图列表 + 强度滑杆 + 「无滤镜」按钮。
 * 滤镜是状态式（与网页版同语义）：点选条目即设为当前滤镜，列表选中态就是当前滤镜高亮；
 * 重复点同一个不叠加，点另一个直接替换，点「无滤镜」取消；强度滑杆拖动实时改、松手记检查点。
 */
public class FiltersPanel extends JPanel {
    private static final long serialVersionUID = 1L;
    private final MainFrame frame;
    private final DefaultListModel<Filters.Def> model = new DefaultListModel<>();
    private final JList<Filters.Def> list = new JList<>(model);
    private final FlatWidgets.SliderRow strength;
    private final JButton noneBtn = new JButton("无滤镜");
    private final Map<String, Icon> thumbs = new HashMap<>();
    private final JLabel currentLabel = new JLabel("");
    private final JButton paramBtn = new JButton("参数滤镜…（19 个带参数）");

    private static final Map<String, String> PARAM_NAMES = Map.ofEntries(
            Map.entry("radius", "半径"), Map.entry("distance", "距离"), Map.entry("angle", "角度"),
            Map.entry("amount", "数量"), Map.entry("threshold", "阈值"), Map.entry("monochrome", "单色(0/1)"),
            Map.entry("amplitude", "振幅"), Map.entry("wavelength", "波长"), Map.entry("direction", "方向(0右/1左)"),
            Map.entry("strength", "强度"), Map.entry("scale", "尺度"), Map.entry("contrast", "对比度"),
            Map.entry("brightness", "亮度"), Map.entry("posX", "光源横位置%"), Map.entry("posY", "光源纵位置%"),
            Map.entry("map", "色带编号"), Map.entry("levels", "色阶数"), Map.entry("level", "阈值电平"));
    private BufferedImage thumbSource;
    private boolean syncing;   // 程序回填选中态/滑杆时屏蔽监听器，避免反馈回路

    public FiltersPanel(MainFrame frame) {
        super(new BorderLayout(0, 6));
        this.frame = frame;
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        for (Filters.Def d : Filters.all()) model.addElement(d);
        list.setCellRenderer(new ThumbRenderer());
        list.setBackground(meowtu.flatui.FlatTheme.BG_PANEL);
        list.setForeground(meowtu.flatui.FlatTheme.TEXT);
        list.setSelectionBackground(meowtu.flatui.FlatTheme.ACCENT_SOFT);
        list.setSelectionForeground(meowtu.flatui.FlatTheme.TEXT);
        list.setFixedCellHeight(62);
        JScrollPane sp = new JScrollPane(list);
        sp.setBorder(BorderFactory.createEmptyBorder());
        add(sp, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(0, 4));
        bottom.setOpaque(false);
        strength = new FlatWidgets.SliderRow("强度", 0, 100, 100, 1);
        strength.slider.addChangeListener(e -> {
            if (syncing) return;
            frame.setFilterStrengthLive(strength.value() / 100.0);
            if (!strength.slider.getValueIsAdjusting()) frame.checkpoint();
        });
        list.addListSelectionListener(e -> {
            if (syncing || e.getValueIsAdjusting()) return;
            Filters.Def d = list.getSelectedValue();
            if (d != null) frame.setFilter(d.id, strength.value() / 100.0);
        });
        bottom.add(strength, BorderLayout.NORTH);
        noneBtn.addActionListener(e -> frame.clearFilter());
        paramBtn.addActionListener(e -> openParamDialog());
        JPanel paramWrap = new JPanel(new BorderLayout(0, 2));
        paramWrap.setOpaque(false);
        currentLabel.setForeground(meowtu.flatui.FlatTheme.ACCENT);
        currentLabel.setFont(currentLabel.getFont().deriveFont(11f));
        paramWrap.add(currentLabel, BorderLayout.NORTH);
        paramWrap.add(paramBtn, BorderLayout.CENTER);
        bottom.add(paramWrap, BorderLayout.CENTER);
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        row.setOpaque(false);
        row.add(noneBtn);
        JLabel hint = new JLabel("点选即生效，可撤销");
        hint.setForeground(meowtu.flatui.FlatTheme.TEXT_FAINT);
        hint.setFont(hint.getFont().deriveFont(11f));
        row.add(hint);
        bottom.add(row, BorderLayout.SOUTH);
        add(bottom, BorderLayout.SOUTH);
    }

    /** 带参数滤镜对话框：滤镜下拉 + 按 Def 定义表生成滑杆，应用 = 一步可撤销（Editor.setFilterParams）。 */
    private void openParamDialog() {
        if (!frame.hasImage()) { frame.setStatus("先打开一张图片"); return; }
        java.util.List<meowtu.filters.FiltersX.Def> defs = meowtu.filters.FiltersX.all();
        JComboBox<meowtu.filters.FiltersX.Def> box = new JComboBox<>(defs.toArray(new meowtu.filters.FiltersX.Def[0]));
        box.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean sel, boolean f) {
                return super.getListCellRendererComponent(l, v == null ? "" : ((meowtu.filters.FiltersX.Def) v).name, i, sel, f);
            }
        });
        JPanel sliders = new JPanel();
        sliders.setLayout(new BoxLayout(sliders, BoxLayout.Y_AXIS));
        java.util.Map<String, FlatWidgets.SliderRow> rows = new HashMap<>();
        // 回填：当前正是参数滤镜时，打开对话框就停在它上面、滑杆是它现在的数值
        Editor.Layer active = frame.editor().activeLayer();
        if (active != null && meowtu.filters.FiltersX.byId(active.filter) != null) {
            for (int i = 0; i < defs.size(); i++) if (defs.get(i).id.equals(active.filter)) box.setSelectedIndex(i);
        }
        Runnable rebuild = () -> {
            sliders.removeAll();
            rows.clear();
            meowtu.filters.FiltersX.Def d = (meowtu.filters.FiltersX.Def) box.getSelectedItem();
            if (d != null) {
                Editor.Layer a = frame.editor().activeLayer();
                boolean isCurrent = a != null && d.id.equals(a.filter) && a.filterParams != null;
                for (int i = 0; i < d.pKeys.length; i++) {
                    double span = d.pMax[i] - d.pMin[i];
                    double scale = span <= 2 ? 0.01 : (span <= 20 ? 0.1 : 1.0);
                    double cur = isCurrent ? a.filterParams.getOrDefault(d.pKeys[i], d.pDef[i]) : d.pDef[i];
                    FlatWidgets.SliderRow row = new FlatWidgets.SliderRow(
                            PARAM_NAMES.getOrDefault(d.pKeys[i], d.pKeys[i]),
                            (int) Math.round(d.pMin[i] / scale), (int) Math.round(d.pMax[i] / scale),
                            (int) Math.round(cur / scale), scale);
                    rows.put(d.pKeys[i], row);
                    sliders.add(row);
                }
            }
            sliders.revalidate();
            sliders.repaint();
        };
        box.addActionListener(e -> rebuild.run());
        rebuild.run();
        JPanel dlg = new JPanel(new BorderLayout(0, 8));
        dlg.add(box, BorderLayout.NORTH);
        dlg.add(sliders, BorderLayout.CENTER);
        if (JOptionPane.showConfirmDialog(this, dlg, "参数滤镜", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        meowtu.filters.FiltersX.Def d = (meowtu.filters.FiltersX.Def) box.getSelectedItem();
        if (d == null) return;
        java.util.Map<String, Double> params = new HashMap<>();
        for (Map.Entry<String, FlatWidgets.SliderRow> e : rows.entrySet()) params.put(e.getKey(), e.getValue().value());
        frame.setFilterParams(d.id, params);
    }

    /** 把引擎的当前滤镜状态回填到面板：列表选中态（高亮）+ 强度滑杆 + 「无滤镜」按钮态。撤销/重做/切换滤镜后调用。 */
    public void syncFromEngine() {
        syncing = true;
        try {
            String active = frame.activeFilter();
            if (active == null) {
                list.clearSelection();
            } else {
                for (int i = 0; i < model.getSize(); i++) {
                    if (model.getElementAt(i).id.equals(active)) {
                        list.setSelectedIndex(i);
                        list.ensureIndexIsVisible(i);
                        break;
                    }
                }
            }
            strength.setValueSilently(frame.filterStrength() * 100.0);
            noneBtn.putClientProperty("flat.primary", active == null ? Boolean.TRUE : null);
            noneBtn.setEnabled(frame.hasImage() && active != null);
            // 高亮不撒谎：参数滤镜不在左侧列表里，就在按钮上方明说当前是哪一个
            meowtu.filters.FiltersX.Def pd = meowtu.filters.FiltersX.byId(active);
            currentLabel.setText(pd != null ? "当前参数滤镜：" + pd.name + "（强度滑杆同样有效）"
                    : active != null ? "当前滤镜见左侧高亮" : "当前无滤镜");
            paramBtn.putClientProperty("flat.primary", pd != null ? Boolean.TRUE : null);
        } finally {
            syncing = false;
        }
        list.repaint();
        noneBtn.repaint();
    }

    /** 图像变化后重建缩略图（源图引用变化才重建）。 */
    public void refreshThumbs(boolean force) {
        BufferedImage base = frame.baseImage();
        if (base == null) { thumbs.clear(); list.repaint(); return; }
        if (!force && base == thumbSource) return;
        thumbSource = base;
        thumbs.clear();
        BufferedImage small = Img.downscale(base, 144);
        for (Filters.Def d : Filters.all()) {
            BufferedImage t = Filters.apply(d.id, small, 1.0);
            thumbs.put(d.id, new ImageIcon(t));
        }
        list.repaint();
    }

    private class ThumbRenderer extends DefaultListCellRenderer {
    private static final long serialVersionUID = 1L;
        @Override public Component getListCellRendererComponent(JList<?> l, Object value, int index,
                                                                 boolean selected, boolean focus) {
            Filters.Def d = (Filters.Def) value;
            JLabel lab = (JLabel) super.getListCellRendererComponent(l, "  " + d.name, index, selected, focus);
            lab.setIcon(thumbs.get(d.id));
            lab.setIconTextGap(10);
            lab.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
            return lab;
        }
    }
}
