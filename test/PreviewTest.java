package meowtu;

import meowtu.core.Blend;
import meowtu.core.Img;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Random;

public class PreviewTest {
    static void equal(BufferedImage a, BufferedImage b) {
        if (!Arrays.equals(Img.pixels(a), Img.pixels(b))) throw new AssertionError("pixel mismatch");
    }

    public static void main(String[] args) {
        Random random = new Random(45);
        int[] src = random.ints(100000).toArray(), dst = random.ints(src.length).toArray();
        for (int i = 0; i < src.length; i++) {
            if (i % 2 == 0) dst[i] &= 0xffffff;
            if (i % 3 == 0) src[i] |= 0xff000000;
        }
        int[] reference = dst.clone();
        byte[] mask = new byte[src.length];
        Arrays.fill(mask, (byte)255);
        Blend.compositeInto(reference, src, "normal", 1, mask);
        Blend.compositeInto(dst, src, "normal", 1, null);
        if (!Arrays.equals(reference, dst)) throw new AssertionError("alpha");

        BufferedImage image = Img.fromPixels(500, 200, src);
        BufferedImage sub = image.getSubimage(13, 11, 250, 100);
        int[] pixels = Img.pixels(sub);
        if (!Arrays.equals(pixels, image.getRGB(13, 11, 250, 100, null, 0, 250))) throw new AssertionError("stride");
        pixels[0] ^= 1;
        if (pixels[0] == sub.getRGB(0,0)) throw new AssertionError("alias");

        Editor editor = new Editor();
        BufferedImage scene = StudioHome.landscape();
        editor.setFreshImage(scene);
        var previous = editor.previewTask();
        BufferedImage original = editor.renderView();
        editor.params().brightness = 35;
        equal(previous.get(), original);
        BufferedImage edited = editor.renderView();
        if (Arrays.equals(Img.pixels(original), Img.pixels(edited))) throw new AssertionError("stale");
        editor.checkpointAdjust();
        editor.undo();
        equal(original, editor.renderView());
        editor.setFreshImage(new BufferedImage(1440, 960, BufferedImage.TYPE_INT_ARGB));
        if (editor.renderView().getRGB(5,5) != 0) throw new AssertionError("cache");
        BufferedImage sheet = new CompareShow(original, edited).comparisonSheet();
        equal(original, sheet.getSubimage(16, 56, original.getWidth(), original.getHeight()));
        equal(edited, sheet.getSubimage(32+original.getWidth(), 56, edited.getWidth(), edited.getHeight()));
        BufferedImage strip = new BufferedImage(2400, 1, BufferedImage.TYPE_INT_RGB);
        BufferedImage tall = new BufferedImage(1, 2400, BufferedImage.TYPE_INT_RGB);
        BufferedImage mixed = new CompareShow(strip, tall).comparisonSheet();
        if (mixed.getWidth() != 2544 || mixed.getHeight() != 2472) throw new AssertionError("sheet bounds");
        System.out.println("PREVIEW_TEST_PASS");
    }
}
