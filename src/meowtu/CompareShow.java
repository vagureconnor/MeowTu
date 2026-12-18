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
    private final String note;
    private final JButton play = new JButton("暂停");
    private final Timer timer = new Timer(25, e -> advance());
    private double phase = Math.PI / 2;
    private long last;
    private int seconds = 8;
    private final Rectangle bounds = new Rectangle();

    CompareShow(BufferedImage before, BufferedImage after) { this(before, after, null); }

    CompareShow(BufferedImage before, BufferedImage after, String note) {
        this.before = before;
        this.after = after;
        this.note = note;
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
        bar.add(new JLabel(note == null ? "原图    /    编辑后" : note));
        bar.add(play);
        JButton speed = new JButton("8 秒 / 轮");
        speed.setFocusable(false);
        speed.addActionListener(e -> {
            seconds = seconds == 8 ? 12 : seconds == 12 ? 4 : 8;
            speed.setText(seconds + " 秒 / 轮");
        });
        bar.add(speed);
        JButton save = new JButton("保存对比图");
        save.addActionListener(e -> export());
        save.setFocusable(false);
        bar.add(save);
        if (owner.getWidth() > 1100 && note == null) bar.add(new JLabel("拖动画面分割线   ·   空格暂停或继续"));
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
        int h = Math.max(before.getHeight(), after.getHeight());
        int bw = Math.max(96, before.getWidth()), aw = Math.max(96, after.getWidth());
        BufferedImage out = new BufferedImage(bw + aw + 48, h + 72, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setColor(FlatTheme.CANVAS);
        g.fillRect(0, 0, out.getWidth(), out.getHeight());
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setFont(getFont().deriveFont(Font.BOLD, (float)Math.max(1, Math.min(20, bw/4))));
        g.setColor(FlatTheme.TEXT_DIM);
        g.drawString("原图", 16, 36);
        g.setColor(FlatTheme.ACCENT);
        g.drawString("编辑后", bw+32, 36);
        g.drawImage(before,16+(bw-before.getWidth())/2,56+(h-before.getHeight())/2,null);
        g.drawImage(after,bw+32+(aw-after.getWidth())/2,56+(h-after.getHeight())/2,null);
        g.dispose();
        return out;
    }

    private void export() {
        boolean resume = timer.isRunning();
        if (resume) toggle();
        try {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle("保存并排对比图");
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
        phase += (now - last) * 2 * Math.PI / (seconds * 1e9);
        last = now;
        repaint();
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        // 两图各自等比适配同一画框（尺寸不同时也不失效、不拉伸变形）
        double scale = Math.min((getWidth()-32.0)/Math.max(before.getWidth(), after.getWidth()),
                (getHeight()-32.0)/Math.max(before.getHeight(), after.getHeight()));
        int w = Math.max(1,(int)(Math.max(before.getWidth(), after.getWidth())*scale));
        int h = Math.max(1,(int)(Math.max(before.getHeight(), after.getHeight())*scale));
        int x = (getWidth()-w)/2, y = (getHeight()-h)/2;
        bounds.setBounds(x,y,w,h);
        int split = x + (int)Math.round(w * (.5 + .5*Math.cos(phase)));
        Graphics2D left = (Graphics2D) g.create();
        left.clipRect(x,y,split-x,h);
        drawContain(left, before, x, y, w, h);
        left.dispose();
        Graphics2D right = (Graphics2D) g.create();
        right.clipRect(split,y,x+w-split,h);
        drawContain(right, after, x, y, w, h);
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

    private static void drawContain(Graphics2D g, BufferedImage img, int x, int y, int w, int h) {
        double sc = Math.min((double) w / img.getWidth(), (double) h / img.getHeight());
        int dw = Math.max(1, (int) Math.round(img.getWidth() * sc));
        int dh = Math.max(1, (int) Math.round(img.getHeight() * sc));
        g.drawImage(img, x + (w - dw) / 2, y + (h - dh) / 2, dw, dh, null);
    }

    private void tag(Graphics2D g,String text,int x,int y) {
        g.setColor(new Color(12,16,24,195));
        g.fillRoundRect(x,y,70,30,12,12);
        g.setColor(Color.WHITE);
        g.drawString(text,x+35-g.getFontMetrics().stringWidth(text)/2,y+20);
    }
}
