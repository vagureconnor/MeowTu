package meowtu;

import meowtu.core.*;
import meowtu.filters.FiltersX;
import meowtu.grabcut.GrabCut;
import meowtu.nl.NlParse;

import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import java.util.Map;

/**
 * 像素断言测试（审计修复回归）：每条对应一个实测发现的问题，断言落在像素/数值上。
 * 运行：javac -cp out -d testout test/PixelTest.java && java -Djava.awt.headless=true -cp out:testout meowtu.PixelTest
 */
public class PixelTest {
    static int passed = 0;

    static void check(boolean cond, String name) {
        if (!cond) throw new AssertionError("失败：" + name);
        passed++;
        System.out.println("PASS " + name);
    }

    static BufferedImage solid(int w, int h, int argb) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int[] px = new int[w * h];
        java.util.Arrays.fill(px, argb);
        img.setRGB(0, 0, w, h, px, 0, w);
        return img;
    }

    static BufferedImage gradient(int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setPaint(new GradientPaint(0, 0, new Color(30, 80, 160), w, h, new Color(240, 190, 80)));
        g.fillRect(0, 0, w, h);
        g.setColor(new Color(200, 60, 50));
        g.fillOval(w / 4, h / 4, w / 2, h / 2);
        g.dispose();
        return img;
    }

    static int alpha(int argb) { return argb >>> 24; }
    static int red(int argb) { return (argb >> 16) & 0xFF; }

    static double transparentRatio(BufferedImage img) {
        int[] px = Img.pixels(img);
        int t = 0;
        for (int p : px) if (alpha(p) < 128) t++;
        return (double) t / px.length;
    }

    static double meanDiff(BufferedImage a, BufferedImage b) {
        int[] pa = Img.pixels(a), pb = Img.pixels(b);
        long sum = 0;
        for (int i = 0; i < pa.length; i++)
            sum += Math.abs(red(pa[i]) - red(pb[i])) + Math.abs(((pa[i] >> 8) & 0xFF) - ((pb[i] >> 8) & 0xFF))
                    + Math.abs((pa[i] & 0xFF) - (pb[i] & 0xFF));
        return sum / (double) pa.length / 3;
    }

    public static void main(String[] args) throws Exception {
        // ---- 示例图：真实摄影内嵌 + 青橙差异醒目 ----
        {
            BufferedImage sample = StudioHome.samplePhoto();
            check(sample.getWidth() == 1206 && sample.getHeight() == 1206,
                    "示例图 1206x1206 Chong 提供，实际 " + sample.getWidth() + "x" + sample.getHeight());
            BufferedImage small = Img.downscale(sample, 960);
            double diff = meanDiff(small, Lut.apply(small, new Lut.State("tealOrange", 100)));
            check(diff > 8, "示例青橙调色平均像素差醒目（" + String.format("%.1f", diff) + "）");
        }

        // ---- 畸变负值不再毁图 ----
        {
            BufferedImage img = gradient(200, 150);
            for (double k : new double[]{-1, -0.5, 0.5, 1}) {
                double tr = transparentRatio(Geometry.lensDistort(img, k));
                check(tr < 0.25, "畸变 k=" + k + " 透明占比 " + String.format("%.1f%%", tr * 100) + " < 25%");
            }
            check(meanDiff(img, Geometry.lensDistort(img, -0.8)) > 2, "畸变负值仍有效果");
        }

        // ---- 几何尺寸：180 不多 1px，透视全幅不少 1px ----
        {
            BufferedImage img = gradient(101, 77);
            BufferedImage r180 = Geometry.rotate(img, 180);
            check(r180.getWidth() == 101 && r180.getHeight() == 77, "任意角 180 尺寸不变");
            check(r180.getRGB(0, 0) == img.getRGB(100, 76), "180 旋转像素对位");
            BufferedImage persp = Geometry.perspective(img, new Point2D[]{
                    new Point2D.Double(0, 0), new Point2D.Double(100, 0),
                    new Point2D.Double(100, 76), new Point2D.Double(0, 76)});
            check(persp.getWidth() == 101 && persp.getHeight() == 77,
                    "透视全幅尺寸不缺 1px，实际 " + persp.getWidth() + "x" + persp.getHeight());
        }

        // ---- 几何带文字 ----
        {
            Editor ed = new Editor();
            ed.setFreshImage(gradient(100, 80));
            TextObject t = new TextObject("Hi", 10, 10);
            ed.texts().add(t);
            ed.transformAllLayers(img -> Geometry.flipH(img), "水平翻转",
                    (old, tx) -> new Point2D.Double(old.width - tx.x, tx.y));
            check(ed.texts().get(0).x == 90, "翻转后文字锚点同步镜像 x=" + ed.texts().get(0).x);
            check(ed.undo() && ed.texts().get(0).x == 10, "撤销后文字位置恢复");
        }

        // ---- 文字多行与 bounds ----
        {
            TextObject t = new TextObject("第一行\n第二行更长一些", 5, 7);
            t.size = 40;
            BufferedImage canvas = solid(400, 300, 0xFF000000);
            Graphics2D g = canvas.createGraphics();
            var b = t.bounds(g);
            check(b.getHeight() > 70, "多行 bounds 高度含两行 h=" + b.getHeight());
            check(b.getX() == 5 && b.getY() == 7, "bounds 左上角与定位一致");
            t.render(g);
            g.dispose();
            int lit = 0;
            for (int p : Img.pixels(canvas)) if (red(p) > 200) lit++;
            check(lit > 200, "多行文字两行都渲染出像素 lit=" + lit);
        }

        // ---- 画笔/形状/选区/变换/蒙版（新建空层可画） ----
        {
            Editor ed = new Editor();
            ed.setFreshImage(solid(60, 40, 0xFF204060));
            ed.addLayer(new BufferedImage(60, 40, BufferedImage.TYPE_INT_ARGB), null);
            check(ed.paintStroke(List.of(new Point(5, 5), new Point(50, 5)), Color.RED, 6, false), "空层画笔落笔");
            check(red(ed.bakeComposite().getRGB(30, 5)) > 200, "画笔像素出现在合成图");
            check(ed.paintShape(new Rectangle(10, 15, 20, 15), "ellipse", Color.GREEN, 3, true), "形状椭圆填充");
            check(((ed.bakeComposite().getRGB(20, 22) >> 8) & 0xFF) > 200, "椭圆中心为绿色");
            check(ed.paintStroke(List.of(new Point(30, 5)), Color.RED, 10, true), "橡皮擦除");
            check(alpha(ed.activeLayer().canvas.getRGB(30, 5)) == 0, "橡皮后该处透明");
            check(ed.selectionOp(new Rectangle(0, 30, 60, 10), "fill", Color.BLUE), "选区填充");
            check((ed.bakeComposite().getRGB(30, 35) & 0xFF) > 200, "选区填充为蓝色");
            check(ed.copySelectionToLayer(new Rectangle(0, 30, 60, 10)), "选区复制为新层");
            check(ed.layerCount() == 3 && alpha(ed.activeLayer().canvas.getRGB(30, 5)) == 0
                    && alpha(ed.activeLayer().canvas.getRGB(30, 35)) == 255, "选区副本只含选区像素");
            check(ed.transformActiveLayer(5, 0, 100, 0), "自由变换平移");
            check(alpha(ed.activeLayer().canvas.getRGB(2, 35)) == 0, "平移后左侧空出");
            // 蒙版
            ed.setActiveLayer(0);
            check(ed.maskOp("addWhite"), "添加白蒙版");
            check(ed.maskStroke(List.of(new Point(0, 0), new Point(59, 0)), false, 12), "蒙版涂黑");
            check(alpha(ed.bakeComposite().getRGB(30, 2)) < 128, "蒙版涂黑处合成透明/被上层覆盖前 alpha 低");
            check(ed.undo() && ed.undo(), "蒙版操作可撤销");
        }

        // ---- 可见开关 / 合并隐藏层不丢像素 / 历史有名称 ----
        {
            Editor ed = new Editor();
            ed.setFreshImage(solid(20, 20, 0xFF0000FF));
            ed.addLayer(solid(20, 20, 0xFFFF0000), "红层");
            ed.setLayerProps(1, false, null, null);
            check(red(ed.bakeComposite().getRGB(10, 10)) == 0, "隐藏层不参与合成");
            check(ed.mergeDown(1), "向下合并隐藏层");
            check(ed.layerCount() == 1 && red(ed.bakeComposite().getRGB(10, 10)) == 255,
                    "合并后隐藏层像素保留（红），不是被删掉");
            List<String> labels = ed.historyLabels();
            check(labels.stream().anyMatch(l -> l.contains("向下合并")), "历史记录有操作名称：" + labels);
            check(labels.stream().noneMatch(l -> l.contains("步骤（可")), "历史不再是无名步骤");
        }

        // ---- 调整层：滤镜/混合/蒙版/样式都生效 ----
        {
            Editor ed = new Editor();
            ed.setFreshImage(solid(20, 20, 0xFFC86432));
            ed.addAdjustmentLayer();
            check(ed.setFilter("bw", 1.0), "调整层设滤镜");
            int px = ed.bakeComposite().getRGB(10, 10);
            check(Math.abs(red(px) - ((px >> 8) & 0xFF)) <= 1, "调整层黑白滤镜生效（不再是死控件）");
            ed.clearFilter();
            ed.params().brightness = 60;
            ed.setLayerProps(ed.activeIndex(), null, null, "multiply");
            int mul = ed.bakeComposite().getRGB(10, 10);
            ed.setLayerProps(ed.activeIndex(), null, null, "normal");
            int nor = ed.bakeComposite().getRGB(10, 10);
            check(mul != nor, "调整层混合模式生效");
            check(ed.maskOp("addBlack"), "调整层添加黑蒙版");
            int masked = ed.bakeComposite().getRGB(10, 10);
            check(red(masked) == 200, "调整层黑蒙版完全遮住调整，回到原色 r=" + red(masked));
            ed.maskOp("delete");
            Map<String, Object> overlay = new java.util.LinkedHashMap<>();
            overlay.put("on", true); overlay.put("blend", "normal");
            overlay.put("color", "#0000ff"); overlay.put("opacity", 100.0);
            ed.setStyle(Map.of("colorOverlay", overlay));
            check((ed.bakeComposite().getRGB(10, 10) & 0xFF) > 200, "调整层样式生效");
        }

        // ---- 参数滤镜强度滑杆有效 ----
        {
            Editor ed = new Editor();
            BufferedImage img = gradient(40, 30);
            ed.setFreshImage(img);
            ed.setFilterParams("invert", Map.of());
            BufferedImage full = ed.bakeComposite();
            ed.setFilterStrengthLive(0.5);
            BufferedImage half = ed.bakeComposite();
            double dFull = meanDiff(img, full), dHalf = meanDiff(img, half);
            check(dHalf > 1 && dHalf < dFull * 0.75, "参数滤镜半强度介于原图与全强度之间 " + dHalf + "/" + dFull);
            ed.setFilterStrengthLive(0);
            check(meanDiff(img, ed.bakeComposite()) < 0.01, "参数滤镜强度 0 回到原图");
        }

        // ---- 工程/配方保留 filterStrength；坏配方不污染历史 ----
        {
            Editor ed = new Editor();
            ed.setFreshImage(gradient(30, 20));
            ed.setFilter("vintage", 0.35);
            String proj = ProjectIO.exportProject(ed);
            Editor ed2 = new Editor();
            ProjectIO.importProject(ed2, proj);
            check(Math.abs(ed2.filterStrength() - 0.35) < 1e-9, "工程往返保留 filterStrength=" + ed2.filterStrength());
            String recipe = ProjectIO.exportRecipe(ed);
            Editor ed3 = new Editor();
            ed3.setFreshImage(gradient(30, 20));
            ProjectIO.applyRecipe(ed3, recipe);
            check(Math.abs(ed3.filterStrength() - 0.35) < 1e-9, "配方往返保留 filterStrength");
            int depth = ed3.undoDepth();
            boolean threw = false;
            try { ProjectIO.applyRecipe(ed3, "{\"format\":\"nope\"}"); } catch (RuntimeException e) { threw = true; }
            check(threw && ed3.undoDepth() == depth, "坏配方报错且不污染撤销栈");
        }

        // ---- 智能优化不无限叠加/不超限振荡 ----
        {
            Editor ed = new Editor();
            ed.setFreshImage(gradient(120, 90));
            double prevExposure = 0;
            boolean converged = false;
            for (int i = 0; i < 12; i++) {
                boolean changed = AdvAdjust.applySmartOptimize(ed.params(), ed.bakeWithoutActiveAdjustments());
                AdjustParams p = ed.params();
                check(Math.abs(p.exposure) <= 3 && Math.abs(p.contrast) <= 100
                        && Math.abs(p.saturation) <= 100 && Math.abs(p.highlights) <= 100,
                        "智能优化第" + (i + 1) + "次参数不超限");
                if (!changed) { converged = true; break; }
                prevExposure = p.exposure;
            }
            check(converged, "智能优化有限次后收敛停手（不再叠加振荡）");
        }

        // ---- NL：绝对值不钳 60 / 曝光单位 / 负号 ----
        {
            var r1 = NlParse.parse("亮度调到80");
            check(r1.ops.stream().anyMatch(o -> o.op.equals("brightness") && o.absolute && o.delta == 80),
                    "NL 亮度调到80 不被钳到 60");
            var r2 = NlParse.parse("曝光加1");
            check(r2.ops.stream().anyMatch(o -> o.op.equals("exposure") && o.delta == 10),
                    "NL 曝光加1 = +1EV（delta 10）");
            var r3 = NlParse.parse("曝光调到-1.5");
            check(r3.ops.stream().anyMatch(o -> o.op.equals("exposure") && o.absolute && o.delta == -15),
                    "NL 曝光调到-1.5 负号+小数");
            var r4 = NlParse.parse("对比度调到-20");
            check(r4.ops.stream().anyMatch(o -> o.op.equals("contrast") && o.absolute && o.delta == -20),
                    "NL 对比度调到-20 负号");
            var r5 = NlParse.parse("帮我瘦脸");
            check(r5.ops.isEmpty() && !r5.unsupported.isEmpty(), "NL unsupported 无 ops（界面据此不报已执行）");
        }

        // ---- dissolve 不是 normal ----
        {
            int n = 100 * 100;
            int[] dst = new int[n], src = new int[n];
            java.util.Arrays.fill(dst, 0xFF000000);
            java.util.Arrays.fill(src, 0x80FFFFFF); // 50% alpha 白
            int[] dstN = dst.clone();
            Blend.compositeInto(dst, src, "dissolve", 1, null);
            Blend.compositeInto(dstN, src, "normal", 1, null);
            int full = 0, untouched = 0;
            for (int p : dst) { if (p == 0xFFFFFFFF) full++; if (p == 0xFF000000) untouched++; }
            check(full > n * 0.35 && untouched > n * 0.35,
                    "dissolve 约半数像素整颗取源色、半数保留底色 full=" + full + " untouched=" + untouched);
            check(red(dstN[0]) > 100 && red(dstN[0]) < 160, "normal 50% 是均匀混合（对照）");
        }

        // ---- 导出：GIF 透明保留 / jpeg tif 归一 / webp 不假支持 ----
        {
            File dir = java.nio.file.Files.createTempDirectory("meowtu-pixel").toFile();
            dir.mkdirs();
            BufferedImage img = new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            g.setColor(Color.RED); g.fillRect(0, 0, 10, 20);
            g.dispose();
            Formats.save(new File(dir, "t.gif"), img, "gif", 1f, 100);
            BufferedImage back = Formats.load(new File(dir, "t.gif"));
            check(alpha(back.getRGB(15, 10)) < 128, "GIF 透明处导出后仍透明（不压白）alpha=" + alpha(back.getRGB(15, 10)));
            check(red(back.getRGB(5, 10)) > 200, "GIF 不透明处颜色保留");
            Formats.save(new File(dir, "t.jpeg"), img, "jpeg", 0.9f, 100);
            check(Formats.load(new File(dir, "t.jpeg")).getWidth() == 20, "jpeg 扩展名可保存");
            Formats.save(new File(dir, "t.tif"), img, "tif", 1f, 100);
            check(Formats.load(new File(dir, "t.tif")).getWidth() == 20, "tif 扩展名可保存");
            check(!Formats.isImageFile(new File("x.webp")), "webp 不再宣称支持");
            boolean threw = false;
            try { Formats.save(new File(dir, "t.webp"), img, "webp", 1f, 100); }
            catch (Exception e) { threw = e.getMessage().contains("不支持"); }
            check(threw, "webp 导出明确报错不支持");
        }

        // ---- GrabCut 均匀色不全透明 ----
        {
            BufferedImage uni = solid(60, 60, 0xFF808080);
            int[] a = GrabCut.alpha(uni, new Rectangle(15, 15, 30, 30), List.of(), List.of(), 3);
            check(a[30 * 60 + 30] > 200, "均匀色抠图框内为前景（不全透明）");
            check(a[2 * 60 + 2] < 55, "均匀色抠图框外为背景");
        }

        // ---- LUT DOMAIN 非 0..1 生效 ----
        {
            String cube = "LUT_3D_SIZE 2\nDOMAIN_MIN 0.5 0.5 0.5\nDOMAIN_MAX 1 1 1\n"
                    + "0 0 0\n1 0 0\n0 1 0\n1 1 0\n0 0 1\n1 0 1\n0 1 1\n1 1 1\n";
            Lut.State st = new Lut.State(); st.id = "custom"; st.cube = cube; st.strength = 100;
            BufferedImage px = solid(1, 1, 0xFF000000 | (128 << 16) | (128 << 8) | 128);
            int out = Lut.apply(px, st).getRGB(0, 0);
            check(red(out) < 20, "LUT DOMAIN_MIN 0.5 时中灰映射到表起点附近 r=" + red(out));
        }

        // ---- surfaceBlur/motionBlur 极端参数不秒级 ----
        {
            BufferedImage big = gradient(960, 720);
            long t0 = System.nanoTime();
            BufferedImage sb = FiltersX.apply("surfaceBlur", big, Map.of("radius", 100.0, "threshold", 15.0));
            long sbMs = (System.nanoTime() - t0) / 1_000_000;
            check(sb.getWidth() == 960 && sbMs < 3000, "surfaceBlur 半径100 耗时 " + sbMs + "ms < 3000");
            t0 = System.nanoTime();
            BufferedImage mb = FiltersX.apply("motionBlur", big, Map.of("distance", 2000.0, "angle", 30.0));
            long mbMs = (System.nanoTime() - t0) / 1_000_000;
            check(mb.getWidth() == 960 && mbMs < 3000, "motionBlur 距离2000 耗时 " + mbMs + "ms < 3000");
            check(meanDiff(big, sb) > 0.5 && meanDiff(big, mb) > 0.5, "两种模糊极端参数仍有效果");
        }

        // ---- 抠图多图层：预览合成不重复文字/图层 ----
        {
            Editor ed = new Editor();
            ed.setFreshImage(solid(40, 30, 0xFF204060));
            ed.addLayer(solid(40, 30, 0x80FF0000), "半透红");
            ed.texts().add(new TextObject("T", 2, 2));
            BufferedImage replaced = ed.compositeWithActiveReplaced(solid(40, 30, 0xFF00FF00));
            check(((replaced.getRGB(35, 25) >> 8) & 0xFF) > 200, "抠图预览替换活动层后合成（绿）");
            check(ed.layerCount() == 2 && ed.texts().size() == 1, "预览不改文档结构");
        }

        // ---- F8 未编辑判定 ----
        {
            Editor ed = new Editor();
            ed.setFreshImage(gradient(30, 20));
            check(!ed.hasEdits(), "刚打开未编辑 hasEdits=false");
            ed.params().brightness = 10;
            check(ed.hasEdits(), "调过亮度 hasEdits=true");
        }

        System.out.println("PIXEL_ALL_PASS 共 " + passed + " 项");
    }
}
