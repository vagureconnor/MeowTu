package meowtu;

import java.awt.*;
import java.awt.font.FontRenderContext;
import java.awt.geom.Rectangle2D;

/** 画布上的一个文字对象：以图像坐标定位，可拖动，导出时栅格化。 */
public class TextObject {
    public String text;
    public String fontName;
    public int size;
    public boolean bold;
    public boolean italic;
    public Color color;
    public boolean outline;
    public double x, y; // 左上角（图像坐标）

    public TextObject(String text, double x, double y) {
        this.text = text;
        this.fontName = Font.SANS_SERIF;
        this.size = 48;
        this.bold = false;
        this.italic = false;
        this.color = Color.WHITE;
        this.outline = true;
        this.x = x; this.y = y;
    }

    /** 深拷贝（状态快照用）。 */
    public TextObject copy() {
        TextObject t = new TextObject(text, x, y);
        t.fontName = fontName;
        t.size = size;
        t.bold = bold;
        t.italic = italic;
        t.color = color;
        t.outline = outline;
        return t;
    }

    public Font font() {
        int style = (bold ? Font.BOLD : 0) | (italic ? Font.ITALIC : 0);
        return new Font(fontName, style, size);
    }

    /** 多行拆分（\n 分行，空行保留行高）。 */
    public String[] lines() {
        return (text == null ? "" : text).split("\n", -1);
    }

    /** 包围盒（图像坐标，左上角与 render 的左上角一致，多行取最宽行×总行高）。 */
    public Rectangle2D bounds(Graphics2D g) {
        Font f = font();
        FontMetrics fm = g.getFontMetrics(f);
        double w = 0;
        for (String line : lines()) w = Math.max(w, fm.stringWidth(line.isEmpty() ? " " : line));
        double h = fm.getHeight() * Math.max(1, lines().length);
        return new Rectangle2D.Double(x, y, Math.max(w, size * 0.5), h);
    }

    public void render(Graphics2D g) {
        if (text == null || text.isEmpty()) return;
        Font f = font();
        g.setFont(f);
        FontMetrics fm = g.getFontMetrics(f);
        float bx = (float) x;
        float d = Math.max(1f, size / 18f);
        String[] ls = lines();
        for (int i = 0; i < ls.length; i++) {
            if (ls[i].isEmpty()) continue;
            float by = (float) (y + fm.getAscent() + i * fm.getHeight());
            if (outline) {
                g.setColor(new Color(0, 0, 0, 160));
                g.drawString(ls[i], bx - d, by);
                g.drawString(ls[i], bx + d, by);
                g.drawString(ls[i], bx, by - d);
                g.drawString(ls[i], bx, by + d);
            }
            g.setColor(color);
            g.drawString(ls[i], bx, by);
        }
    }
}
