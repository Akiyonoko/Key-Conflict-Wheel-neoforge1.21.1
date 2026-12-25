package cn.blockforge.generated.keyconflictwheel.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.shaders.Uniform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 毛玻璃主题的"轮盘内真实模糊"：
 * 每帧把主帧缓冲里轮盘附近的一小块内容拷进自己的 GL 纹理，再用自定义核心着色器做一次
 * 13 点高斯近似并把结果只绘制在轮盘圆形范围内。轮盘以外一个像素都不碰，所以几乎不挡视野。
 *
 * 着色器资源在 assets/key_conflict_wheel/shaders/core/kcw_blur.*，由 RegisterShadersEvent 注册。
 * 没加载到着色器（资源重载异常等）时直接跳过，轮盘其余部分仍然正常显示。
 */
final class WheelBlur {
    private static final Logger LOGGER = LoggerFactory.getLogger("KeyConflictWheel");

    private static ShaderInstance shader;
    private static int textureId = -1;
    private static int textureW = -1;
    private static int textureH = -1;
    private static boolean failed;

    private WheelBlur() {}

    static void setShader(ShaderInstance instance) {
        shader = instance;
        failed = false;
    }

    static void render(GuiGraphics graphics, ConflictWheelScreen screen, float cx, float cy, float radius, float opacity) {
        ShaderInstance sh = shader;
        if (sh == null || failed || opacity <= 0.01f || radius <= 1f) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget rt = mc.getMainRenderTarget();
        int fbW = rt.width, fbH = rt.height;
        int guiW = screen.width, guiH = screen.height;
        if (fbW <= 0 || fbH <= 0 || guiW <= 0 || guiH <= 0) return;

        float kx = fbW / (float) guiW;
        float ky = fbH / (float) guiH;

        // 轮盘外围多截一圈，供模糊核在边缘取样；再夹到屏幕/帧缓冲内
        float margin = 16f;
        float half = radius + margin;
        int fx0 = (int) Math.floor((cx - half) * kx);
        int fx1 = (int) Math.ceil((cx + half) * kx);
        int gy0 = (int) Math.floor((cy - half) * ky);
        int gy1 = (int) Math.ceil((cy + half) * ky);
        fx0 = Math.max(0, Math.min(fbW - 1, fx0));
        fx1 = Math.max(fx0 + 1, Math.min(fbW, fx1));
        gy0 = Math.max(0, Math.min(fbH - 1, gy0));
        gy1 = Math.max(gy0 + 1, Math.min(fbH, gy1));
        int pw = fx1 - fx0;
        int ph = gy1 - gy0;
        if (pw < 4 || ph < 4) return;

        try {
            // OpenGL 纹理坐标原点在左下；GUI 的 gy 从上往下量
            int srcY = fbH - gy1;
            rt.bindWrite(false);

            if (textureId < 0) {
                textureId = GL11.glGenTextures();
            }
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureId);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL13.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL13.GL_CLAMP_TO_EDGE);
            if (textureW != pw || textureH != ph) {
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA8, pw, ph, 0,
                        GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (java.nio.ByteBuffer) null);
                textureW = pw;
                textureH = ph;
            }
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, fx0, srcY, pw, ph);
            int error = GL11.glGetError();
            if (error != GL11.GL_NO_ERROR) {
                failed = true;
                LOGGER.warn("[KeyConflictWheel] 毛玻璃模糊纹理拷贝失败，GL 错误码 {}\n{}", error, new Throwable().getStackTrace()[0]);
                return;
            }

            float guiLeft = fx0 / kx;
            float guiRight = fx1 / kx;
            float guiTop = gy0 / ky;
            float guiBottom = gy1 / ky;

            // 模糊半径跟着轮盘在帧缓冲里的实际像素大小走：小轮盘轻一点，大轮盘明显一点
            float radiusPx = radius * kx;
            float stepPx = Math.max(1.4f, radiusPx * 0.0155f);

            RenderSystem.setShaderTexture(0, textureId);
            RenderSystem.setShader(() -> sh);
            ShaderInstance us = RenderSystem.getShader();
            if (us == null) return;
            Uniform u;
            if ((u = us.getUniform("RegionOrigin")) != null) u.set(guiLeft, guiTop);
            if ((u = us.getUniform("RegionSize")) != null) u.set(guiRight - guiLeft, guiBottom - guiTop);
            if ((u = us.getUniform("Circle")) != null) u.set(cx, cy);
            if ((u = us.getUniform("BlurStep")) != null) u.set(stepPx / pw, stepPx / ph);
            if ((u = us.getUniform("Radius")) != null) u.set(radius);
            if ((u = us.getUniform("Opacity")) != null) u.set(opacity);

            Matrix4f pose = graphics.pose().last().pose();
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            // 纹理 v=0 是拷贝区域的下边；GUI 上边对应 v=1
            buf.addVertex(pose, guiLeft, guiTop, 0.0F).setUv(0.0F, 1.0F);
            buf.addVertex(pose, guiLeft, guiBottom, 0.0F).setUv(0.0F, 0.0F);
            buf.addVertex(pose, guiRight, guiBottom, 0.0F).setUv(1.0F, 0.0F);
            buf.addVertex(pose, guiRight, guiTop, 0.0F).setUv(1.0F, 1.0F);

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            BufferUploader.drawWithShader(buf.build());
            RenderSystem.disableBlend();
        } catch (Exception e) {
            failed = true;
            LOGGER.warn("[KeyConflictWheel] 毛玻璃模糊渲染失败，将跳过着色器模糊", e);
        }
    }
}
