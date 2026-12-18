package meowtu;

import meowtu.core.AdjustParams;
import meowtu.core.AdvAdjust;
import meowtu.core.Blend;
import meowtu.core.Curves;
import meowtu.core.Img;
import meowtu.core.Lut;
import meowtu.core.LutEngine;
import meowtu.filters.Filters;
import meowtu.filters.FiltersX;

import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 编辑引擎（与网页版 engine.js 同构）：图层文档模型——layers 自下而上，每层持有自己的
 * 像素 + 调节参数/曲线/滤镜/高级调整/LUT/样式/蒙版状态，合成时逐层过管线再按 27 种混合模式叠加。
 * 管线顺序与网页版 runPipeline 一致：调节逐像素段 → 曲线 → 清晰度/锐化空间段 → 高级调整 → LUT → 滤镜。
 * 调整层无像素：把管线（不含滤镜段）作用于其下已合成结果再按不透明度 blend back（译自 PhotoCraft）。
 * 历史栈存完整文档快照：撤销/重做连图层结构与各层状态一起恢复。
 * 约定：BufferedImage 一经设定不再原地修改（所有算子都返回新图），故快照可共享像素引用；
 * 参数/曲线/文字/滤镜参数是可变状态，快照时深拷贝。
 * 旧单图 API（params()/setFilter()/commitImage() 等）保留为「活动层门面」，语义与旧版一致。
 */
public class Editor {
    public static final int HISTORY_MAX = 20;
    private static final int PREVIEW_MAX_SIDE = 1100;

    /** 一个图层（字段与网页版图层对象同构）。 */
    public static final class Layer {
        public String id;
        public String name;
        public String kind = "pixel";          // "pixel" | "adj"
        public BufferedImage canvas;           // kind=pixel 时的像素（文档尺寸）；adj 层为 null
        public boolean visible = true;
        public double opacity = 1.0;
        public String blendMode = "normal";
        public final AdjustParams params = new AdjustParams();
        public final Curves curves = new Curves();
        public String filter;                  // 当前滤镜 id（状态式：不烘焙、不叠加）
        public Map<String, Double> filterParams; // 带参数滤镜的参数（FiltersX）
        public double filterStrength = 1.0;    // 旧 18 滤镜的强度（状态的一部分）
        public AdvAdjust.State adj;            // 高级调整状态（null = 未启用）
        public Lut.State lut;                  // LUT 状态（null = 无）
        public Map<String, Object> style;      // 图层样式（styles.js 的 style 对象 JSON 模型，null = 无样式）
        public BufferedImage mask;             // 灰度蒙版（文档尺寸，null = 无蒙版）
        public boolean maskEnabled = true;

        public Layer copy() {
            Layer l = new Layer();
            l.id = id; l.name = name; l.kind = kind; l.canvas = canvas;
            l.visible = visible; l.opacity = opacity; l.blendMode = blendMode;
            l.params.setFrom(params);
            for (int ch = 0; ch < 4; ch++) {
                List<Point> pts = new ArrayList<>();
                for (Point p : curves.points(ch)) pts.add(new Point(p));
                l.curves.setPoints(ch, pts);
            }
            l.filter = filter;
            l.filterParams = filterParams == null ? null : new LinkedHashMap<>(filterParams);
            l.filterStrength = filterStrength;
            l.adj = adj == null ? null : adj.copy();
            l.lut = lut == null ? null : lut.copy();
            l.style = style == null ? null : deepCopyMap(style);
            l.mask = mask; l.maskEnabled = maskEnabled;
            return l;
        }

        /** 该层是否有任何待生效编辑（管线非恒等）。 */
        public boolean editsActive() {
            return !params.isIdentity() || !curves.isIdentity() || filter != null
                    || (adj != null && !adj.isIdentity()) || (lut != null && Lut.isActive(lut));
        }
    }

