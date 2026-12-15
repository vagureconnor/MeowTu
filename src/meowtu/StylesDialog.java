package meowtu;

import meowtu.core.Blend;
import meowtu.core.LayerStyles;
import meowtu.flatui.FlatWidgets;

import javax.swing.*;
import java.awt.*;
import java.util.Map;

/**
 * 图层样式对话框：9 种效果（斜面/描边/内阴影/内发光/光泽/颜色叠加/渐变叠加/外发光/投影）
 * 数据驱动生成参数控件，实时预览；确定记一步撤销，取消还原打开前状态。
 */
final class StylesDialog {
    private StylesDialog() {}

    static void show(MainFrame frame, Editor editor) {
        Editor.Layer layer = editor.activeLayer();
        if (layer == null) { frame.setStatus("先打开一张图片"); return; }
        Object snapshot = editor.captureSnapshot();
        LayerStyles.StyleState state = LayerStyles.StyleState.fromMap(layer.style);

        JDialog dlg = new JDialog(frame, "图层样式 · " + layer.name, true);
        dlg.setLayout(new BorderLayout(8, 8));

        DefaultListModel<String> model = new DefaultListModel<>();
        for (LayerStyles.EffectDef d : LayerStyles.DEFS) model.addElement(d.name);
        JList<String> list = new JList<>(model);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer((l, v, i, sel, foc) -> {
            LayerStyles.EffectDef d = LayerStyles.DEFS.get(i);
            JCheckBox cb = new JCheckBox(v, state.byId(d.id).on);
            cb.setOpaque(true);
            cb.setBackground(sel ? meowtu.flatui.FlatTheme.ACCENT_SOFT : meowtu.flatui.FlatTheme.BG_PANEL);
            cb.setForeground(meowtu.flatui.FlatTheme.TEXT);
            return cb;
        });
        list.setPreferredSize(new Dimension(150, 320));
        dlg.add(new JScrollPane(list), BorderLayout.WEST);

        JPanel params = new JPanel();
        params.setLayout(new BoxLayout(params, BoxLayout.Y_AXIS));
        params.setOpaque(false);
        JScrollPane paramScroll = new JScrollPane(params);
        paramScroll.setPreferredSize(new Dimension(380, 340));
        dlg.add(paramScroll, BorderLayout.CENTER);

        Runnable applyLive = () -> {
            editor.setStyleLive(state.isActive() ? state.toMap() : null);
            frame.refreshView();
            list.repaint();
        };

        Runnable rebuild = () -> {
            params.removeAll();
            int sel = Math.max(0, list.getSelectedIndex());
            LayerStyles.EffectDef def = LayerStyles.DEFS.get(sel);
            LayerStyles.Effect fx = state.byId(def.id);
            JCheckBox on = new JCheckBox("启用「" + def.name + "」", fx.on);
            on.setOpaque(false);
            on.addActionListener(e -> { fx.on = on.isSelected(); applyLive.run(); });
            params.add(on);
            for (LayerStyles.ParamDef p : def.params) {
                switch (p.type) {
                    case "range" -> {
                        double cur = ((Number) fx.get(p.k)).doubleValue();
                        double span = p.max - p.min;
                        double scale = span <= 2 ? 0.01 : 1;
                        FlatWidgets.SliderRow row = new FlatWidgets.SliderRow(p.label,
                                (int) Math.round(p.min / scale), (int) Math.round(p.max / scale),
                                (int) Math.round(cur / scale), scale);
                        row.slider.addChangeListener(e -> { fx.set(p.k, row.value()); fx.on = true; on.setSelected(true); applyLive.run(); });
                        params.add(row);
                    }
                    case "color" -> {
                        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
                        row.setOpaque(false);
                        JButton b = new JButton(p.label + " " + fx.get(p.k));
                        b.addActionListener(e -> {
                            Color c = JColorChooser.showDialog(dlg, p.label, decode(String.valueOf(fx.get(p.k))));
                            if (c != null) {
                                fx.set(p.k, String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue()));
                                fx.on = true; on.setSelected(true);
                                b.setText(p.label + " " + fx.get(p.k));
                                applyLive.run();
                            }
                        });
                        row.add(b);
                        params.add(row);
                    }
                    case "select" -> {
                        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
                        row.setOpaque(false);
                        row.add(new JLabel(p.label));
                        String[] labels = new String[p.opts.length];
                        int curIdx = 0;
                        for (int i = 0; i < p.opts.length; i++) {
                            labels[i] = p.opts[i][1];
                            if (p.opts[i][0].equals(String.valueOf(fx.get(p.k)))) curIdx = i;
                        }
                        JComboBox<String> box = new JComboBox<>(labels);
                        box.setSelectedIndex(curIdx);
                        box.addActionListener(e -> { fx.set(p.k, p.opts[box.getSelectedIndex()][0]); fx.on = true; on.setSelected(true); applyLive.run(); });
                        row.add(box);
                        params.add(row);
                    }
                    case "blend" -> {
                        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
                        row.setOpaque(false);
                        row.add(new JLabel(p.label));
                        JComboBox<String> box = new JComboBox<>(Blend.MODES);
                        box.setSelectedItem(String.valueOf(fx.get(p.k)));
                        box.addActionListener(e -> { fx.set(p.k, box.getSelectedItem()); fx.on = true; on.setSelected(true); applyLive.run(); });
                        row.add(box);
                        params.add(row);
                    }
                    case "check" -> {
                        JCheckBox cb = new JCheckBox(p.label, Boolean.TRUE.equals(fx.get(p.k)));
                        cb.setOpaque(false);
                        cb.addActionListener(e -> { fx.set(p.k, cb.isSelected()); fx.on = true; on.setSelected(true); applyLive.run(); });
                        params.add(cb);
                    }
                    default -> { }
                }
            }
            params.revalidate();
            params.repaint();
        };
        list.addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) rebuild.run(); });
        list.setSelectedIndex(7); // 默认停在投影，最常用
        rebuild.run();

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
        JButton clear = new JButton("清除全部样式");
        clear.addActionListener(e -> {
            for (LayerStyles.EffectDef d : LayerStyles.DEFS) state.byId(d.id).on = false;
            applyLive.run();
            rebuild.run();
        });
        JButton cancel = new JButton("取消");
        JButton ok = new JButton("确定");
        ok.putClientProperty("flat.primary", Boolean.TRUE);
        boolean[] confirmed = {false};
        cancel.addActionListener(e -> dlg.dispose());
        ok.addActionListener(e -> { confirmed[0] = true; dlg.dispose(); });
        bottom.add(clear);
        bottom.add(cancel);
        bottom.add(ok);
        dlg.add(bottom, BorderLayout.SOUTH);

        dlg.pack();
        dlg.setLocationRelativeTo(frame);
        dlg.setVisible(true); // 模态：画布在后面实时预览
        if (confirmed[0]) {
            editor.commitSnapshot(snapshot, "图层样式");
            frame.afterLayerChange();
            frame.setStatus("图层样式已应用（可撤销）");
        } else {
            editor.restoreSnapshot(snapshot);
            frame.afterLayerChange();
            frame.setStatus("已取消样式修改");
        }
    }

    private static Color decode(String hex) {
        try { return Color.decode(hex); } catch (RuntimeException e) { return Color.BLACK; }
    }
}
