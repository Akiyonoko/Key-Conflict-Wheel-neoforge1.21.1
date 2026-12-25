package cn.blockforge.generated.keyconflictwheel.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 总控菜单（默认按 K 打开）：一张居中的圆角面板，沿用轮盘当前风格的色板。
 * 顶部是功能总开关；下面两列是大小／风格、音效／连发、结束长按／复位布局；
 * 再往下是已拉黑按键列表（滚轮滚动，逐条解除或一键清空／恢复默认）；底部是完成按钮与提示。
 * 所有按钮仍是原版 Button（焦点、朗读、点击逻辑不变），只是换成 {@link WheelButton} 的画法。
 */
public final class MasterMenuScreen extends Screen {

    private static final double[] SCALES = {0.7, 0.85, 1.0, 1.2, 1.45};
    private static final String[] SCALE_KEYS = {
            "key_conflict_wheel.menu.scale.xsmall",
            "key_conflict_wheel.menu.scale.small",
            "key_conflict_wheel.menu.scale.mid",
            "key_conflict_wheel.menu.scale.large",
            "key_conflict_wheel.menu.scale.xlarge"};

    private final List<KeyRef> rows = new ArrayList<>();
    private final List<Button> rowButtons = new ArrayList<>();
    /** 当前滚动量（像素），0＝最顶 */
    private int scroll;
    /** 最大可滚动量 */
    private int maxScroll;

    // 布局（init 里算一次，render 用）
    private int cardX, cardY, cardW, cardH;
    private int innerX, innerW, pad;
    private int titleY, listHeaderY, listTop, listBottom, listRowH;
    private int actionsY, hintY, closeY, closeH;

    public MasterMenuScreen() {
        super(Component.translatable("key_conflict_wheel.menu.title"));
    }