    static Map<String, Object> deepCopyMap(Map<String, Object> m) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : m.entrySet()) out.put(e.getKey(), deepCopyVal(e.getValue()));
        return out;
    }

    @SuppressWarnings("unchecked")
    static Object deepCopyVal(Object v) {
        if (v instanceof Map) return deepCopyMap((Map<String, Object>) v);
        if (v instanceof List) {
            List<Object> out = new ArrayList<>();
            for (Object o : (List<Object>) v) out.add(deepCopyVal(o));
            return out;
        }
        return v;
    }

    /** 完整文档快照。 */
    private static final class State {
        final List<Layer> layers;
        final int activeIdx;
        final List<TextObject> texts;
        final BufferedImage original;
        final String label; // 到达这一状态的操作名（历史面板显示）
        State(List<Layer> layers, int activeIdx, List<TextObject> texts, String label, BufferedImage original) {
            this.original = original;
            this.layers = layers; this.activeIdx = activeIdx; this.texts = texts;
            this.label = label == null ? "编辑" : label;
        }
    }

    private final List<Layer> layers = new ArrayList<>();
    private int activeIdx = -1;
    private BufferedImage original;
    public BufferedImage original() { return original; }
    private final List<TextObject> texts = new ArrayList<>();
    private int layerSeq = 0;
    private final Deque<State> undoStack = new ArrayDeque<>();
    private final Deque<State> redoStack = new ArrayDeque<>();
    private State lastSettled;
    private String currentLabel = "打开图片";

    // ---------- 文档/图层访问 ----------
    public boolean hasImage() { return !layers.isEmpty(); }
    public int layerCount() { return layers.size(); }
    public Layer layerAt(int i) { return layers.get(i); }
    public List<Layer> layers() { return layers; }
    public int activeIndex() { return activeIdx; }
    public Layer activeLayer() { return layers.isEmpty() ? null : layers.get(Math.max(0, Math.min(activeIdx, layers.size() - 1))); }
    public java.awt.Dimension getSize() {
        Layer b = bottomPixelLayer();
        return b == null ? new java.awt.Dimension(0, 0) : new java.awt.Dimension(b.canvas.getWidth(), b.canvas.getHeight());
    }

    private Layer bottomPixelLayer() {
        for (Layer l : layers) if (l.canvas != null) return l;
        return null;
    }

    public void setActiveLayer(int i) {
        if (i >= 0 && i < layers.size()) activeIdx = i;
    }

    // ---------- 载入 ----------
    /** 载入新图（打开/示例图）：单图层文档，清历史与全部状态。 */
    public void setFreshImage(BufferedImage img) {
        original = img;
        layers.clear();
        texts.clear();
        undoStack.clear();
        redoStack.clear();
        Layer l = newLayer("背景", "pixel");
        l.canvas = img;
        layers.add(l);
        activeIdx = 0;
        currentLabel = "打开图片";
        settle();
    }

    private Layer newLayer(String name, String kind) {
        Layer l = new Layer();
        l.id = "L" + (++layerSeq);
        l.name = name;
        l.kind = kind;
        return l;
    }

    // ---------- 图层结构操作（离散，均一步可撤销） ----------
    private void beginDiscrete() { beginDiscrete("编辑"); }

    private void beginDiscrete(String label) {
        if (!layers.isEmpty()) pushUndo(snapshotState());
        redoStack.clear();
        currentLabel = label;
    }

    private void endDiscrete() { settle(); }

    private void settle() { lastSettled = snapshotState(); lastSig = activeSig(); }

    /** 在活动层上方新建像素图层（给定像素，须为文档尺寸）。 */
    public Layer addLayer(BufferedImage img, String name) {
        if (layers.isEmpty()) return null;
        beginDiscrete("新建图层");
        Layer l = newLayer(name == null ? "图层 " + (layers.size() + 1) : name, "pixel");
        l.canvas = img;
        layers.add(activeIdx + 1, l);
        activeIdx++;
        endDiscrete();
        return l;
    }

    /** 在活动层上方新建调整图层（无像素，管线作用于其下合成结果）。 */
    public Layer addAdjustmentLayer() {
        if (layers.isEmpty()) return null;
        beginDiscrete("新建调整图层");
        Layer l = newLayer("调整图层 " + (layers.size() + 1), "adj");
        layers.add(activeIdx + 1, l);
        activeIdx++;
        endDiscrete();
        return l;
    }

    public Layer duplicateLayer(int i) {
        if (i < 0 || i >= layers.size()) return null;
        beginDiscrete("复制图层");
        Layer c = layers.get(i).copy();
        c.id = "L" + (++layerSeq);
        c.name = layers.get(i).name + " 副本";
        layers.add(i + 1, c);
        activeIdx = i + 1;
        endDiscrete();
        return c;
    }

    public boolean deleteLayer(int i) {
        if (layers.size() <= 1 || i < 0 || i >= layers.size()) return false;
        beginDiscrete("删除图层");
        layers.remove(i);
        if (activeIdx >= layers.size()) activeIdx = layers.size() - 1;
        endDiscrete();
        return true;
    }

    public boolean moveLayer(int from, int to) {
        if (from < 0 || from >= layers.size() || to < 0 || to >= layers.size() || from == to) return false;
        beginDiscrete("移动图层");
        Layer l = layers.remove(from);
        layers.add(to, l);
        activeIdx = to;
        endDiscrete();
        return true;
    }

    /** 向下合并：把上层连同其管线/混合/蒙版烘焙进下层（所见即所得），结果为像素层。 */
    public boolean mergeDown(int i) {
        if (i <= 0 || i >= layers.size()) return false;
        Layer up = layers.get(i), down = layers.get(i - 1);
        if (down.kind.equals("adj")) return false;
        java.awt.Dimension d = getSize();
        // 隐藏层也要把像素并进去，不能合并时悄悄删掉隐藏层内容
        Layer downC = down.copy(); downC.visible = true;
        Layer upC = up.copy(); upC.visible = true;
        List<Layer> pair = new ArrayList<>();
        pair.add(downC); pair.add(upC);
        BufferedImage merged = compositeStack(pair, d.width, d.height);
        beginDiscrete("向下合并");
        Layer nl = newLayer(down.name, "pixel");
        nl.canvas = merged;
        nl.visible = down.visible || up.visible;
        layers.remove(i);
        layers.set(i - 1, nl);
        activeIdx = i - 1;
        endDiscrete();
        return true;
    }

    /** 拼合全部图层为一层（所见即所得）。 */
    public boolean flatten() {
        if (layers.isEmpty()) return false;
        BufferedImage flat = bakeComposite();
        beginDiscrete("拼合图层");
        Layer nl = newLayer("背景", "pixel");
        nl.canvas = flat;
        layers.clear();
        layers.add(nl);
        activeIdx = 0;
        endDiscrete();
        return true;
    }

    // ---------- 活动层门面（旧单图 API） ----------
    public BufferedImage base() {
        Layer a = activeLayer();
        if (a != null && a.canvas != null) return a.canvas;
        Layer b = bottomPixelLayer();
        return b == null ? null : b.canvas;
    }

    public AdjustParams params() { Layer a = activeLayer(); return a == null ? null : a.params; }
    public Curves curves() { Layer a = activeLayer(); return a == null ? null : a.curves; }
    public List<TextObject> texts() { return texts; }
    public String activeFilter() { Layer a = activeLayer(); return a == null ? null : a.filter; }
    public double filterStrength() { Layer a = activeLayer(); return a == null ? 1.0 : a.filterStrength; }
    public boolean canUndo() { return !undoStack.isEmpty(); }
    public boolean canRedo() { return !redoStack.isEmpty(); }

    // ---------- 管线 ----------
    /** 单层管线（网页版 runPipeline 同序）。includeFilter=false 时跳过滤镜段（调整层口径）。恒返回新图或原图（恒等时）。 */
    public BufferedImage runLayerPipeline(Layer l, BufferedImage src, boolean includeFilter) {
        BufferedImage out = LutEngine.applyPixelStages(src, l.params);
        out = l.curves.apply(out);
        out = LutEngine.applySpatial(out, l.params);
        if (l.adj != null && !l.adj.isIdentity()) out = AdvAdjust.apply(out, l.adj);
        if (l.lut != null && Lut.isActive(l.lut)) out = Lut.apply(out, l.lut);
        if (includeFilter && l.filter != null) {
            if (FiltersX.byId(l.filter) != null) {
                BufferedImage filtered = FiltersX.apply(l.filter, out, l.filterParams);
                out = l.filterStrength >= 1 ? filtered : blendByStrength(out, filtered, l.filterStrength);
            } else out = Filters.apply(l.filter, out, l.filterStrength);
        }
        return out;
    }

    /** 参数滤镜强度：原图与滤镜结果按强度线性混合（强度滑杆对参数滤镜同样有效）。 */
    static BufferedImage blendByStrength(BufferedImage base, BufferedImage filtered, double strength) {
        double k = Math.max(0, Math.min(1, strength));
        if (k <= 0) return base;
        int w = base.getWidth(), h = base.getHeight();
        int[] a = Img.pixels(base), b = Img.pixels(filtered);
        for (int i = 0; i < a.length; i++) {
            int r = (int) Math.round(((a[i] >> 16) & 0xFF) + (((b[i] >> 16) & 0xFF) - ((a[i] >> 16) & 0xFF)) * k);
            int g = (int) Math.round(((a[i] >> 8) & 0xFF) + (((b[i] >> 8) & 0xFF) - ((a[i] >> 8) & 0xFF)) * k);
            int bl = (int) Math.round((a[i] & 0xFF) + ((b[i] & 0xFF) - (a[i] & 0xFF)) * k);
            a[i] = (a[i] & 0xFF000000) | (r << 16) | (g << 8) | bl;
        }
        return Img.fromPixels(w, h, a);
    }

    /** 兼容旧 API：用活动层状态对任意源图跑完整管线。 */
    public BufferedImage renderPipeline(BufferedImage src) {
        Layer a = activeLayer();
        return a == null ? src : runLayerPipeline(a, src, true);
    }

    private static byte[] maskBytes(Layer l, int w, int h) {
        if (l.mask == null || !l.maskEnabled) return null;
        BufferedImage m = l.mask;
        if (m.getWidth() != w || m.getHeight() != h) m = Img.resize(m, w, h);
        int[] px = Img.pixels(m);
        byte[] out = new byte[px.length];
        for (int i = 0; i < px.length; i++) out[i] = (byte) ((px[i] >> 16) & 0xFF);
        return out;
    }

    /** 把一摞图层（自下而上）合成为一张图（不含文字）。样式在 StylesBridge 接入点处理。 */
    public BufferedImage compositeStack(List<Layer> stack, int w, int h) {
        // 新建的 ARGB 图连续存储，直接累积到输出栅格，避免再复制整张图。
        BufferedImage result = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int[] acc = ((java.awt.image.DataBufferInt) result.getRaster().getDataBuffer()).getData();
        for (Layer l : stack) {
            if (!l.visible || l.opacity <= 0) continue;
            if (l.kind.equals("adj")) {
                if (!l.editsActive() && l.style == null) continue;
                BufferedImage backdrop = Img.fromPixels(w, h, acc);
                // 调整层同样吃滤镜段；混合模式/蒙版/样式/不透明度全部参与合成，不再是死控件
                BufferedImage adjusted = runLayerPipeline(l, backdrop, true);
                adjusted = StylesBridge.applyInternal(adjusted, l);
                int[] ext = StylesBridge.externalPaint(l, adjusted, w, h);
                byte[] mask = maskBytes(l, w, h);
                if (ext != null) Blend.compositeInto(acc, ext, "normal", l.opacity, mask);
                Blend.compositeInto(acc, Img.pixels(adjusted), l.blendMode, l.opacity, mask);
                continue;
            }
            if (l.canvas == null) continue;
            BufferedImage srcImg = l.canvas;
            if (srcImg.getWidth() != w || srcImg.getHeight() != h) srcImg = Img.resize(srcImg, w, h);
            BufferedImage rendered = runLayerPipeline(l, srcImg, true);
            rendered = StylesBridge.applyInternal(rendered, l);
            int[] sp = Img.pixels(rendered);
            int[] ext = StylesBridge.externalPaint(l, rendered, w, h);
            if (ext != null) Blend.compositeInto(acc, ext, "normal", l.opacity, null);
            Blend.compositeInto(acc, sp, l.blendMode, l.opacity, maskBytes(l, w, h));
        }
        return result;
    }

    /** 全分辨率拼合（不含文字）。 */
    public BufferedImage bakeComposite() {
        if (layers.isEmpty()) return null;
        java.awt.Dimension d = getSize();
        return compositeStack(layers, d.width, d.height);
    }

    // 像素不可变。限制缓存的缩略图数量，弱键避免延长原图寿命。
    private final Map<BufferedImage, BufferedImage> thumbnails = new java.util.WeakHashMap<>();

    private synchronized BufferedImage thumbnail(BufferedImage src, int w, int h) {
        BufferedImage small = thumbnails.get(src);
        if (small == null || small.getWidth() != w || small.getHeight() != h) {
            small = Img.resize(src, w, h);
            if (thumbnails.size() >= 12) thumbnails.clear();
            thumbnails.put(src, small);
        }
        return small;
    }

    /** 在调用线程冻结参数，返回的任务仅访问快照，可交给后台线程。 */
    java.util.function.Supplier<BufferedImage> previewTask() {
        if (layers.isEmpty()) return () -> null;
        java.awt.Dimension d = getSize();
        double scale = Math.min(1.0, (double) PREVIEW_MAX_SIDE / Math.max(d.width, d.height));
        int w = Math.max(1, (int) Math.round(d.width * scale));
        int h = Math.max(1, (int) Math.round(d.height * scale));
        List<Layer> prev = new ArrayList<>();
        for (Layer l : layers) if (l.visible && l.opacity > 0) prev.add(l.copy());
        return () -> {
            if (scale < 1) for (Layer c : prev) {
                if (c.canvas != null) c.canvas = thumbnail(c.canvas, w, h);
                if (c.mask != null && c.maskEnabled) c.mask = thumbnail(c.mask, w, h);
            }
            return compositeStack(prev, w, h);
        };
    }

    public BufferedImage renderView() { return previewTask().get(); }

    /** 兼容旧 API：当前效果的预览分辨率版本。 */
    public BufferedImage renderPreview() { return renderView(); }

    /** 活动层「已生效」全分辨率图（抠图取输入用）；调整层返回 null。 */
    public BufferedImage renderActiveLayerCanvas() {
        Layer a = activeLayer();
        if (a == null || a.canvas == null) return null;
        return runLayerPipeline(a, a.canvas, true);
    }

    /** 不含活动层调节/曲线/滤镜/高级/LUT 的合成（智能优化算目标值用，避免在已优化效果上叠增量）。 */
    public BufferedImage bakeWithoutActiveAdjustments() {
        if (layers.isEmpty()) return null;
        List<Layer> stack = new ArrayList<>();
        for (int i = 0; i < layers.size(); i++) {
            Layer c = layers.get(i).copy();
            if (i == activeIdx) {
                c.params.reset(); c.curves.reset(); c.filter = null; c.filterParams = null;
                c.adj = null; c.lut = null;
            }
            stack.add(c);
        }
        java.awt.Dimension d = getSize();
        return compositeStack(stack, d.width, d.height);
    }

    /** 当前完整效果：拼合 + 文字（所见即所得）。 */
    public BufferedImage bakeCurrent() {
        BufferedImage out = bakeComposite();
        if (out == null) return null;
        if (!texts.isEmpty()) {
            Graphics2D g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            for (TextObject t : texts) t.render(g);
            g.dispose();
        }
        return out;
    }

    // ---------- 快照 / 检查点 ----------
    Editor copyForFileTask() {
        State state = snapshotState();
        Editor copy = new Editor();
        copy.layers.addAll(state.layers);
        copy.texts.addAll(state.texts);
        copy.activeIdx = state.activeIdx;
        copy.original = state.original;
        return copy;
    }

    private State snapshotState() {
        List<Layer> ls = new ArrayList<>();
        for (Layer l : layers) ls.add(l.copy());
        List<TextObject> ts = new ArrayList<>();
        for (TextObject t : texts) ts.add(t.copy());
        return new State(ls, activeIdx, ts, currentLabel, original);
    }

    private void restoreState(State s) {
        original = s.original;
        layers.clear();
        for (Layer l : s.layers) layers.add(l.copy());
        activeIdx = Math.max(0, Math.min(s.activeIdx, layers.size() - 1));
        texts.clear();
        for (TextObject t : s.texts) texts.add(t.copy());
        currentLabel = s.label;
        lastSettled = snapshotState();
    }

    private void pushUndo(State s) {
        undoStack.push(s);
        var seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<BufferedImage,Boolean>());
        long bytes = 0;
        int kept = 0;
        for (State state : undoStack) {
            if (kept == HISTORY_MAX) break;
            if (state.original != null && seen.add(state.original))
                bytes += 4L * state.original.getWidth() * state.original.getHeight();
            for (Layer layer : state.layers) {
                if (layer.canvas != null && seen.add(layer.canvas))
                    bytes += 4L * layer.canvas.getWidth() * layer.canvas.getHeight();
                if (layer.mask != null && seen.add(layer.mask))
                    bytes += 4L * layer.mask.getWidth() * layer.mask.getHeight();
            }
            if (bytes > 256L * 1024 * 1024 && kept > 0) break;
            kept++;
        }
        while (undoStack.size() > kept) undoStack.removeLast();
    }

    /** 活动层可实时调整字段的签名（参数/曲线/滤镜/LUT/可见性等），供检查点比较。 */
    private String activeSig() {
        Layer a = activeLayer();
        if (a == null) return "";
        StringBuilder sb = new StringBuilder();
        sb.append(activeIdx).append('|').append(layers.size()).append('|');
        AdjustParams p = a.params;
        double[] pv = {p.exposure, p.brightness, p.contrast, p.temperature, p.tint, p.saturation, p.vibrance,
                p.highlights, p.shadows, p.whites, p.blacks, p.clarity, p.sharpen};
        for (double v : pv) sb.append(v).append(',');
        sb.append('|');
        for (int ch = 0; ch < 4; ch++) for (Point pt : a.curves.points(ch)) sb.append(pt.x).append(':').append(pt.y).append(',');
        sb.append('|').append(a.filter).append('|').append(a.filterStrength).append('|').append(a.filterParams);
        sb.append('|').append(a.lut == null ? "" : a.lut.id + "@" + a.lut.strength + "@" + Objects.hashCode(a.lut.cube));
        sb.append('|').append(a.visible).append('|').append(a.opacity).append('|').append(a.blendMode);
        sb.append('|').append(adjSig(a.adj));
        sb.append('|').append(a.style == null ? "" : a.style.toString());
        sb.append('|').append(a.mask == null ? 0 : System.identityHashCode(a.mask)).append(',').append(a.maskEnabled);
        sb.append('|').append(texts.size());
        for (TextObject t : texts) sb.append('|').append(t.text).append(',').append(t.x).append(',').append(t.y)
                .append(',').append(t.size).append(',').append(t.fontName).append(',').append(t.bold)
                .append(',').append(t.italic).append(',').append(t.outline).append(',').append(t.color.getRGB());
        return sb.toString();
    }

    /** 高级调整状态签名（集成时按 AdvAdjust.State 的字段实现，见 AdvAdjust.sig）。 */
    static String adjSig(AdvAdjust.State s) { return s == null ? "" : s.sig(); }

    private String lastSig;

    /**
     * 调节检查点：滑杆松手/曲线拖完时调用。活动层的常驻数值与上个安定状态不同才入栈——
     * 数值本身始终常驻不归零，Ctrl+Z 逐步退回。
     */
    public boolean checkpointAdjust() { return checkpointAdjust("调节"); }

    public boolean checkpointAdjust(String label) {
        if (layers.isEmpty() || lastSettled == null) return false;
        String sig = activeSig();
        if (sig.equals(lastSig)) return false;
        pushUndo(lastSettled);
        redoStack.clear();
        currentLabel = label;
        lastSettled = snapshotState();
        lastSig = sig;
        return true;
    }

    /** 是否有任何编辑（F8 未编辑提示用）。 */
    public boolean hasEdits() {
        if (!texts.isEmpty() || !undoStack.isEmpty()) return true;
        for (Layer l : layers) {
            if (l.editsActive() || l.style != null || l.mask != null || !l.visible
                    || l.opacity < 1 || !"normal".equals(l.blendMode)) return true;
        }
        return layers.size() > 1;
    }

    /** 重置活动层待生效调节：参数归零 + 曲线恒等（随后由调用方记检查点，可撤销回来）。 */
    public void resetAdjust() {
        Layer a = activeLayer();
        if (a == null) return;
        a.params.reset();
        a.curves.reset();
    }

    // ---------- 滤镜（状态式，与网页版同语义） ----------
    public boolean setFilter(String id, double strength) {
        Layer a = activeLayer();
        if (a == null || id == null) return false;
        double s = Double.isNaN(strength) ? 0.0 : Math.max(0.0, Math.min(1.0, strength));
        if (id.equals(a.filter) && s == a.filterStrength && a.filterParams == null) return true;
        pushUndo(snapshotState());
        redoStack.clear();
        currentLabel = "滤镜";
        a.filter = id;
        a.filterStrength = s;
        a.filterParams = null;
        settle();
        return true;
    }

    /** 设定带参数滤镜（FiltersX）：参数表整体替换，一步可撤销。 */
    public boolean setFilterParams(String id, Map<String, Double> params) {
        Layer a = activeLayer();
        if (a == null || id == null) return false;
        pushUndo(snapshotState());
        redoStack.clear();
        currentLabel = "参数滤镜";
        a.filter = id;
        a.filterStrength = 1.0;
        a.filterParams = params == null ? null : new LinkedHashMap<>(params);
        settle();
        return true;
    }

    public boolean clearFilter() {
        Layer a = activeLayer();
        if (a == null || a.filter == null) return false;
        pushUndo(snapshotState());
        redoStack.clear();
        currentLabel = "取消滤镜";
        a.filter = null;
        a.filterParams = null;
        settle();
        return true;
    }

    /** 滤镜强度实时调整：只改数值、不入栈，松手时由 checkpointAdjust 记检查点。 */
    public void setFilterStrengthLive(double strength) {
        Layer a = activeLayer();
        if (a == null || a.filter == null) return;
        a.filterStrength = Double.isNaN(strength) ? 0.0 : Math.max(0.0, Math.min(1.0, strength));
    }

    // ---------- 高级调整 / LUT / 样式 / 蒙版（活动层，离散一步可撤销） ----------
    public void setAdj(AdvAdjust.State s) {
        Layer a = activeLayer();
        if (a == null) return;
        pushUndo(snapshotState());
        redoStack.clear();
        currentLabel = "高级调整";
        a.adj = s == null ? null : s.copy();
        settle();
    }

    public void setLut(Lut.State s) {
        Layer a = activeLayer();
        if (a == null) return;
        pushUndo(snapshotState());
        redoStack.clear();
        currentLabel = "LUT 调色";
        a.lut = s == null ? null : s.copy();
        settle();
    }

    public void setStyle(Map<String, Object> style) {
        Layer a = activeLayer();
        if (a == null) return;
        pushUndo(snapshotState());
        redoStack.clear();
        currentLabel = "图层样式";
        a.style = style == null ? null : deepCopyMap(style);
        settle();
    }

    /** 样式对话框实时预览：只改状态不入栈，关闭时由调用方用快照提交/还原。 */
    public void setStyleLive(Map<String, Object> style) {
        Layer a = activeLayer();
        if (a == null) return;
        a.style = style == null ? null : deepCopyMap(style);
    }

    /** 捕获当前文档快照（不透明句柄，供对话框取消还原/确认提交）。 */
    public Object captureSnapshot() { return snapshotState(); }

    public void restoreSnapshot(Object snap) {
        if (snap instanceof State st) { restoreState(st); lastSig = activeSig(); }
    }

    /** 把先前捕获的快照作为一步撤销入栈（对话框确认时调用，状态已是新状态）。 */
    public void commitSnapshot(Object snap, String label) {
        if (!(snap instanceof State st)) return;
        pushUndo(st);
        redoStack.clear();
        currentLabel = label;
        settle();
    }

    public void setLayerMask(BufferedImage mask, boolean enabled) {
        Layer a = activeLayer();
        if (a == null) return;
        pushUndo(snapshotState());
        redoStack.clear();
        currentLabel = "图层蒙版";
        a.mask = mask;
        a.maskEnabled = enabled;
        settle();
    }

    /** 图层属性（可见/不透明度/混合模式）离散设定，一步可撤销。 */
    public void setLayerProps(int i, Boolean visible, Double opacity, String blendMode) {
        if (i < 0 || i >= layers.size()) return;
        pushUndo(snapshotState());
        redoStack.clear();
        currentLabel = "图层属性";
        Layer l = layers.get(i);
        if (visible != null) l.visible = visible;
        if (opacity != null) l.opacity = Math.max(0, Math.min(1, opacity));
        if (blendMode != null) l.blendMode = blendMode;
        settle();
    }

    // ---------- 离散操作 ----------
    /**
     * 通用提交：把新像素设为活动层像素并重置活动层待生效状态（旧状态整套入撤销栈）。
     * 单图层时与旧版 commitImage 语义完全一致。
     */
    public void commitImage(BufferedImage newBase) { commitImage(newBase, "编辑"); }

    public void commitImage(BufferedImage newBase, String label) {
        Layer a = activeLayer();
        if (a == null) { setFreshImage(newBase); return; }
        pushUndo(snapshotState());
        redoStack.clear();
        currentLabel = label;
        if (a.kind.equals("adj")) { // 调整层无像素：落到其下最近的像素层
            a = bottomPixelLayer();
            if (a == null) return;
        }
        a.canvas = newBase;
        a.params.reset();
        a.curves.reset();
        a.filter = null;
        a.filterParams = null;
        a.filterStrength = 1.0;
        a.adj = null;
        a.lut = null;
        settle();
    }

    /** 把文字栅格化到活动层（连同活动层管线一并烘焙），随后清空文字列表。 */
    public boolean commitTexts() {
        Layer a = activeLayer();
        if (a == null || a.canvas == null || texts.isEmpty()) return false;
        BufferedImage baked = runLayerPipeline(a, a.canvas, true);
        Graphics2D g = baked.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        for (TextObject t : texts) t.render(g);
        g.dispose();
        commitImage(baked, "栅格化文字");   // 先提交（快照含文字，撤销可恢复文字对象）
        texts.clear();
        settle();
        return true;
    }

    /** 对全部像素层的像素与蒙版施加同一变换（几何操作用：旋转/翻转/改尺寸/裁剪）。 */
    public void transformAllLayers(java.util.function.Function<BufferedImage, BufferedImage> fn) {
        transformAllLayers(fn, "几何变换", null);
    }

    /** 同上，并把文字锚点按 textFn(oldDocSize, text) 映射到新坐标（几何操作不丢文字位置）。 */
    public void transformAllLayers(java.util.function.Function<BufferedImage, BufferedImage> fn, String label,
                                   java.util.function.BiFunction<java.awt.Dimension, TextObject, java.awt.geom.Point2D> textFn) {
        if (layers.isEmpty()) return;
        java.awt.Dimension oldSize = getSize();
        List<BufferedImage> pixels = new ArrayList<>(layers.size());
        List<BufferedImage> masks = new ArrayList<>(layers.size());
        List<java.awt.geom.Point2D> anchors = new ArrayList<>(texts.size());
        for (Layer layer : layers) {
            pixels.add(layer.canvas == null ? null : fn.apply(layer.canvas));
            masks.add(layer.mask == null ? null : fn.apply(layer.mask));
        }
        if (textFn != null) for (TextObject text : texts) anchors.add(textFn.apply(oldSize, text));
        pushUndo(snapshotState());
        redoStack.clear();
        currentLabel = label;
        for (int i=0; i<layers.size(); i++) {
            layers.get(i).canvas = pixels.get(i);
            layers.get(i).mask = masks.get(i);
        }
        for (int i=0; i<anchors.size(); i++) {
            var point = anchors.get(i);
            if (point != null) { texts.get(i).x = point.getX(); texts.get(i).y = point.getY(); }
        }
        settle();
    }

    /** 外部批量改动（如套用配方）前调用：把当前安定状态入撤销栈。改完后须调 settleAfterExternalChange()。 */
    public void pushHistorySnapshot() { pushHistorySnapshot("编辑"); }

    public void pushHistorySnapshot(String label) {
        if (!layers.isEmpty()) pushUndo(snapshotState());
        redoStack.clear();
        currentLabel = label;
    }

    /** 外部批量改动后调用：刷新安定状态基准。 */
    public void settleAfterExternalChange() { settle(); }

    /** 以完整文档状态替换当前文档（打开工程用，一步可撤销，标签语义由调用方负责）。 */
    public void replaceDocument(List<Layer> newLayers, int newActive, List<TextObject> newTexts) {
        replaceDocument(newLayers, newActive, newTexts, null);
    }

    public void replaceDocument(List<Layer> newLayers, int newActive, List<TextObject> newTexts, BufferedImage baseOriginal) {
        if (!layers.isEmpty()) pushUndo(snapshotState());
        redoStack.clear();
        currentLabel = "打开工程";
        layers.clear();
        for (Layer l : newLayers) {
            if (l.id == null) l.id = "L" + (++layerSeq);
            else {
                try {
                    int n = Integer.parseInt(l.id.substring(1));
                    if (n > layerSeq) layerSeq = n;
                } catch (RuntimeException ignored) { }
            }
            layers.add(l);
        }
        activeIdx = Math.max(0, Math.min(newActive, layers.size() - 1));
        texts.clear();
        if (newTexts != null) for (TextObject t : newTexts) texts.add(t.copy());
        original = baseOriginal != null ? baseOriginal : bakeCurrent();
        settle();
    }

    // ---------- 绘画 / 选区 / 蒙版编辑 / 自由变换（活动像素层，一步可撤销） ----------
    private Layer requirePixelLayer() {
        Layer a = activeLayer();
        return (a == null || a.canvas == null) ? null : a;
    }

    /** 画笔/橡皮一笔：points 为图像坐标折线，size 为笔宽 px。erase=true 时擦除 alpha。 */
    public boolean paintStroke(List<java.awt.Point> points, java.awt.Color color, int size, boolean erase) {
        Layer a = requirePixelLayer();
        if (a == null || points == null || points.isEmpty()) return false;
        beginDiscrete(erase ? "橡皮擦" : "画笔");
        BufferedImage img = Img.copy(a.canvas);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        if (erase) g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.CLEAR));
        else g.setColor(color);
        g.setStroke(new java.awt.BasicStroke(Math.max(1, size), java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
        if (points.size() == 1) {
            int r = Math.max(1, size / 2);
            g.fillOval(points.get(0).x - r, points.get(0).y - r, r * 2, r * 2);
        } else {
            for (int i = 1; i < points.size(); i++)
                g.drawLine(points.get(i - 1).x, points.get(i - 1).y, points.get(i).x, points.get(i).y);
        }
        g.dispose();
        a.canvas = img;
        endDiscrete();
        return true;
    }

    /** 形状：kind=rect/ellipse/line，rect 为图像坐标包围盒。 */
    public boolean paintShape(java.awt.Rectangle rect, String kind, java.awt.Color color, int size, boolean fill) {
        Layer a = requirePixelLayer();
        if (a == null || rect == null || rect.width < 1 || rect.height < 1) return false;
        beginDiscrete("形状");
        BufferedImage img = Img.copy(a.canvas);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(color);
        g.setStroke(new java.awt.BasicStroke(Math.max(1, size), java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
        switch (kind == null ? "rect" : kind) {
            case "ellipse" -> { if (fill) g.fillOval(rect.x, rect.y, rect.width, rect.height); else g.drawOval(rect.x, rect.y, rect.width, rect.height); }
            case "line" -> g.drawLine(rect.x, rect.y, rect.x + rect.width, rect.y + rect.height);
            default -> { if (fill) g.fillRect(rect.x, rect.y, rect.width, rect.height); else g.drawRect(rect.x, rect.y, rect.width, rect.height); }
        }
        g.dispose();
        a.canvas = img;
        endDiscrete();
        return true;
    }

    /** 选区操作：fill 填充颜色 / erase 擦除选区内 / eraseOutside 擦除选区外。 */
    public boolean selectionOp(java.awt.Rectangle rect, String op, java.awt.Color color) {
        Layer a = requirePixelLayer();
        if (a == null || rect == null || rect.width < 1 || rect.height < 1) return false;
        if (!op.equals("fill") && !op.equals("erase") && !op.equals("eraseOutside")) return false;
        beginDiscrete("选区" + ("fill".equals(op) ? "填充" : "擦除"));
        BufferedImage img = Img.copy(a.canvas);
        Graphics2D g = img.createGraphics();
        java.awt.Rectangle full = new java.awt.Rectangle(0, 0, img.getWidth(), img.getHeight());
        java.awt.Rectangle r = rect.intersection(full);
        switch (op) {
            case "fill" -> { g.setColor(color); g.fillRect(r.x, r.y, r.width, r.height); }
            case "erase" -> {
                g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.CLEAR));
                g.fillRect(r.x, r.y, r.width, r.height);
            }
            case "eraseOutside" -> {
                g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.CLEAR));
                g.fillRect(0, 0, img.getWidth(), r.y);
                g.fillRect(0, r.y + r.height, img.getWidth(), img.getHeight() - r.y - r.height);
                g.fillRect(0, r.y, r.x, r.height);
                g.fillRect(r.x + r.width, r.y, img.getWidth() - r.x - r.width, r.height);
            }
            default -> { }
        }
        g.dispose();
        a.canvas = img;
        endDiscrete();
        return true;
    }

    /** 把选区内容复制为新图层（其余区域透明）。 */
    public boolean copySelectionToLayer(java.awt.Rectangle rect) {
        Layer a = requirePixelLayer();
        if (a == null || rect == null || rect.width < 1 || rect.height < 1) return false;
        java.awt.Dimension d = getSize();
        BufferedImage src = runLayerPipeline(a, a.canvas, true);
        BufferedImage out = new BufferedImage(d.width, d.height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setClip(rect);
        g.drawImage(src, 0, 0, null);
        g.dispose();
        addLayer(out, "选区副本");
        return true;
    }

    /** 蒙版画笔一笔：white=true 涂白（显现），false 涂黑（隐藏）；无蒙版时先建全白蒙版。 */
    public boolean maskStroke(List<java.awt.Point> points, boolean white, int size) {
        Layer a = activeLayer();
        if (a == null || points == null || points.isEmpty()) return false;
        java.awt.Dimension d = getSize();
        beginDiscrete("蒙版画笔");
        BufferedImage m = a.mask == null ? whiteMask(d.width, d.height) : Img.copy(a.mask);
        if (m.getWidth() != d.width || m.getHeight() != d.height) m = Img.resize(m, d.width, d.height);
        Graphics2D g = m.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(white ? java.awt.Color.WHITE : java.awt.Color.BLACK);
        g.setStroke(new java.awt.BasicStroke(Math.max(1, size), java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
        if (points.size() == 1) {
            int r = Math.max(1, size / 2);
            g.fillOval(points.get(0).x - r, points.get(0).y - r, r * 2, r * 2);
        } else for (int i = 1; i < points.size(); i++)
            g.drawLine(points.get(i - 1).x, points.get(i - 1).y, points.get(i).x, points.get(i).y);
        g.dispose();
        a.mask = m;
        a.maskEnabled = true;
        endDiscrete();
        return true;
    }

    static BufferedImage whiteMask(int w, int h) {
        BufferedImage m = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = m.createGraphics();
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, w, h);
        g.dispose();
        return m;
    }

    /** 蒙版操作：addWhite/addBlack/invert/delete/toggle。 */
    public boolean maskOp(String op) {
        Layer a = activeLayer();
        if (a == null) return false;
        if (!java.util.Set.of("addWhite", "addBlack", "invert", "delete", "toggle").contains(op)) return false;
        java.awt.Dimension d = getSize();
        beginDiscrete("图层蒙版");
        switch (op) {
            case "addWhite" -> { a.mask = whiteMask(d.width, d.height); a.maskEnabled = true; }
            case "addBlack" -> {
                BufferedImage m = new BufferedImage(d.width, d.height, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = m.createGraphics(); g.setColor(java.awt.Color.BLACK); g.fillRect(0, 0, d.width, d.height); g.dispose();
                a.mask = m; a.maskEnabled = true;
            }
            case "invert" -> {
                if (a.mask == null) { a.mask = whiteMask(d.width, d.height); }
                int[] px = Img.pixels(a.mask);
                for (int i = 0; i < px.length; i++) {
                    int v = 255 - ((px[i] >> 16) & 0xFF);
                    px[i] = 0xFF000000 | (v << 16) | (v << 8) | v;
                }
                a.mask = Img.fromPixels(a.mask.getWidth(), a.mask.getHeight(), px);
                a.maskEnabled = true;
            }
            case "delete" -> a.mask = null;
            case "toggle" -> a.maskEnabled = !a.maskEnabled;
            default -> { }
        }
        endDiscrete();
        return true;
    }

    /** 自由变换活动像素层内容：平移 dx/dy px、缩放 scalePct %、旋转 angleDeg 度（绕画布中心）。 */
    public boolean transformActiveLayer(double dx, double dy, double scalePct, double angleDeg) {
        Layer a = requirePixelLayer();
        if (a == null) return false;
        java.awt.Dimension d = getSize();
        beginDiscrete("自由变换");
        BufferedImage out = new BufferedImage(d.width, d.height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        java.awt.geom.AffineTransform at = new java.awt.geom.AffineTransform();
        at.translate(d.width / 2.0 + dx, d.height / 2.0 + dy);
        at.rotate(Math.toRadians(angleDeg));
        double sc = Math.max(0.01, scalePct / 100.0);
        at.scale(sc, sc);
        at.translate(-d.width / 2.0, -d.height / 2.0);
        g.setTransform(at);
        g.drawImage(a.canvas, 0, 0, null);
        g.dispose();
        a.canvas = out;
        endDiscrete();
        return true;
    }

    /** 以给定像素替换活动层画布并保留其余状态（抠图换背景等一步提交）。 */
    public boolean replaceActiveCanvas(BufferedImage img, String label) {
        Layer a = requirePixelLayer();
        if (a == null || img == null) return false;
        beginDiscrete(label);
        a.canvas = img;
        a.params.reset(); a.curves.reset();
        a.filter = null; a.filterParams = null; a.filterStrength = 1.0;
        a.adj = null; a.lut = null;
        endDiscrete();
        return true;
    }

    /** 把活动层临时替换为 img 后的完整合成（含文字），供抠图预览在多图层文档里所见即所得。 */
    public BufferedImage compositeWithActiveReplaced(BufferedImage img) {
        if (layers.isEmpty() || img == null) return bakeCurrent();
        List<Layer> stack = new ArrayList<>();
        for (int i = 0; i < layers.size(); i++) {
            Layer c = layers.get(i).copy();
            if (i == activeIdx) {
                c.canvas = img; c.kind = "pixel";
                c.params.reset(); c.curves.reset(); c.filter = null; c.filterParams = null;
                c.adj = null; c.lut = null; c.style = null; c.mask = null;
                c.visible = true; c.opacity = 1; c.blendMode = "normal";
            }
            stack.add(c);
        }
        java.awt.Dimension d = getSize();
        BufferedImage out = compositeStack(stack, d.width, d.height);
        if (!texts.isEmpty()) {
            Graphics2D g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            for (TextObject t : texts) t.render(g);
            g.dispose();
        }
        return out;
    }

    // ---------- 历史 ----------
    public boolean undo() {
        if (undoStack.isEmpty()) return false;
        redoStack.push(snapshotState());
        restoreState(undoStack.pop());
        lastSig = activeSig();
        return true;
    }

    public boolean redo() {
        if (redoStack.isEmpty()) return false;
        pushUndo(snapshotState());
        restoreState(redoStack.pop());
        lastSig = activeSig();
        return true;
    }

    /** 历史条目标签（供历史面板显示）：返回撤销栈深度与重做栈深度。 */
    public int undoDepth() { return undoStack.size(); }
    public int redoDepth() { return redoStack.size(); }

    /** 历史步骤名：过去（最早->最近）+ 当前 + 可重做（下一步->更远）。 */
    public List<String> historyLabels() {
        List<String> out = new ArrayList<>();
        List<State> past = new ArrayList<>(undoStack); // 栈顶在前
        for (int i = past.size() - 1; i >= 0; i--) out.add(past.get(i).label);
        out.add("▶ " + currentLabel);
        for (State st : redoStack) out.add(st.label); // 栈顶=下一步
        return out;
    }

    public String currentLabel() { return currentLabel; }
}
