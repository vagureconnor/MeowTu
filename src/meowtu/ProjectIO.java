package meowtu;

import meowtu.core.AdjustParams;
import meowtu.core.AdvAdjust;
import meowtu.core.Curves;
import meowtu.core.Img;
import meowtu.core.Formats;
import meowtu.core.Json;
import meowtu.core.Lut;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.StandardCopyOption;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工程文件（.meowtu）与修图配方（.meowtu-recipe）：与网页版 engine.js 的
 * exportProject/importProject/exportRecipe/applyRecipe 同一 JSON 格式、同一字段构成——
 * 网页版存的工程 Java 能开、反之亦然。图层像素/蒙版以 PNG dataURL 内嵌（无损）。
 * 格式本体自研（与网页版一致）：{format:"meowtu-project", version:1, docW, docH, activeIdx, texts, layers[], preview}。
 */
public final class ProjectIO {
    private ProjectIO() {}

    public static final String PROJECT_FORMAT = "meowtu-project";
    public static final String RECIPE_FORMAT = "meowtu-recipe";
    public static final int VERSION = 1;

    private static final String[] PARAM_KEYS = {"exposure", "brightness", "contrast", "temperature", "tint",
            "saturation", "vibrance", "highlights", "shadows", "whites", "blacks", "clarity", "sharpen"};
    private static final String[] CURVE_KEYS = {"rgb", "r", "g", "b"};

    static String readFile(Path file, int mb) throws IOException {
        int limit = mb * 1024 * 1024;
        if (Files.size(file) > limit) throw new IOException("文件超过 " + mb + " MiB");
        try (var input = Files.newInputStream(file)) {
            byte[] bytes = input.readNBytes(limit + 1);
            if (bytes.length > limit) throw new IOException("文件超过 " + mb + " MiB");
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    static void writeFile(Path selected, String json, int mb) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > mb * 1024 * 1024) throw new IOException("文件超过 " + mb + " MiB");
        Path target = selected.toAbsolutePath();
        Path temp = Files.createTempFile(target.getParent(), ".meowtu-", ".tmp");
        try {
            Files.write(temp, bytes);
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    // ---------- 导出 ----------
    public static String exportProject(Editor ed) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("format", PROJECT_FORMAT);
        root.put("version", (double) VERSION);
        java.awt.Dimension d = ed.getSize();
        validateSize(d.width,d.height);
        long total = (long) d.width * d.height * ed.layers().stream()
                .mapToLong(layer -> (layer.canvas != null ? 1 : 0) + (layer.mask != null ? 1 : 0)).sum();
        if (ed.original() != null && ed.layers().stream().noneMatch(layer -> layer.canvas == ed.original()))
            total += (long) ed.original().getWidth() * ed.original().getHeight();
        if (total > 96_000_000 || ed.layerCount() > 128)
            throw new IllegalArgumentException("工程图层数或总像素数超限");
        root.put("docW", (double) d.width);
        root.put("docH", (double) d.height);
        root.put("activeIdx", (double) ed.activeIndex());
        root.put("texts", textsToJson(ed.texts()));
        List<Object> ls = new ArrayList<>();
        for (Editor.Layer l : ed.layers()) ls.add(layerToJson(l, true));
        root.put("layers", ls);
        if (ed.original() != null) {
            int index = -1;
            for (int i=0; i<ed.layerCount(); i++) {
                if (ed.layerAt(i).canvas == ed.original()) { index = i; break; }
            }
            if (index >= 0) root.put("originalIndex", index);
            else root.put("original", pngDataUrl(ed.original()));
        }
        BufferedImage flat = ed.bakeCurrent();
        if (flat != null) root.put("preview", pngDataUrl(Img.downscale(flat, 320)));
        return Json.write(root);
    }

    public static String exportRecipe(Editor ed) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("format", RECIPE_FORMAT);
        root.put("version", (double) VERSION);
        List<Object> ls = new ArrayList<>();
        for (Editor.Layer l : ed.layers()) ls.add(layerToJson(l, false));
        root.put("layers", ls);
        return Json.write(root);
    }