    @Override
    protected void init() {
        WheelConfig cfg = WheelConfig.get();
        WheelTheme th = cfg.style().theme();

        rows.clear();
        for (String s : cfg.blacklisted) {
            KeyRef r = KeyRef.deserialize(s);
            if (r != null) rows.add(r);
        }
        rows.sort(Comparator.comparing(r -> r.display().getString()));
        rowButtons.clear();

        // ---------- 版面 ----------
        int W = this.width, H = this.height;
        cardW = Math.min(W - 16, 390);
        cardH = Math.min(H - 12, 436);
        cardX = (W - cardW) / 2;
        cardY = (H - cardH) / 2;
        boolean compact = cardH < 330;
        pad = compact ? 10 : 14;
        int rowH = compact ? 20 : 22;
        int gap = compact ? 3 : 4;
        innerX = cardX + pad;
        innerW = cardW - pad * 2;
        int halfW = (innerW - 6) / 2;
        int rightW = innerW - halfW - 6;

        int y = cardY + (compact ? 7 : 10);
        titleY = y;
        y += compact ? 14 : 16;
        listRowH = compact ? 18 : 20;
        closeH = compact ? 20 : 22;

        // 总开关
        addRenderableWidget(new WheelButton(innerX, y, innerW, rowH, masterLabel(cfg), b -> {
            cfg.masterEnabled = !cfg.masterEnabled;
            cfg.save();
            if (!cfg.masterEnabled) ConflictWheelClient.INSTANCE.stopAllHolds();
            b.setMessage(masterLabel(cfg));
        }, WheelButton.Kind.SETTING, th.info));
        y += rowH + gap;

        // 大小 ｜ 风格
        addRenderableWidget(new WheelButton(innerX, y, halfW, rowH, scaleLabel(cfg), b -> {
            cfg.wheelScale = SCALES[(scaleIndex(cfg) + 1) % SCALES.length];
            cfg.save();
            b.setMessage(scaleLabel(cfg));
        }, WheelButton.Kind.SETTING, th.info));
        addRenderableWidget(new WheelButton(innerX + halfW + 6, y, rightW, rowH, styleLabel(cfg), b -> {
            cfg.cycleStyle();
            b.setMessage(styleLabel(cfg));
            WheelSounds.openMenu();
        }, WheelButton.Kind.SETTING, th.accentStyle));
        y += rowH + gap;

        // 音效 ｜ 连发
        addRenderableWidget(new WheelButton(innerX, y, halfW, rowH, soundLabel(cfg), b -> {
            cfg.soundsEnabled = !cfg.soundsEnabled;
            cfg.save();
            b.setMessage(soundLabel(cfg));
            if (cfg.soundsEnabled) WheelSounds.openMenu();
        }, WheelButton.Kind.SETTING, th.info));
        addRenderableWidget(new WheelButton(innerX + halfW + 6, y, rightW, rowH, repeatLabel(cfg), b -> {
            cfg.longPressRepeat = !cfg.longPressRepeat;
            cfg.save();
            b.setMessage(repeatLabel(cfg));
            WheelSounds.openMenu();
        }, WheelButton.Kind.SETTING, th.info));
        y += rowH + gap;

        // 结束长按 ｜ 复位布局
        addRenderableWidget(new WheelButton(innerX, y, halfW, rowH, holdLabel(), b -> {
            ConflictWheelClient.INSTANCE.stopAllHolds();
            rebuildWidgets();
        }, WheelButton.Kind.ACTION, th.accentHold));
        addRenderableWidget(new WheelButton(innerX + halfW + 6, y, rightW, rowH, layoutLabel(cfg), b -> {
            WheelConfig c = WheelConfig.get();
            c.resetPosition();
            c.resetButtons();
            b.setMessage(layoutLabel(c));
            WheelSounds.openMenu();
        }, WheelButton.Kind.ACTION, th.info));
        y += rowH + gap;

        // ---------- 列表与底部（自底向上排） ----------
        listHeaderY = y;
        y += compact ? 11 : 13;
        listTop = y;

        int padB = compact ? 8 : 14;
        closeY = cardY + cardH - padB - closeH;
        int hintsBlock = 19;
        hintY = closeY - (compact ? 4 : 5) - hintsBlock;
        actionsY = hintY - (compact ? 4 : 5) - rowH;
        listBottom = actionsY - (compact ? 3 : 6);

        int listH = Math.max(0, listBottom - listTop);
        int visibleRows = Math.max(1, listH / listRowH);
        maxScroll = Math.max(0, (rows.size() - visibleRows) * listRowH);
        scroll = Math.max(0, Math.min(scroll, maxScroll));

        for (KeyRef ref : rows) {
            WheelButton rb = new WheelButton(innerX + innerW - 48, 0, 46, listRowH - 2,
                    Component.translatable("key_conflict_wheel.menu.unblacklist"), b -> {
                cfg.unblacklist(ref);
                rebuildWidgets();
            }, WheelButton.Kind.ACTION, th.info);
            addRenderableWidget(rb);
            rowButtons.add(rb);
        }
        applyScroll();

        boolean showClear = !rows.isEmpty();
        boolean showRestore = cfg.hasMissingDefaults();
        boolean both = showClear && showRestore;
        int actionH = compact ? 20 : 22;
        if (showClear) {
            addRenderableWidget(new WheelButton(innerX, actionsY, both ? halfW : innerW, actionH,
                    Component.translatable("key_conflict_wheel.menu.clear_all"), b -> {
                cfg.blacklisted.clear();
                cfg.save();
                scroll = 0;
                rebuildWidgets();
            }, WheelButton.Kind.ACTION, th.danger));
        }
        if (showRestore) {
            addRenderableWidget(new WheelButton(both ? innerX + halfW + 6 : innerX, actionsY,
                    both ? rightW : innerW, actionH,
                    Component.translatable("key_conflict_wheel.menu.restore_defaults"), b -> {
                cfg.restoreDefaults();
                WheelSounds.openMenu();
                rebuildWidgets();
            }, WheelButton.Kind.ACTION, th.success));
        }

        addRenderableWidget(new WheelButton(innerX, closeY, innerW, closeH,
                Component.translatable("key_conflict_wheel.menu.close"), b -> onClose(),
                WheelButton.Kind.PRIMARY, th.accentShort));
    }

