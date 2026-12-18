package meowtu.core;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;

/** 图像文件读写：ImageIO 格式 + 手写 PPM/PGM；导出支持缩放与 JPEG 质量。 */
public final class Formats {
    private Formats() {}

    public static final String[] SAVE_FORMATS = {"png", "jpg", "bmp", "gif", "tiff", "ppm", "pgm"};

    public static String extension(File f) {
        String n = f.getName();
        int i = n.lastIndexOf('.');
        return i < 0 ? "" : n.substring(i + 1).toLowerCase(Locale.ROOT);
    }

    /** 打开图片：先嗅探 PNM 魔数，其余交给 ImageIO；结果统一为 ARGB 拷贝。 */
    public static BufferedImage load(File f) throws IOException {
        byte[] head = new byte[16];
        try (FileInputStream in = new FileInputStream(f)) {
            int n = in.read(head);
            if (n >= 2 && PpmCodec.isPnm(head)) return PpmCodec.read(f);
        }
        try (var input = ImageIO.createImageInputStream(f)) {
            return readImage(input);
        }
    }

    public static void checkSize(long width, long height) throws IOException {
        if (width < 1 || height < 1 || width > 16384 || height > 16384 || width * height > 32_000_000)
            throw new IOException("图片最长边不得超过 16384，且最多 3200 万像素");
    }

    public static BufferedImage readImage(javax.imageio.stream.ImageInputStream input) throws IOException {
        return readImage(input, null);
    }

    public static BufferedImage readImage(javax.imageio.stream.ImageInputStream input, String expectedFormat) throws IOException {
        if (input == null) throw new IOException("无法读取图片");
        var readers = ImageIO.getImageReaders(input);
        if (!readers.hasNext()) throw new IOException("无法识别的图片格式");
        var reader = readers.next();
        try {
            if (expectedFormat != null && !expectedFormat.equalsIgnoreCase(reader.getFormatName()))
                throw new IOException("不支持的图像编码");
            reader.setInput(input, true, true);
            checkSize(reader.getWidth(0), reader.getHeight(0));
            return Img.copy(reader.read(0));
        } finally {
            reader.dispose();
        }
    }

    /**
     * 保存/导出。
     * @param format png/jpg/bmp/gif/tiff/ppm/pgm
     * @param quality JPEG 质量 0..1（仅 jpg 用，其余忽略）
     * @param scalePercent 导出缩放百分比 1..400
     */
    public static void save(File f, BufferedImage img, String format, float quality, int scalePercent) throws IOException {
        long width = Math.max(1L, (long) img.getWidth() * scalePercent / 100);
        long height = Math.max(1L, (long) img.getHeight() * scalePercent / 100);
        checkSize(width, height);
        BufferedImage out = img;
        if (scalePercent != 100) {
            int w = Math.max(1, img.getWidth() * scalePercent / 100);
            int h = Math.max(1, img.getHeight() * scalePercent / 100);
            out = Img.resize(img, w, h);
        }
        switch (normalizeFormat(format)) {
            case "ppm" -> PpmCodec.writePpm(f, out);
            case "pgm" -> PpmCodec.writePgm(f, out);
            case "jpg" -> writeJpeg(f, flattenForJpeg(out), quality);
            case "gif" -> { if (!ImageIO.write(toGif(out), "gif", f)) throw new IOException("当前环境不支持写出 gif"); }
            case "png", "bmp", "tiff" -> {
                BufferedImage toWrite = format.equalsIgnoreCase("bmp") ? flattenOnWhite(out) : out;
                if (!ImageIO.write(toWrite, normalizeFormat(format), f)) throw new IOException("当前环境不支持写出 " + format);
            }
            default -> throw new IOException("不支持的格式：" + format + "（支持 PNG/JPG/BMP/GIF/TIFF/PPM/PGM）");
        }
    }

    /** JPEG 无 alpha：透明处合成白底。 */
    private static BufferedImage flattenForJpeg(BufferedImage img) {
        return flattenOnWhite(img);
    }

    private static BufferedImage flattenOnWhite(BufferedImage img) {
        BufferedImage out = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = out.createGraphics();
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, out.getWidth(), out.getHeight());
        g.drawImage(img, 0, 0, null);
        g.dispose();
        return out;
    }

    private static void writeJpeg(File file, BufferedImage img, float quality) throws IOException {
        try (ImageOutputStream output = ImageIO.createImageOutputStream(file)) {
            writeJpeg(output, img, quality);
        }
    }

    private static void writeJpeg(ImageOutputStream output, BufferedImage img, float quality) throws IOException {
        Iterator<ImageWriter> it = ImageIO.getImageWritersByFormatName("jpg");
        if (!it.hasNext()) throw new IOException("无 JPEG 写出器");
        ImageWriter writer = it.next();
        try {
            writer.setOutput(output);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(Math.max(0.05f, Math.min(1f, quality)));
            writer.write(null, new IIOImage(img, null, null), param);
        } finally {
            writer.dispose();
        }
    }

    public static long encodedSize(BufferedImage img, String format, float quality) throws IOException {
        var bytes = new java.io.ByteArrayOutputStream();
        if ("jpg".equals(format)) {
            try (var output = new javax.imageio.stream.MemoryCacheImageOutputStream(bytes)) {
                writeJpeg(output, flattenForJpeg(img), quality);
            }
        } else if (!ImageIO.write(img, format, bytes)) {
            throw new IOException("当前环境不支持写出 " + format);
        }
        return bytes.size();
    }

    /** 扩展名归一：jpeg->jpg、tif->tiff，其余小写原样。 */
    public static String normalizeFormat(String format) {
        String f = format == null ? "" : format.toLowerCase(Locale.ROOT);
        return switch (f) { case "jpeg" -> "jpg"; case "tif" -> "tiff"; default -> f; };
    }

    /** GIF 索引图：alpha<128 的像素走透明索引（不再压白），其余量化到 216 色网页安全色。 */
    static BufferedImage toGif(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        byte[] r = new byte[256], g = new byte[256], b = new byte[256];
        // 索引 0 = 透明；1..216 = 6x6x6 安全色
        int idx = 1;
        for (int ri = 0; ri < 6; ri++) for (int gi = 0; gi < 6; gi++) for (int bi = 0; bi < 6; bi++) {
            r[idx] = (byte) (ri * 51); g[idx] = (byte) (gi * 51); b[idx] = (byte) (bi * 51); idx++;
        }
        java.awt.image.IndexColorModel cm = new java.awt.image.IndexColorModel(8, 256, r, g, b, 0);
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_INDEXED, cm);
        int[] px = Img.pixels(img);
        byte[] data = new byte[w * h];
        for (int i = 0; i < px.length; i++) {
            int c = px[i];
            if ((c >>> 24) < 128) { data[i] = 0; continue; }
            int ri = Math.round(((c >> 16) & 0xFF) / 51f), gi = Math.round(((c >> 8) & 0xFF) / 51f), bi = Math.round((c & 0xFF) / 51f);
            data[i] = (byte) (1 + ri * 36 + gi * 6 + bi);
        }
        out.getRaster().setDataElements(0, 0, w, h, data);
        return out;
    }

    /** 文件选择器用的扩展名过滤描述（webp 无解码器，不宣称支持）。 */
    public static boolean isImageFile(File f) {
        String e = extension(f);
        return switch (e) {
            case "png", "jpg", "jpeg", "bmp", "gif", "tiff", "tif", "ppm", "pgm" -> true;
            default -> false;
        };
    }
}
