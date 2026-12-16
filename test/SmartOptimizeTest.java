import meowtu.core.*;
import java.awt.image.BufferedImage;
import java.util.Random;

/** 智能优化因图而异实测：同一场景做暗/亮/偏黄/偏蓝/灰雾/过艳/正常七种状态，
 *  调整量必须方向正确、数值各不相同、正常图几乎不动、连点不叠加。 */
public class SmartOptimizeTest {
    static int fails = 0;
    static void check(String name, boolean ok, String info) {
        System.out.println((ok ? "PASS " : "FAIL ") + name + "  " + info);
        if (!ok) fails++;
    }
    // 合成场景：天空渐变+草地+灰建筑+彩色块，带噪声，色调中性、曝光正常
    static BufferedImage scene() {
        int w = 640, h = 420;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Random rnd = new Random(7);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int r, g, b;
            if (y < h * 0.45) { int t = 90 + y * 160 / (h * 45 / 100); r = t - 30; g = t; b = t + 45; }
            else if (x > w * 0.62 && y < h * 0.8) { int t = 105 + (x % 40); r = g = b = t; }
            else { r = 70; g = 130 + (y % 30); b = 60; }
            if (x > 60 && x < 150 && y > 200 && y < 290) { r = 190; g = 70; b = 60; }
            if (x > 200 && x < 290 && y > 200 && y < 290) { r = 60; g = 90; b = 190; }
            if (y > h * 0.88) { r = 34; g = 38; b = 34; }              // 暗部
            if (x > 380 && x < 560 && y > 30 && y < 90) { r = 238; g = 240; b = 242; } // 白云
            int n = rnd.nextInt(17) - 8;
            img.setRGB(x, y, 0xFF000000 | clamp(r + n) << 16 | clamp(g + n) << 8 | clamp(b + n));
        }
        return img;
    }
    static int clamp(int v) { return Math.max(0, Math.min(255, v)); }
    interface Fn { int[] apply(int r, int g, int b); }
    static BufferedImage map(BufferedImage src, Fn f) {
        int w = src.getWidth(), h = src.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int p = src.getRGB(x, y);
            int[] c = f.apply((p >> 16) & 255, (p >> 8) & 255, p & 255);
            out.setRGB(x, y, 0xFF000000 | clamp(c[0]) << 16 | clamp(c[1]) << 8 | clamp(c[2]));
        }
        return out;
    }
    static String fmt(double[] d) {
        return String.format("曝光%+.2f 对比%+.0f 色温%+.0f 色调%+.0f 饱和%+.0f 自然%+.0f 高光%+.0f 阴影%+.0f 白%+.0f 黑%+.0f 清晰%+.0f",
            d[0], d[2], d[3], d[4], d[5], d[6], d[7], d[8], d[9], d[10], d[11]);
    }
    static double meanLum(BufferedImage img) {
        long sum = 0; int n = 0;
        for (int y = 0; y < img.getHeight(); y += 3) for (int x = 0; x < img.getWidth(); x += 3) {
            int p = img.getRGB(x, y);
            sum += Math.round(0.2126 * ((p >> 16) & 255) + 0.7152 * ((p >> 8) & 255) + 0.0722 * (p & 255)); n++;
        }
        return sum / (double) n / 255;
    }
    public static void main(String[] a) {
        BufferedImage base = scene();
        BufferedImage dark = map(base, (r, g, b) -> new int[]{r * 42 / 100, g * 42 / 100, b * 42 / 100});
        BufferedImage darker = map(base, (r, g, b) -> new int[]{r * 22 / 100, g * 22 / 100, b * 22 / 100});
        BufferedImage bright = map(base, (r, g, b) -> new int[]{r + (255 - r) * 55 / 100, g + (255 - g) * 55 / 100, b + (255 - b) * 55 / 100});
        BufferedImage yellow = map(base, (r, g, b) -> new int[]{r * 118 / 100, g * 105 / 100, b * 62 / 100});
        BufferedImage blue = map(base, (r, g, b) -> new int[]{r * 68 / 100, g * 92 / 100, b * 125 / 100});
        BufferedImage fog = map(base, (r, g, b) -> new int[]{95 + r * 45 / 100, 95 + g * 45 / 100, 95 + b * 45 / 100});
        BufferedImage vivid = map(base, (r, g, b) -> {
            int m = (r + g + b) / 3;
            return new int[]{m + (r - m) * 19 / 10, m + (g - m) * 19 / 10, m + (b - m) * 19 / 10};
        });
        String[] names = {"正常", "暗", "更暗", "过亮", "偏黄", "偏蓝", "灰雾", "过艳"};
        BufferedImage[] imgs = {base, dark, darker, bright, yellow, blue, fog, vivid};
        double[][] d = new double[imgs.length][];
        for (int i = 0; i < imgs.length; i++) {
            d[i] = AdvAdjust.smartOptimize(imgs[i]);
            System.out.printf("%-4s %s%n", names[i], fmt(d[i]));
        }
        check("暗图提曝光", d[1][0] > 0.35, "曝光=" + d[1][0]);
        check("更暗提得更多", d[2][0] > d[1][0] + 0.15, d[1][0] + " -> " + d[2][0]);
        check("过亮压曝光", d[3][0] < -0.25, "曝光=" + d[3][0]);
        check("正常图曝光几乎不动", Math.abs(d[0][0]) < 0.18, "曝光=" + d[0][0]);
        check("偏黄降色温", d[4][3] < -6, "色温=" + d[4][3]);
        check("偏蓝升色温", d[5][3] > 6, "色温=" + d[5][3]);
        check("灰雾加对比", d[6][2] > 14, "对比=" + d[6][2]);
        check("灰雾压黑场", d[6][10] > 5, "黑=" + d[6][10]);
        check("灰雾补饱和", d[6][6] > 4 || d[6][5] > 3, "自然=" + d[6][6] + " 饱和=" + d[6][5]);
        check("过艳降饱和", d[7][5] < -3, "饱和=" + d[7][5]);
        check("暗图提阴影多于正常图", d[1][8] > d[0][8] + 4, d[0][8] + " -> " + d[1][8]);
        // 每张图的调整向量互不相同（不是同一组数）
        boolean allDiff = true;
        for (int i = 0; i < d.length; i++) for (int j = i + 1; j < d.length; j++) {
            double dist = 0; for (int k = 0; k < 13; k++) dist += Math.abs(d[i][k] - d[j][k]);
            if (dist < 3) allDiff = false;
        }
        check("八张图调整量各不相同", allDiff, "");
        // 连点不叠加：目标值语义，第二次直接停手
        AdjustParams p = new AdjustParams();
        boolean first = AdvAdjust.applySmartOptimize(p, dark);
        double ev = p.exposure, con = p.contrast;
        boolean second = AdvAdjust.applySmartOptimize(p, dark);
        check("连点不叠加", first && !second && p.exposure == ev && p.contrast == con,
            "first=" + first + " second=" + second);
        // 实际渲染效果：调完后平均亮度应更接近 0.46 且不爆（高光溢出不暴增）
        for (int i = 1; i <= 3; i++) {
            AdjustParams pp = new AdjustParams();
            AdvAdjust.applySmartOptimize(pp, imgs[i]);
            BufferedImage rendered = LutEngine.apply(imgs[i], pp);
            double before = meanLum(imgs[i]), after = meanLum(rendered);
            System.out.printf("%s 渲染亮度 %.3f -> %.3f%n", names[i], before, after);
            check(names[i] + "渲染后更接近目标亮度",
                Math.abs(after - 0.46) < Math.abs(before - 0.46) && after > 0.20 && after < 0.68,
                before + " -> " + after);
        }
        System.out.println(fails == 0 ? "ALL PASS" : fails + " FAIL");
        if (fails > 0) System.exit(1);
    }
}
