package cn.blockforge.generated.keyconflictwheel.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

/**
 * 一帧用的绘制画布：所有图形以带颜色（ARGB）的三角形顶点攒进同一个缓冲区，
 * {@link #flush()} 时一次性提交。支持逐顶点渐变，所以能做径向渐变、柔光、软阴影。
 * 需要重开一批时，flush 后再 new 一个即可。用完记得 flush，否则这一批不会显示。
 */
public final class WheelDraw {
    private static final float TAU = (float) (Math.PI * 2);

    private final Matrix4f pose;
    private BufferBuilder buf;

    public WheelDraw(Matrix4f pose) {
        this.pose = pose;
        // 走 QUADS（原版 GUI 立即绘制的成熟路径）：每个三角形凑成一个退化四边形，见 tri()
        this.buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    }

    // ---------------------------------------------------------------- 颜色工具

    public static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    /** 保持 RGB 不变，只把现有 alpha 按比例缩放 */
    public static int alpha(int argb, float factor) {
        int a = Math.round(((argb >>> 24) & 0xFF) * clamp01(factor));
        return (Math.max(0, Math.min(255, a)) << 24) | (argb & 0x00FFFFFF);
    }

    /** 两个 ARGB 颜色按 t（0..1）线性混合，alpha 也一起混 */
    public static int mix(int c1, int c2, float t) {
        t = clamp01(t);
        int a = mixChannel((c1 >>> 24) & 0xFF, (c2 >>> 24) & 0xFF, t);
        int r = mixChannel((c1 >>> 16) & 0xFF, (c2 >>> 16) & 0xFF, t);
        int g = mixChannel((c1 >>> 8) & 0xFF, (c2 >>> 8) & 0xFF, t);
        int b = mixChannel(c1 & 0xFF, c2 & 0xFF, t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int mixChannel(int x, int y, float t) {
        return Math.round(x + (y - x) * t);
    }

    // ---------------------------------------------------------------- 底层顶点

    private void v(float x, float y, int argb) {
        buf.addVertex(pose, x, y, 0.0F).setColor(argb);
    }

    /** 一个三角形：QUADS 模式要求四个顶点，最后一个顶点重复一次退化为零面积，不影响填充结果 */
    public void tri(float x1, float y1, int c1, float x2, float y2, int c2, float x3, float y3, int c3) {
        v(x1, y1, c1);
        v(x2, y2, c2);
        v(x3, y3, c3);
        v(x3, y3, c3);
    }

    public void quad(float x1, float y1, int c1, float x2, float y2, int c2,
                     float x3, float y3, int c3, float x4, float y4, int c4) {
        tri(x1, y1, c1, x2, y2, c2, x3, y3, c3);
        tri(x1, y1, c1, x3, y3, c3, x4, y4, c4);
    }

    // ---------------------------------------------------------------- 圆与圆弧

    /**
     * 圆环扇形：半径 r0→r1 颜色 c0→c1（径向渐变），角度 a0→a1（弧度，屏幕坐标 y 向下）。
     * 给同一个颜色就是纯色；r0=0 时是一个带中心渐变的实心圆。
     */
    public void sector(float cx, float cy, float r0, float r1, float a0, float a1, int c0, int c1) {
        if (a1 - a0 > TAU) a1 = a0 + TAU;
        if (a1 < a0) {
            float t = a0; a0 = a1; a1 = t;
            int c = c0; c0 = c1; c1 = c;
        }
        if (r1 < r0) {
            float t = r0; r0 = r1; r1 = t;
            int c = c0; c0 = c1; c1 = c;
        }
        if (r1 <= 0f || a1 - a0 < 1.0e-5f) return;
        int steps = Math.max(2, (int) Math.ceil((a1 - a0) * Math.max(r1, 6f) / 2.4f));
        steps = Math.min(steps, 720);
        float da = (a1 - a0) / steps;
        for (int i = 0; i < steps; i++) {
            float ta = a0 + da * i;
            float tb = ta + da;
            float ca = (float) Math.cos(ta), sa = (float) Math.sin(ta);
            float cb = (float) Math.cos(tb), sb = (float) Math.sin(tb);
            float x0a = cx + r0 * ca, y0a = cy + r0 * sa;
            float x1a = cx + r1 * ca, y1a = cy + r1 * sa;
            float x0b = cx + r0 * cb, y0b = cy + r0 * sb;
            float x1b = cx + r1 * cb, y1b = cy + r1 * sb;
            // 顶点绕序与旧版 ringSector 保持一致（GUI 自绘开着背面剔除，反了会被整片剔掉）
            if (r0 <= 0.0001f) {
                tri(x0a, y0a, c0, x1b, y1b, c1, x1a, y1a, c1);
            } else {
                tri(x0a, y0a, c0, x1b, y1b, c1, x1a, y1a, c1);
                tri(x1b, y1b, c1, x0a, y0a, c0, x0b, y0b, c0);
            }
        }
    }

    public void disc(float cx, float cy, float r, int cCenter, int cEdge) {
        sector(cx, cy, 0f, r, 0f, TAU, cCenter, cEdge);
    }

    public void circle(float cx, float cy, float r, int color) {
        disc(cx, cy, r, color, color);
    }

    /** 圆心角 aCenter、半跨度 halfSpan 的粗圆弧，两端圆头 */
    public void arcStroke(float cx, float cy, float radius, float width, float aCenter, float halfSpan, int color) {
        float r0 = radius - width * 0.5f;
        float r1 = radius + width * 0.5f;
        float hs = Math.max(0.0005f, Math.min(halfSpan, (float) Math.PI));
        sector(cx, cy, Math.max(0f, r0), r1, aCenter - hs, aCenter + hs, color, color);
        float a = aCenter - hs, b = aCenter + hs;
        circle(cx + (float) Math.cos(a) * radius, cy + (float) Math.sin(a) * radius, width * 0.5f, color);
        circle(cx + (float) Math.cos(b) * radius, cy + (float) Math.sin(b) * radius, width * 0.5f, color);
    }

    // ---------------------------------------------------------------- 直线

    /** 普通平头线段；颜色可从 c1 渐变到 c2 */
    public void line(float x1, float y1, float x2, float y2, float width, int c1, int c2) {
        float dx = x2 - x1, dy = y2 - y1;
        float len = (float) Math.hypot(dx, dy);
        if (len < 1.0e-4F) return;
        float nx = -dy / len * width * 0.5F;
        float ny = dx / len * width * 0.5F;
        quad(x1 + nx, y1 + ny, c1, x2 + nx, y2 + ny, c2, x2 - nx, y2 - ny, c2, x1 - nx, y1 - ny, c1);
    }

    /** 圆头线段：两端各补一个半圆，图标和选中描边用它 */
    public void stroke(float x1, float y1, float x2, float y2, float width, int color) {
        line(x1, y1, x2, y2, width, color, color);
        float r = width * 0.5f;
        circle(x1, y1, r, color);
        circle(x2, y2, r, color);
    }

    // ---------------------------------------------------------------- 圆角矩形

    /**
     * 圆角矩形，沿 y 方向从 cTop 渐变到 cBottom。中心扇形三角化，圆角就是 1/4 圆弧。
     */
    public void roundRect(float x, float y, float w, float h, float radius, int cTop, int cBottom) {
        if (w <= 0f || h <= 0f) return;
        float r = Math.min(radius, Math.min(w, h) * 0.5f);
        if (r <= 0.3f) {
            // 与旧版 GuiGraphics.fill 的顶点顺序一致：左上→左下→右下→右上
            quad(x, y, cTop, x, y + h, cBottom, x + w, y + h, cBottom, x + w, y, cTop);
            return;
        }
        int seg = Math.max(2, (int) Math.ceil(r / 2.5f));
        int n = 4 * (seg + 1);
        float[] px = new float[n];
        float[] py = new float[n];
        int k = 0;
        float[] cx = {x + r, x + w - r, x + w - r, x + r};
        float[] cy = {y + r, y + r, y + h - r, y + h - r};
        float[] start = {(float) Math.PI, (float) Math.PI * 1.5f, 0f, (float) Math.PI * 0.5f};
        for (int corner = 0; corner < 4; corner++) {
            for (int i = 0; i <= seg; i++) {
                float a = start[corner] + (float) Math.PI * 0.5f * i / seg;
                px[k] = cx[corner] + (float) Math.cos(a) * r;
                py[k] = cy[corner] + (float) Math.sin(a) * r;
                k++;
            }
        }
        float mx = x + w * 0.5f, my = y + h * 0.5f;
        int cMid = colorAt(my, y, h, cTop, cBottom);
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            // 反着扇出，保证绕序与旧版自绘一致（否则会被背面剔除）
            tri(mx, my, cMid, px[j], py[j], colorAt(py[j], y, h, cTop, cBottom),
                    px[i], py[i], colorAt(py[i], y, h, cTop, cBottom));
        }
    }

    private static int colorAt(float cy, float y, float h, int cTop, int cBottom) {
        float t = clamp01((cy - y) / h);
        return mix(cTop, cBottom, t);
    }

    /** 1 像素描边的圆角面板：先画整块描边色，再内缩 1 像素画填充 */
    public void roundPanel(float x, float y, float w, float h, float radius, int fillTop, int fillBottom, int border) {
        if (w <= 1f || h <= 1f) return;
        roundRect(x, y, w, h, radius, border, border);
        float r = Math.max(0f, Math.min(radius, Math.min(w, h) * 0.5f) - 1f);
        roundRect(x + 1f, y + 1f, w - 2f, h - 2f, r, fillTop, fillBottom);
    }

    /** 圆角矩形外扩的软阴影：5 层低透明度向外铺，越靠内叠得越厚 */
    public void roundShadow(float x, float y, float w, float h, float radius, float spread, int argb) {
        int layers = 5;
        for (int i = 0; i < layers; i++) {
            float g = spread * (i + 1) / layers;
            roundRect(x - g, y - g, w + g * 2f, h + g * 2f, radius + g, alpha(argb, 0.24f), alpha(argb, 0.24f));
        }
    }

    // ---------------------------------------------------------------- 提交

    public void flush() {
        if (buf == null) return;
        BufferBuilder b = buf;
        buf = null;
        if (b == null) return;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        MeshData mesh = b.build();
        if (mesh == null) return;
        BufferUploader.drawWithShader(mesh);
        RenderSystem.disableBlend();
    }
}
