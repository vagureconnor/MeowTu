package meowtu;

import meowtu.flatui.FlatTheme;
import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;

/** 独立演示窗口，只读两张预览图，不改变工具、缩放或撤销历史。 */
final class CompareShow extends JPanel {
    private static final long serialVersionUID = 1L;
    private final BufferedImage before, after;
    private final JButton play = new JButton("暂停");
    private final Timer timer = new Timer(25, e -> advance());
    private double phase = Math.PI / 2;
    private long last;
    private final Rectangle bounds = new Rectangle();

    CompareShow(BufferedImage before, BufferedImage after) {
        this.before = before;
        this.after = after;
        setBackground(FlatTheme.CANVAS);
        MouseAdapter mouse = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { mouseDragged(e); }
            @Override public void mouseDragged(MouseEvent e) {
                if (bounds.width <= 0) return;
                if (timer.isRunning()) toggle();
                double t = (e.getX() - bounds.x) / (double) bounds.width;
                phase = Math.acos(Math.max(-1, Math.min(1, 2*t-1)));
                repaint();
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    void present(JFrame owner) {
        JDialog dialog = new JDialog(owner, "喵图  /  前后对比", true);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        dialog.add(this);
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 10));
        play.addActionListener(e -> toggle());
        JButton close = new JButton("退出  Esc");
        close.addActionListener(e -> dialog.dispose());
        bar.add(new JLabel("原图    /    编辑后"));
        bar.add(play);
        JButton save = new JButton("保存对比图");
        save.addActionListener(e -> export());
        save.setFocusable(false);
        bar.add(save);
        if (owner.getWidth() > 740) bar.add(new JLabel("拖动画面分割线   ·   空格暂停或继续"));
        bar.add(close);
        dialog.add(bar, BorderLayout.SOUTH);
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
                KeyStroke.getKeyStroke("ESCAPE"), WHEN_IN_FOCUSED_WINDOW);
        dialog.getRootPane().registerKeyboardAction(e -> toggle(),
                KeyStroke.getKeyStroke("SPACE"), WHEN_IN_FOCUSED_WINDOW);
        play.setFocusable(false);
        close.setFocusable(false);
        dialog.setBounds(owner.getBounds());
        last = System.nanoTime();
        timer.start();
        try { dialog.setVisible(true); }
        finally { timer.stop(); }
    }

    /** 保存两幅完整预览，独立于当前分割线的位置。 */
    BufferedImage comparisonSheet() {
        int w = before.getWidth(), h = before.getHeight();
        BufferedImage out = new BufferedImage(2*w + 48, h + 72, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setColor(FlatTheme.CANVAS);
        g.fillRect(0, 0, out.getWidth(), out.getHeight());
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(getFont().deriveFont(Font.BOLD, (float)Math.max(1, Math.min(20, w/4))));
        g.setColor(FlatTheme.TEXT_DIM);
        g.drawString("原图", 16, 36);
        g.setColor(FlatTheme.ACCENT);
        g.drawString("编辑后", w+32, 36);
        g.drawImage(before,16,56,null);
        g.drawImage(after,w+32,56,null);
        g.dispose();
        return out;
    }

    private void export() {
        boolean resume = timer.isRunning();
        if (resume) toggle();
        try {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle("保存并排对比图（预览分辨率）");
            chooser.setSelectedFile(new java.io.File("喵图对比.png"));
            if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
            java.io.File file = chooser.getSelectedFile();
            if (!"png".equals(meowtu.core.Formats.extension(file))) file = new java.io.File(file + ".png");
            if (file.exists() && JOptionPane.showConfirmDialog(this, "覆盖已有文件？",
                    "保存对比图", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
            meowtu.core.Formats.save(file, comparisonSheet(), "png", 1f, 100);
        } catch (java.io.IOException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "保存失败", JOptionPane.ERROR_MESSAGE);
        } finally {
            if (resume) toggle();
        }
    }

    private void toggle() {
        if (timer.isRunning()) timer.stop();
        else { last = System.nanoTime(); timer.start(); }
        play.setText(timer.isRunning() ? "暂停" : "继续");
    }

    private void advance() {
        long now = System.nanoTime();
        phase += (now - last) * Math.PI / 4e9;
        last = now;
        repaint();
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        double scale = Math.min((getWidth()-32.0)/after.getWidth(), (getHeight()-32.0)/after.getHeight());
        int w = Math.max(1,(int)(after.getWidth()*scale)), h = Math.max(1,(int)(after.getHeight()*scale));
        int x = (getWidth()-w)/2, y = (getHeight()-h)/2;
        bounds.setBounds(x,y,w,h);
        int split = x + (int)Math.round(w * (.5 + .5*Math.cos(phase)));
        Graphics2D left = (Graphics2D) g.create();
        left.clipRect(x,y,split-x,h);
        left.drawImage(before,x,y,w,h,null);
        left.dispose();
        Graphics2D right = (Graphics2D) g.create();
        right.clipRect(split,y,x+w-split,h);
        right.drawImage(after,x,y,w,h,null);
        right.dispose();
        g.setColor(Color.WHITE);
        g.fillRect(split-1,y,2,h);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.fillOval(split-14,y+h/2-14,28,28);
        g.setColor(FlatTheme.BG);
        for (int i : new int[]{-1,1}) {
            g.drawLine(split+8*i,y+h/2,split+4*i,y+h/2-4);
            g.drawLine(split+8*i,y+h/2,split+4*i,y+h/2+4);
        }
        if (split-x > 90) tag(g,"原图",x+14,y+14);
        if (x+w-split > 90) tag(g,"编辑后",x+w-84,y+14);
        g.dispose();
    }

    private void tag(Graphics2D g,String text,int x,int y) {
        g.setColor(new Color(12,16,24,195));
        g.fillRoundRect(x,y,70,30,12,12);
        g.setColor(Color.WHITE);
        g.drawString(text,x+35-g.getFontMetrics().stringWidth(text)/2,y+20);
    }
}