    /** 按当前滚动量摆放每一行的"解除"按钮，只显示完整落在可视区里的行 */
    private void applyScroll() {
        for (int i = 0; i < rowButtons.size(); i++) {
            Button b = rowButtons.get(i);
            int y = listTop + i * listRowH - scroll;
            b.setY(y + 1);
            b.visible = y >= listTop && y + listRowH <= listBottom;
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (maxScroll > 0) {
            boolean overList = mouseX >= innerX - 6 && mouseX <= innerX + innerW + 8
                    && mouseY >= listTop - 6 && mouseY <= listBottom + 6;
            if (overList) {
                int next = (int) Math.max(0, Math.min(maxScroll, scroll - scrollY * listRowH));
                if (next != scroll) {
                    scroll = next;
                    applyScroll();
                }
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        WheelTheme th = WheelConfig.get().style().theme();
        // 压暗整屏，颜色带当前风格的底色调
        int dim = (0xD8 << 24) | (th.screenDim & 0x00FFFFFF);
        graphics.fill(0, 0, this.width, this.height, dim);
        // GuiGraphics 在界面里是批量提交的；先把压暗真正画到帧缓冲，再叠加自绘面板，避免顺序错乱
        graphics.flush();

        float tcx = cardX + cardW / 2f;
        WheelDraw d = new WheelDraw(graphics.pose().last().pose());
        d.roundShadow(cardX, cardY + 2, cardW, cardH, 14f, 12f, th.shadow);
        d.roundPanel(cardX, cardY, cardW, cardH, 14f, th.tooltipTop, th.tooltipBottom, th.tooltipBorder);
        d.stroke(tcx - 14f, titleY + 12.5f, tcx + 14f, titleY + 12.5f, 2f, WheelDraw.alpha(th.accentShort, 0.85f));
        if (maxScroll > 0) {
            int trackX = cardX + cardW - pad + 1;
            int trackH = listBottom - listTop;
            int contentH = rows.size() * listRowH;
            int thumbH = Math.max(14, trackH * trackH / Math.max(1, contentH));
            int thumbY = listTop + (trackH - thumbH) * scroll / maxScroll;
            d.roundRect(trackX, listTop, 3f, trackH, 1.5f,
                    WheelDraw.alpha(th.textMuted, 0.22f), WheelDraw.alpha(th.textMuted, 0.22f));
            d.roundRect(trackX, thumbY, 3f, thumbH, 1.5f,
                    WheelDraw.alpha(th.info, 0.75f), WheelDraw.alpha(th.info, 0.75f));
        }
        d.flush();
        graphics.flush();

        // 按钮先画（它们各自带自绘底板），文字最后统一盖上去，避免被后画的半透明层压暗
        super.render(graphics, mouseX, mouseY, partialTick);

        // 标题与列表头（毛玻璃的浅色卡片上：深墨字、不加投影，避免小像素字发糊；暗色玻璃保持亮色标题+投影）
        boolean shadow = !th.light;
        String titleStr = this.title.getString();
        graphics.drawString(this.font, titleStr, Math.round(tcx - this.font.width(titleStr) * 0.5f), titleY,
                th.light ? th.text : th.title, shadow);
        Component header = Component.translatable("key_conflict_wheel.menu.blacklist_header", rows.size());
        graphics.drawString(this.font, header, innerX + 6, listHeaderY, th.textMuted, shadow);
        if (maxScroll > 0) {
            String hint = Component.translatable("key_conflict_wheel.menu.scroll_hint").getString();
            int hw = this.font.width(hint);
            int hx = Math.max(innerX + 6 + this.font.width(header) + 8, innerX + innerW - 4 - hw);
            graphics.drawString(this.font, hint, hx, listHeaderY, WheelDraw.alpha(th.textMuted, 0.8f), shadow);
        }

        // 列表行：只画完整落在可视区里的
        if (rows.isEmpty()) {
            String empty = Component.translatable("key_conflict_wheel.menu.blacklist_empty").getString();
            int ey = listTop + Math.max(0, (listBottom - listTop) / 2 - 4);
            graphics.drawString(this.font, empty, Math.round(innerX + innerW / 2 - this.font.width(empty) * 0.5f), ey, th.textMuted, shadow);
        } else {
            for (int i = 0; i < rows.size(); i++) {
                int y = listTop + i * listRowH - scroll;
                if (y < listTop || y + listRowH > listBottom) continue;
                KeyRef ref = rows.get(i);
                String text = ref.display().getString() + "  (" + ref.type.name() + ")";
                int ty = y + (listRowH - this.font.lineHeight) / 2;
                int dot = Math.max(3, this.font.lineHeight - 5);
                graphics.fill(innerX + 6, y + (listRowH - dot) / 2, innerX + 6 + dot, y + (listRowH - dot) / 2 + dot,
                        WheelDraw.alpha(th.info, 0.7f));
                graphics.drawString(this.font, text, innerX + 16, ty, th.text, shadow);
            }
        }

        // 底部两行提示
        String hint1 = Component.translatable("key_conflict_wheel.menu.hint1",
                ConflictWheelClient.MENU_KEY.getTranslatedKeyMessage()).getString();
        String hint2 = Component.translatable("key_conflict_wheel.menu.hint2").getString();
        drawFitCentered(graphics, hint1, tcx, hintY, innerW - 8, WheelDraw.alpha(th.textMuted, 0.92f), shadow);
        drawFitCentered(graphics, hint2, tcx, hintY + 10, innerW - 8, WheelDraw.alpha(th.textMuted, 0.92f), shadow);
        // 文字批次全部落到最上层
        graphics.flush();
    }

    private void drawFitCentered(GuiGraphics graphics, String text, float cx, int y, float maxW, int color, boolean shadow) {
        float w = this.font.width(text);
        if (w <= maxW || w <= 0.01f) {
            graphics.drawString(this.font, text, cx - w * 0.5f, y, color, shadow);
            return;
        }
        float fs = Math.max(0.62f, maxW / w);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(cx, y, 0f);
        pose.scale(fs, fs, 1f);
        graphics.drawString(this.font, text, -w * 0.5f, 0f, color, shadow);
        pose.popPose();
    }

    // ---------- 标签文案 ----------

    private static Component masterLabel(WheelConfig cfg) {
        return Component.translatable("key_conflict_wheel.menu.master",
                Component.translatable(cfg.masterEnabled ? "key_conflict_wheel.menu.on" : "key_conflict_wheel.menu.off"));
    }

    private static Component soundLabel(WheelConfig cfg) {
        return Component.translatable("key_conflict_wheel.menu.sound",
                Component.translatable(cfg.soundsEnabled ? "key_conflict_wheel.menu.on" : "key_conflict_wheel.menu.off"));
    }

    private static Component repeatLabel(WheelConfig cfg) {
        return Component.translatable("key_conflict_wheel.menu.repeat",
                Component.translatable(cfg.longPressRepeat ? "key_conflict_wheel.menu.on" : "key_conflict_wheel.menu.off"));
    }

    private static Component holdLabel() {
        int n = KeySynth.holdCount();
        return n > 0
                ? Component.translatable("key_conflict_wheel.menu.stop_holds", n)
                : Component.translatable("key_conflict_wheel.menu.no_holds");
    }

    private static Component layoutLabel(WheelConfig cfg) {
        return Component.translatable(cfg.layoutCustomized()
                ? "key_conflict_wheel.menu.layout_custom"
                : "key_conflict_wheel.menu.layout_default");
    }

    private static int scaleIndex(WheelConfig cfg) {
        int best = 2;
        double bestDiff = Double.MAX_VALUE;
        for (int i = 0; i < SCALES.length; i++) {
            double d = Math.abs(cfg.wheelScale - SCALES[i]);
            if (d < bestDiff) {
                bestDiff = d;
                best = i;
            }
        }
        return best;
    }

    private static Component scaleLabel(WheelConfig cfg) {
        return Component.translatable("key_conflict_wheel.menu.scale",
                Component.translatable(SCALE_KEYS[scaleIndex(cfg)]));
    }

    private static Component styleLabel(WheelConfig cfg) {
        return Component.translatable("key_conflict_wheel.menu.style",
                Component.translatable(cfg.style().langKey()));
    }
}
