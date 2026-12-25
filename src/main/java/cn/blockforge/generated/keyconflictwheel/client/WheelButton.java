package cn.blockforge.generated.keyconflictwheel.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/**
 * 总控菜单用的按钮：保留原版 Button 的点击、焦点、朗读逻辑，只换了一身皮。
 * 圆角面板 + 悬停提亮 + 强调色描边；PRIMARY 是实心主操作，SETTING 右侧带一个小尖角表示可点选。
 */
final class WheelButton extends Button {
    enum Kind { SETTING, ACTION, PRIMARY }

    private final Kind kind;
    private final int accent;
    private long lastNanos;
    private float hover;

    WheelButton(int x, int y, int width, int height, Component message, OnPress onPress, Kind kind, int accent) {
        super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
        this.kind = kind;
        this.accent = accent;
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 1f / 60f : (now - lastNanos) / 1_000_000_000f;
        lastNanos = now;
        if (dt < 0f) dt = 0f;
        if (dt > 0.05f) dt = 0.05f;
        float target = this.isHoveredOrFocused() && this.active ? 1f : 0f;
        hover += (target - hover) * (1f - (float) Math.exp(-dt / 0.055f));

        WheelTheme th = WheelConfig.get().style().theme();
        int w = this.getWidth(), h = this.getHeight();
        float x = this.getX(), y = this.getY();
        float cx = x + w * 0.5f, cy = y + h * 0.5f;

        // 先把上一个控件/面板留在 GuiGraphics 批次里的内容落下去，再画自己的自绘底板
        graphics.flush();
        WheelDraw d = new WheelDraw(graphics.pose().last().pose());
        int textColor;
        if (kind == Kind.PRIMARY) {
            int top = WheelDraw.mix(th.accentShort, 0xFFFFFFFF, 0.08f + 0.18f * hover);
            int bottom = WheelDraw.mix(th.accentShort, 0xFF07131D, 0.22f - 0.08f * hover);
            d.roundShadow(x, y + 1.5f, w, h, h * 0.5f, 5f, th.shadow);
            d.roundPanel(x, y, w, h, h * 0.5f, top, bottom,
                    WheelDraw.mix(th.accentShort, 0xFFFFFFFF, 0.45f));
            // 暗色主题的主按钮是亮青底配深字；毛玻璃主题的强调色是深蓝，改用白字
            textColor = th.light ? 0xFFFFFFFF : 0xFF06121B;
        } else {
            float r = Math.min(h * 0.5f, h * 0.40f);
            d.roundShadow(x, y + 1.2f, w, h, r, 4f, th.shadow);
            int border = WheelDraw.mix(th.buttonBorder, accent, 0.18f + 0.72f * hover);
            d.roundPanel(x, y, w, h, r, th.buttonTop, th.buttonBottom, border);
            if (hover > 0.01f) {
                d.roundRect(x + 1f, y + 1f, w - 2f, h - 2f, Math.max(0f, r - 1f),
                        WheelDraw.alpha(accent, 0.22f * hover), WheelDraw.alpha(accent, 0.08f * hover));
            }
            if (kind == Kind.SETTING) {
                int cc = WheelDraw.mix(th.textMuted, accent, hover);
                float ccx = x + w - 12.5f;
                d.stroke(ccx - 2.4f, cy - 3.2f, ccx + 0.4f, cy, 1.6f, cc);
                d.stroke(ccx + 0.4f, cy, ccx - 2.4f, cy + 3.2f, 1.6f, cc);
            }
            textColor = WheelDraw.mix(th.text, th.textHot, hover * 0.8f);
            if (!this.active) textColor = th.textMuted;
        }
        d.flush();

        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.font != null) {
            String txt = this.getMessage().getString();
            float avail = w - (kind == Kind.SETTING ? 26f : 14f);
            float tw = mc.font.width(txt);
            int ty = Math.round(cy - mc.font.lineHeight * 0.5f) + (kind == Kind.PRIMARY ? 1 : 0);
            // 浅色毛玻璃底上的深色字不加投影，免得像素字发糊；白字主按钮保留投影
            boolean shadow = !th.light || kind == Kind.PRIMARY;
            if (tw > avail && tw > 0.01f) {
                float fs = Math.max(0.68f, avail / tw);
                var pose = graphics.pose();
                pose.pushPose();
                pose.translate(cx - (kind == Kind.SETTING ? 5f : 0f), ty + mc.font.lineHeight * 0.5f, 0f);
                pose.scale(fs, fs, 1f);
                graphics.drawString(mc.font, txt, -tw * 0.5f, -mc.font.lineHeight * 0.5f, textColor, shadow);
                pose.popPose();
            } else {
                graphics.drawString(mc.font, txt, Math.round(cx - (kind == Kind.SETTING ? 5f : 0f) - tw * 0.5f), ty, textColor, shadow);
            }
        }
    }
}
