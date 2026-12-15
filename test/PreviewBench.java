import meowtu.Editor;
import meowtu.core.Img;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Random;

/** 比较同一张 1200 万像素图连续改变亮度时的预览时间与输出。 */
public class PreviewBench {
    public static void main(String[] args) {
        int[] pixels = new Random(42).ints(4000 * 3000).map(x -> x | 0xff000000).toArray();
        Editor editor = new Editor();
        editor.setFreshImage(Img.fromPixels(4000, 3000, pixels));
        long[] times = new long[25];
        int hash = 0;
        for (int i = -8; i < times.length; i++) {
            editor.params().brightness = i + 10;
            long start = System.nanoTime();
            BufferedImage result = editor.renderView();
            long elapsed = System.nanoTime() - start;
            if (i >= 0) times[i] = elapsed;
            hash = 31 * hash + Arrays.hashCode(Img.pixels(result));
        }
        Arrays.sort(times);
        System.out.printf("median %.2f ms, hash %08x%n", times[12] / 1e6, hash);
    }
}