    private static Map<String, Object> layerToJson(Editor.Layer l, boolean withPixels) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", l.id);
        m.put("name", l.name);
        m.put("kind", l.kind);
        m.put("visible", l.visible);
        m.put("opacity", l.opacity);
        m.put("blendMode", l.blendMode);
        m.put("maskEnabled", l.maskEnabled);
        m.put("params", paramsToJson(l.params));
        m.put("curves", curvesToJson(l.curves));
        m.put("filter", l.filter);
        m.put("filterParams", doublesToJson(l.filterParams));
        m.put("filterStrength", l.filterStrength);
        m.put("adj", l.adj == null ? null : AdvAdjust.toMap(l.adj));
        m.put("style", l.style);
        m.put("lut", lutToJson(l.lut));
        if (withPixels) {
            m.put("image", l.canvas == null ? null : pngDataUrl(l.canvas));
        }
        m.put("mask", l.mask == null ? null : pngDataUrl(l.mask));
        return m;
    }

    // ---------- 导入 ----------
    private static void validateSize(int w,int h) {
        try { Formats.checkSize(w,h); }
        catch (IOException error) { throw new IllegalArgumentException(error.getMessage(),error); }
    }

    private static int exactInteger(Object value, String field) {
        double number = num(value, Double.NaN);
        if (!Double.isFinite(number) || number != (int) number)
            throw new IllegalArgumentException(field + "无效");
        return (int) number;
    }

    record Project(List<Editor.Layer> layers, int active, List<TextObject> texts, BufferedImage original) {
        void apply(Editor editor) { editor.replaceDocument(layers, active, texts, original); }
    }

    public static void importProject(Editor ed, String json) {
        readProject(json).apply(ed);
    }

    static Project readProject(String json) {
        Map<String, Object> root = readHeader(json, PROJECT_FORMAT);
        List<?> values = readLayers(root);
        int width = exactInteger(root.get("docW"), "宽度");
        int height = exactInteger(root.get("docH"), "高度");
        validateSize(width,height);
        long pixels = 0;
        var keys = new java.util.HashSet<String>();
        for (Object value : values) {
            Map<String, Object> layer = readLayer(value);
            String id = layerId(layer.get("id"));
            if (id != null && !keys.add(id)) throw new IllegalArgumentException("重复的图层标识");
            Object data = layer.get("image");
            if ("pixel".equals(layer.get("kind")) && data == null) throw new IllegalArgumentException("像素层缺少图像");
            for (String field : List.of("image","mask")) {
                if (layer.get(field) == null) continue;
                var size = pngSize(layer.get(field));
                if (size.width != width || size.height != height)
                    throw new IllegalArgumentException("图层或蒙版尺寸与工程不一致");
                pixels += (long) width * height;
            }
        }
        if (root.get("original") != null) {
            var size = pngSize(root.get("original"));
            pixels += (long) size.width * size.height;
        }
        if (pixels > 96_000_000) throw new IllegalArgumentException("工程图像总像素数超限");
        int active = root.get("activeIdx") != null ? exactInteger(root.get("activeIdx"), "活动图层") : values.size() - 1;
        if (active < 0 || active >= values.size()) throw new IllegalArgumentException("活动图层索引无效");
        int index = root.get("originalIndex") != null ? exactInteger(root.get("originalIndex"), "原图索引") : -1;
        if (root.get("originalIndex") != null &&
            (index < 0 || index >= values.size() || !"pixel".equals(readLayer(values.get(index)).get("kind"))))
            throw new IllegalArgumentException("原图索引无效");
        List<Editor.Layer> layers = new ArrayList<>();
        for (Object value : values) layers.add(layerFromJson(readLayer(value),true));
        if (layers.stream().noneMatch(layer -> layer.canvas != null))
            throw new IllegalArgumentException("工程缺少像素图层");
        List<TextObject> texts = textsFromJson(root.get("texts"));
        BufferedImage original = index >= 0 ? layers.get(index).canvas
                : root.get("original") instanceof String data ? fromDataUrl(data) : null;
        if (original == null) {
            Editor imported = new Editor();
            imported.replaceDocument(layers, active, texts, null);
            original = imported.original();
        }
        return new Project(layers, active, texts, original);
    }

    record Recipe(List<Editor.Layer> states, List<Boolean> hasMask) {
        int apply(Editor ed) {
            if (states.isEmpty()) return 0;
            ed.pushHistorySnapshot("套用配方");
            for (int i = 0; i < states.size(); i++) {
                Editor.Layer src = states.get(i), dst = ed.layerAt(i);
                dst.visible = src.visible;
                dst.opacity = src.opacity;
                dst.blendMode = src.blendMode;
                dst.params.setFrom(src.params);
                for (int ch = 0; ch < 4; ch++) dst.curves.setPoints(ch, src.curves.points(ch));
                dst.filter = src.filter;
                dst.filterParams = src.filterParams;
                dst.filterStrength = src.filterStrength;
                dst.adj = src.adj;
                dst.lut = src.lut;
                if (!dst.kind.equals("adj")) dst.style = src.style;
                if (hasMask.get(i)) {
                    dst.mask = src.mask;
                    dst.maskEnabled = src.maskEnabled;
                }
            }
            return states.size();
        }
    }

    public static int applyRecipe(Editor ed, String json) {
        return readRecipe(json, ed.layerCount(), ed.getSize()).apply(ed);
    }

    static Recipe readRecipe(String json, int layerCount, java.awt.Dimension size) {
        List<?> values = readLayers(readHeader(json, RECIPE_FORMAT));
        long pixels = 0;
        long resized = 0;
        for (int i=0; i<values.size(); i++) {
            var layer = readLayer(values.get(i));
            if (layer.get("mask") != null) {
                var mask = pngSize(layer.get("mask"));
                pixels += (long) mask.width * mask.height;
                if (i < layerCount) resized += (long) size.width * size.height;
            }
        }
        if (Math.max(pixels,resized) > 96_000_000) throw new IllegalArgumentException("配方蒙版总像素数超限");
        int count = Math.min(layerCount, values.size());
        List<Editor.Layer> states = new ArrayList<>();
        List<Boolean> hasMask = new ArrayList<>();
        for (int i=0; i<count; i++) {
            var layer = readLayer(values.get(i));
            Editor.Layer state = layerFromJson(layer, false);
            if (layer.get("mask") instanceof String data) {
                BufferedImage mask = fromDataUrl(data);
                state.mask = mask.getWidth() == size.width && mask.getHeight() == size.height ? mask
                        : Img.resize(mask, size.width, size.height);
            }
            states.add(state);
            hasMask.add(layer.containsKey("mask"));
        }
        return new Recipe(states,hasMask);
    }

    private static Map<String, Object> readHeader(String json, String expectedFormat) {
        Object parsed = Json.parse(json);
        if (!(parsed instanceof Map<?,?>)) throw new IllegalArgumentException("喵图文件已损坏");
        var root = castMap(parsed);
        if (!expectedFormat.equals(root.get("format"))) throw new IllegalArgumentException("喵图文件类型不匹配");
        if (num(root.get("version"), -1) != VERSION)
            throw new IllegalArgumentException("不支持的文件版本：" + root.get("version"));
        return root;
    }

    private static List<?> readLayers(Map<String, Object> root) {
        if (!(root.get("layers") instanceof List<?> list) || list.isEmpty() || list.size() > 128)
            throw new IllegalArgumentException("图层数量无效");
        return list;
    }

    private static Map<String, Object> readLayer(Object value) {
        if (!(value instanceof Map<?,?>)) throw new IllegalArgumentException("无效的图层");
        Map<String, Object> layer = castMap(value);
        if (!(layer.get("params") instanceof Map<?,?>) || !(layer.get("curves") instanceof Map<?,?>) ||
            !(layer.get("kind") == null || List.of("pixel","adj").contains(layer.get("kind"))))
            throw new IllegalArgumentException("图层参数无效");
        double opacity = num(layer.get("opacity"), layer.get("opacity") == null ? 1 : -1);
        if (!Double.isFinite(opacity) || opacity < 0 || opacity > 1)
            throw new IllegalArgumentException("图层不透明度必须在 0 到 1 之间");
        return layer;
    }

    private static String layerId(Object id) {
        if (id instanceof String key) return key;
        if (id instanceof Number) return "W" + exactInteger(id,"图层标识");
        if (id != null) throw new IllegalArgumentException("图层标识无效");
        return null;
    }

    private static java.awt.Dimension pngSize(Object data) {
        String prefix = "data:image/png;base64,";
        if (!(data instanceof String url) || !url.startsWith(prefix) || url.length() < prefix.length()+32)
            throw new IllegalArgumentException("只允许内嵌 PNG");
        byte[] bytes = Base64.getDecoder().decode(url.substring(prefix.length(),prefix.length()+32));
        var buf = java.nio.ByteBuffer.wrap(bytes);
        if (buf.getLong() != 0x89504e470d0a1a0aL || buf.getInt() != 13 || buf.getInt() != 0x49484452)
            throw new IllegalArgumentException("PNG 文件头无效");
        int w = buf.getInt(), h = buf.getInt();
        validateSize(w,h);
        return new java.awt.Dimension(w,h);
    }

    private static Editor.Layer layerFromJson(Map<String, Object> lm, boolean withPixels) {
        String kind = str(lm.get("kind"), "pixel");
        if (!kind.equals("pixel") && !kind.equals("adj")) throw new IllegalArgumentException("工程文件已损坏，无法打开");
        Editor.Layer l = new Editor.Layer();
        l.id = layerId(lm.get("id"));
        l.name = str(lm.get("name"), "图层");
        l.kind = kind;
        l.visible = lm.get("visible") == null || Boolean.TRUE.equals(lm.get("visible"));
        l.opacity = num(lm.get("opacity"), 1);
        l.blendMode = str(lm.get("blendMode"), "normal");
        l.maskEnabled = lm.get("maskEnabled") == null || Boolean.TRUE.equals(lm.get("maskEnabled"));
        if (!(lm.get("params") instanceof Map) || !(lm.get("curves") instanceof Map))
            throw new IllegalArgumentException("工程文件已损坏，无法打开");
        paramsFromJson(l.params, castMap(lm.get("params")));
        curvesFromJson(l.curves, castMap(lm.get("curves")));
        l.filter = str(lm.get("filter"), null);
        l.filterParams = doublesFromJson(lm.get("filterParams"));
        l.filterStrength = Math.max(0, Math.min(1, num(lm.get("filterStrength"), 1)));
        Object adj = lm.get("adj");
        l.adj = adj instanceof Map ? AdvAdjust.fromMap(castMap(adj)) : null;
        Object style = lm.get("style");
        l.style = style instanceof Map ? Editor.deepCopyMap(castMap(style)) : null;
        l.lut = lutFromJson(lm.get("lut"));
        if (withPixels) {
            if (kind.equals("pixel")) {
                if (!(lm.get("image") instanceof String)) throw new IllegalArgumentException("工程文件已损坏，无法打开");
                l.canvas = fromDataUrl((String) lm.get("image"));
            }
            if (lm.get("mask") instanceof String) l.mask = fromDataUrl((String) lm.get("mask"));
        }
        return l;
    }

    // ---------- 字段互转 ----------
    static Map<String, Object> paramsToJson(AdjustParams p) {
        double[] v = {p.exposure, p.brightness, p.contrast, p.temperature, p.tint, p.saturation, p.vibrance,
                p.highlights, p.shadows, p.whites, p.blacks, p.clarity, p.sharpen};
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < PARAM_KEYS.length; i++) m.put(PARAM_KEYS[i], v[i]);
        return m;
    }

    static void paramsFromJson(AdjustParams p, Map<String, Object> m) {
        double[] v = new double[PARAM_KEYS.length];
        for (int i = 0; i < PARAM_KEYS.length; i++) v[i] = num(m.get(PARAM_KEYS[i]), 0);
        p.exposure = v[0]; p.brightness = v[1]; p.contrast = v[2]; p.temperature = v[3]; p.tint = v[4];
        p.saturation = v[5]; p.vibrance = v[6]; p.highlights = v[7]; p.shadows = v[8]; p.whites = v[9];
        p.blacks = v[10]; p.clarity = v[11]; p.sharpen = v[12];
    }

    static Map<String, Object> curvesToJson(Curves c) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int ch = 0; ch < 4; ch++) {
            List<Object> pts = new ArrayList<>();
            for (Point pt : c.points(ch)) {
                List<Object> pair = new ArrayList<>();
                pair.add((double) pt.x);
                pair.add((double) pt.y);
                pts.add(pair);
            }
            m.put(CURVE_KEYS[ch], pts);
        }
        return m;
    }

    static void curvesFromJson(Curves c, Map<String, Object> m) {
        for (int ch = 0; ch < 4; ch++) {
            Object o = m.get(CURVE_KEYS[ch]);
            if (!(o instanceof List)) continue;
            List<Point> pts = new ArrayList<>();
            for (Object po : (List<?>) o) {
                if (po instanceof List && ((List<?>) po).size() >= 2) {
                    List<?> pair = (List<?>) po;
                    pts.add(new Point((int) Math.round(num(pair.get(0), 0)), (int) Math.round(num(pair.get(1), 0))));
                } else if (po instanceof Map) { // 容忍 {x,y} 形式
                    Map<?, ?> pm = (Map<?, ?>) po;
                    pts.add(new Point((int) Math.round(num(pm.get("x"), 0)), (int) Math.round(num(pm.get("y"), 0))));
                }
            }
            if (pts.size() >= 2) c.setPoints(ch, pts);
        }
    }

    static Map<String, Object> doublesToJson(Map<String, Double> in) {
        if (in == null) return null;
        Map<String, Object> m = new LinkedHashMap<>();
        for (Map.Entry<String, Double> e : in.entrySet()) m.put(e.getKey(), e.getValue());
        return m;
    }

    static Map<String, Double> doublesFromJson(Object o) {
        if (!(o instanceof Map)) return null;
        Map<String, Double> m = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : ((Map<?, ?>) o).entrySet()) {
            if (e.getKey() instanceof String && e.getValue() instanceof Number)
                m.put((String) e.getKey(), ((Number) e.getValue()).doubleValue());
        }
        return m;
    }

    static Map<String, Object> lutToJson(Lut.State s) {
        if (s == null) return null;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.id);
        m.put("strength", s.strength);
        if (s.cube != null) m.put("cube", s.cube);
        if (s.name != null) m.put("name", s.name);
        return m;
    }

    static Lut.State lutFromJson(Object o) {
        if (!(o instanceof Map)) return null;
        Map<?, ?> m = (Map<?, ?>) o;
        Lut.State s = new Lut.State();
        s.id = str(m.get("id"), null);
        s.strength = num(m.get("strength"), 100);
        s.cube = str(m.get("cube"), null);
        s.name = str(m.get("name"), null);
        return s.id == null ? null : s;
    }

    static List<Object> textsToJson(List<TextObject> texts) {
        List<Object> out = new ArrayList<>();
        for (TextObject t : texts) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("text", t.text);
            m.put("x", t.x);
            m.put("y", t.y);
            m.put("size", (double) t.size);
            m.put("bold", t.bold);
            m.put("italic", t.italic);
            m.put("font", t.fontName);
            m.put("color", String.format("#%02x%02x%02x", t.color.getRed(), t.color.getGreen(), t.color.getBlue()));
            m.put("outline", t.outline);
            out.add(m);
        }
        return out;
    }

    static List<TextObject> textsFromJson(Object o) {
        List<TextObject> out = new ArrayList<>();
        if (!(o instanceof List)) return out;
        for (Object e : (List<?>) o) {
            if (!(e instanceof Map)) continue;
            Map<?, ?> m = (Map<?, ?>) e;
            TextObject t = new TextObject(str(m.get("text"), ""), num(m.get("x"), 0), num(m.get("y"), 0));
            t.size = (int) Math.round(num(m.get("size"), 48));
            t.bold = Boolean.TRUE.equals(m.get("bold"));
            t.italic = Boolean.TRUE.equals(m.get("italic"));
            t.fontName = str(m.get("font"), t.fontName);
            String col = str(m.get("color"), null);
            if (col != null) {
                try { t.color = Color.decode(col); } catch (RuntimeException ignored) { }
            }
            t.outline = m.get("outline") == null || Boolean.TRUE.equals(m.get("outline"));
            out.add(t);
        }
        return out;
    }

    // ---------- PNG dataURL ----------
    static String pngDataUrl(BufferedImage img) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ImageIO.write(img, "png", bos);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(bos.toByteArray());
        } catch (java.io.IOException e) {
            throw new RuntimeException("PNG 编码失败", e);
        }
    }

    static BufferedImage fromDataUrl(String s) {
        try {
            pngSize(s);
            String b64 = s.substring(s.indexOf(',') + 1);
            byte[] bytes = Base64.getDecoder().decode(b64);
            try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
                return Formats.readImage(input, "png");
            }
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException("工程文件已损坏，无法打开");
        }
    }

    // ---------- 小工具 ----------
    @SuppressWarnings("unchecked")
    static Map<String, Object> castMap(Object o) { return (Map<String, Object>) o; }

    static double num(Object o, double def) { return o instanceof Number ? ((Number) o).doubleValue() : def; }
    static String str(Object o, String def) { return o instanceof String ? (String) o : def; }
}
