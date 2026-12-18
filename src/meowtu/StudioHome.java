package meowtu;

import meowtu.flatui.FlatTheme;
import javax.swing.*;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.Random;

/** 启动页与离线演示素材。 */
final class StudioHome extends JPanel {
    private static final long serialVersionUID = 1L;
    private final BufferedImage scene = samplePhoto();

    /** 示例图：真实摄影（内嵌），解码失败才回退程序绘制风景。 */
    static BufferedImage samplePhoto() {
        BufferedImage img = SamplePhoto.load();
        return img != null ? img : landscape();
    }

    StudioHome(Runnable open, Runnable project, Runnable sample, Runnable landscape) {
        super(new GridBagLayout());
        setBackground(FlatTheme.CANVAS);
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setOpaque(false);
        card.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
        card.add(label("MeowTu   /   喵图", 32, FlatTheme.TEXT));
        card.add(Box.createVerticalStrut(8));
        card.add(label("图像编辑工作台", 15, FlatTheme.TEXT_DIM));
        card.add(Box.createVerticalStrut(36));
        card.add(action("打开图片     Ctrl + O", open, true));
        card.add(Box.createVerticalStrut(10));
        card.add(action("继续编辑工程", project, false));
        card.add(Box.createVerticalStrut(10));
        card.add(Box.createVerticalStrut(16));
        card.add(label("调色演示    /    F8 查看前后对比", 13, FlatTheme.ACCENT));
        card.add(Box.createVerticalStrut(10));
        card.add(action("橘猫     ·     青橙色调", sample, false));
        card.add(Box.createVerticalStrut(8));
        card.add(action("暮色湖畔     ·     黑金色调", landscape, false));
        JPanel art = new JPanel(new BorderLayout(0, 14));
        art.setOpaque(false);
        art.setBorder(BorderFactory.createEmptyBorder(30, 48, 30, 24));
        art.add(new JComponent() {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D p = (Graphics2D) g.create();
                p.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                p.clip(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 24, 24));
                p.drawImage(scene, 0, 0, getWidth(), getHeight(), null);
                p.dispose();
            }
        });
        art.add(label("橘猫     /     " + scene.getWidth() + " × " + scene.getHeight() + "     ·     " + SamplePhoto.CREDIT, 13, FlatTheme.TEXT_DIM), BorderLayout.SOUTH);
        add(card);
        add(art);
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent e) {
                int w = Math.min(460, Math.min(getWidth() - 400, (getHeight() - 140) * 2 / 3));
                art.setVisible(w >= 250);
                art.setPreferredSize(new Dimension(w + 72, w * 3 / 2 + 92));
                revalidate();
            }
        });
    }

    private static JLabel label(String title, int size, Color color) {
        JLabel l = new JLabel(title);
        l.setFont(l.getFont().deriveFont(size > 20 ? Font.BOLD : Font.PLAIN, (float) size));
        l.setForeground(color);
        return l;
    }

    private static JButton action(String title, Runnable run, boolean primary) {
        JButton b = new JButton(title);
        b.putClientProperty("flat.primary", primary);
        b.setPreferredSize(new Dimension(230, 42));
        b.setMaximumSize(b.getPreferredSize());
        b.addActionListener(e -> run.run());
        return b;
    }

    // 分层山脊、湖面倒影与松林，使用固定种子使示例可复现。
    static BufferedImage landscape() {
        BufferedImage img = new BufferedImage(1440, 960, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        Random r = new Random(72);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setPaint(new LinearGradientPaint(0, 0, 0, 610, new float[]{0, .4f, .72f, 1},
                new Color[]{new Color(0x283567), new Color(0xA37FB4), new Color(0xFF987F), new Color(0xFFE799)}));
        g.fillRect(0, 0, 1440, 960);
        for (int i = 0; i < 200; i++) {
            g.setColor(new Color(255, 245, 220, r.nextInt(180)));
            g.fillOval(r.nextInt(1440), r.nextInt(275), 2, 2);
        }
        g.setPaint(new RadialGradientPaint(930, 380, 300, new float[]{0,1},
                new Color[]{new Color(255,206,135,210),new Color(255,166,112,0)}));
        g.fillRect(630,80,600,600);
        g.setColor(new Color(0xFFF5C6));
        g.fillOval(842, 292, 176, 176);
        int[] colors = {0xAB647F, 0x774E78, 0x503C68, 0x2B3058, 0x192448};
        for (int j = 0; j < colors.length; j++) {
            g.setColor(new Color(colors[j]));
            double noise = 0;
            for (int x = 0; x < 1440; x++) {
                noise = .96 * noise + r.nextDouble() * 6 - 3;
                double dist = Math.abs(x - 900 + 90 * Math.sin(j * 2.1));
                int y = (int) (455 + j * 45 - dist * (.29 - .021 * j) + noise
                        + 44 * Math.sin(x * .009 + j * 2) + 13 * Math.cos(x * .033 + j));
                if (j >= 3) y -= r.nextInt(16);
                if (y < 610) g.fillRect(x, y, 1, 610 - y);
            }
        }
        for (int y = 610; y < 960; y++) {
            int d = y - 610;
            int dx = (int) (r.nextGaussian() * (3 + d * .1));
            int sy = 609 - d + r.nextInt(9) - 8;
            g.drawImage(img, 0, y, 1440, y + 1, 0, sy, 1440, sy + 1, null);
            g.drawImage(img, dx, y, 1440 + dx, y + 1, 0, sy, 1440, sy + 1, null);
            g.setColor(new Color(34, 47, 95, 30 + d / 3));
            g.fillRect(0, y, 1440, 1);
            if (r.nextBoolean()) {
                g.setColor(new Color(255, 218, 145, r.nextInt(190)));
                g.fillRect(900 + (int) (r.nextGaussian() * (18 + d * .19)), y, 10 + r.nextInt(90), 2);
            }
        }
        g.setColor(new Color(0x101931));
        for (int x = 0; x < 1440; x += 5) {
            int y = (int) (705 + Math.min(x, 1440 - x + 230) * .54 + 10 * Math.sin(x * .023));
            g.fillRect(x, y, 6, 960 - y);
            if (y > 980 || r.nextInt(4) != 0) continue;
            int h = (int) ((1000 - y) * (.12 + r.nextDouble() * 1.23));
            for (int i = 0; i < h; i += 2) {
                int width = (int) (i * (.04 + r.nextDouble() * .14));
                g.fillPolygon(new int[]{x-width,x,x+width}, new int[]{y-h+i+5,y-h+i-10,y-h+i+5},3);
            }
        }
        g.dispose();
        return img;
    }
}
