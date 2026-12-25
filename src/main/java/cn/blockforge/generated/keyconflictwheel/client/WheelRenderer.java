package cn.blockforge.generated.keyconflictwheel.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * 轮盘这一帧长什么样：全部绘制与动画视觉都在这里。
 * 只读 {@link ConflictWheelScreen} 的当前状态和几何，不改任何输入 / 结算状态。
 */
final class WheelRenderer {
    private WheelRenderer() {}

    private static final float TAU = (float) (Math.PI * 2);
    private static final float BASE_ANGLE = (float) (-Math.PI / 2);

    private static final int SLOT_ADJUST = 0;
    private static final int SLOT_STYLE = 1;
    private static final int SLOT_BLACKLIST = 2;
    private static final int SLOT_STOP = 3;
    private static final int SLOT_CONFIRM = 4;
    private static final int SLOT_CENTER = 5;
    private static final int SLOT_CANCEL = 6;
    private static final int SLOT_HANDLE_MOVE = 7;
    private static final int SLOT_HANDLE_SCALE = 8;
    private static final int SLOT_CENTER_HUB = 9;

    private record TipLine(FormattedCharSequence text, int color) {}

    /** 提示框这一帧的全部内容与面板矩形；底板在几何批次里画，文字最后画，重叠的轮盘字直接让位 */
    private static final class TipBox {
        final List<TipLine> lines = new ArrayList<>();
        int x, y, w, h;

        boolean visible() {
            return !lines.isEmpty();
        }

        boolean overlaps(float x0, float y0, float x1, float y1) {
            if (!visible()) return false;
            return x1 >= x - 3f && x0 <= x + w + 3f && y1 >= y - 3f && y0 <= y + h + 3f;
        }

        /** 居中的一段文字（中心 cx、顶边 y、缩放 fs）是否压到了提示框 */
        boolean blocks(Font font, String text, float cx, float y, float fs) {
            if (!visible()) return false;
            float half = font.width(text) * fs * 0.5f + 1f;
            return overlaps(cx - half, y - 1f, cx + half, y + font.lineHeight * fs + 1f);
        }
    }

    private static void textAt(GuiGraphics graphics, Font font, String text, float x, float y, int color, boolean shadow) {
        graphics.drawString(font, text, x, y, color, shadow);
    }

    private static void textSeqAt(GuiGraphics graphics, Font font, FormattedCharSequence text, float x, float y, int color, boolean shadow) {
        graphics.drawString(font, text, x, y, color, shadow);
    }

    private static void textCentered(GuiGraphics graphics, Font font, String text, float cx, float y, int color, boolean shadow) {
        graphics.drawString(font, text, cx - font.width(text) * 0.5f, y, color, shadow);
    }

    /**
     * 居中文字。darkShadow=true 时（毛玻璃主题的白字）只画一层干脆的 (+1,+1) 深色投影，
     * 不再四向描边——像素字很小，四向叠加会糊成一团。
     * shadow 参数只在深色主题（无投影层）时生效。
     */
    private static void textCenteredOutlined(GuiGraphics graphics, Font font, String text, float cx, float y, int color,
                                             boolean darkShadow, boolean shadow) {
        float x = cx - font.width(text) * 0.5f;
        if (darkShadow) {
            graphics.drawString(font, text, x + 1f, y + 1f, 0xB8051018, false);
            graphics.drawString(font, text, x, y, color, false);
        } else {
            graphics.drawString(font, text, x, y, color, shadow);
        }
    }

    static void render(GuiGraphics graphics, ConflictWheelScreen s) {
        WheelLayout g = s.geo;
        WheelFx fx = s.fx;
        WheelTheme th = WheelConfig.get().style().theme();
        // 毛玻璃主题的轮盘本体用亮色辉光（青/暖橙＋柔光），面板文字仍用主题里的深强调色保证可读
        int glowShort = th.light ? 0xFF6FE4FF : th.accentShort;
        int glowHold = th.light ? 0xFFFFB95E : th.accentHold;
        // 帮助卡片的命中圈每帧由这里重新计算（没显示时保持无效）
        s.helpCloseR = 0f;
        s.helpOpenR = 0f;
        Font font = s.uiFont();
        int W = s.width, H = s.height;
        boolean compact = H < 260;
        float dt = fx.dt();
        float appear = fx.appear();
        float scale = 0.93f + 0.07f * fx.introScale();
        float cx = g.cx, cy = g.cy;
        float rHole = g.rHole * scale, rSplitA = g.rSplitA * scale, rSplitB = g.rSplitB * scale, rOuter = g.rOuter * scale;
        int count = s.count;
        float step = TAU / count;
        float base = BASE_ANGLE;

        // ---------- 动画目标 ----------
        boolean[] targetHeld = new boolean[count];
        for (int i = 0; i < count; i++) targetHeld[i] = ConflictWheelClient.isHeld(s.bindings.get(i));
        fx.sectors(count, s::isHot, targetHeld, dt);
        boolean cursorActive = !s.adjustMode && s.sector >= 0 && (s.zone == ConflictWheelScreen.ZONE_SHORT || s.zone == ConflictWheelScreen.ZONE_LONG);
        fx.cursor(cursorActive ? base + (s.sector + 0.5f) * step : 0f, cursorActive, dt);

        // ---------- 压暗 / 局部模糊 ----------
        if (th.light) {
            // 毛玻璃：不压暗全屏，只在轮盘圆形范围内对身后的画面做真实模糊，轮盘以外完全透明
            graphics.flush();
            WheelBlur.render(graphics, s, cx, cy, rOuter, appear);
        } else {
            graphics.fill(0, 0, W, H, WheelDraw.alpha(s.adjustMode ? th.adjustDim : th.screenDim, appear));
            // GuiGraphics 的内容是批量提交的：先把它落到帧缓冲，再画自绘几何，否则会被后落下的底色压暗
            graphics.flush();
        }

        // 这一帧要不要弹提示框、弹在哪里，先算出来：底板进几何批次画，字最后画；
        // 和提示框重叠的轮盘文字直接让位，这样不依赖不同绘制管线之间的先后顺序。
        float labelR = (rHole + rSplitA) * 0.5f;
        float maxW = Math.max(26f, step * labelR * 0.94f - 4f);
        int truncatedIdx = -1;
        for (int i = 0; i < count; i++) {
            if (fx.hot(i) <= 0.5f) continue;
            String full = KeyMods.prefixText(s.mods) + s.bindings.get(i).getDisplayName().getString();
            float wFull = font.width(full);
            if (wFull > maxW) {
                float fs = Math.max(0.72f, maxW / wFull);
                String txt = fitElide(font, full, maxW / fs);
                if (!txt.equals(full)) {
                    truncatedIdx = i;
                    break;
                }
            }
        }
        TipBox tip = buildTooltip(s, th, font, truncatedIdx);

        WheelDraw d = new WheelDraw(graphics.pose().last().pose());

        // 外圈柔和落影：从轮盘边缘向外渐隐的暗晕
        d.sector(cx, cy, rOuter - 2f, rOuter + 30f * scale, 0f, TAU,
                WheelDraw.alpha(th.halo, appear), WheelDraw.alpha(th.halo, 0f));

        // 底盘：中心略亮、边缘更深的玻璃盘
        d.disc(cx, cy, rOuter, WheelDraw.alpha(th.backdropCenter, appear), WheelDraw.alpha(th.backdropEdge, appear));

        float gapIn = Math.min(0.045f, 1.9f / Math.max(8f, (rHole + rSplitA) * 0.5f));
        float gapOut = Math.min(0.045f, 1.9f / Math.max(8f, (rSplitB + rOuter) * 0.5f));
        float bevOff = Math.min(0.010f, step * 0.10f);

        // ---------- 扇区底色 ----------
        for (int i = 0; i < count; i++) {
            float a0 = base + i * step, a1 = a0 + step;
            boolean alt = (i & 1) == 1;
            int ci = alt ? th.innerB : th.innerA;
            int co = alt ? th.outerB : th.outerA;
            d.sector(cx, cy, rHole, rSplitA, a0 + gapIn, a1 - gapIn,
                    WheelDraw.alpha(ci, appear * 0.85f), WheelDraw.alpha(ci, appear * 1.20f));
            d.sector(cx, cy, rSplitB, rOuter, a0 + gapOut, a1 - gapOut,
                    WheelDraw.alpha(co, appear * 1.18f), WheelDraw.alpha(co, appear * 0.86f));
            if (th.bevel) {
                radial(d, cx, cy, rHole, rSplitA, a0 + bevOff, 1.6f, WheelDraw.alpha(0x66FFFFFF, appear));
                radial(d, cx, cy, rHole, rSplitA, a1 - bevOff, 1.6f, WheelDraw.alpha(0x78000000, appear));
                radial(d, cx, cy, rSplitB, rOuter, a0 + bevOff, 1.6f, WheelDraw.alpha(0x55FFFFFF, appear));
                radial(d, cx, cy, rSplitB, rOuter, a1 - bevOff, 1.6f, WheelDraw.alpha(0x6A000000, appear));
            }
        }

        // ---------- 悬停/选中高亮 与 长按中的呼吸光 ----------
        float pulse = 0.68f + 0.32f * (float) Math.sin(fx.time() * TAU / 1.8f);
        for (int i = 0; i < count; i++) {
            float a0 = base + i * step, a1 = a0 + step;
            float hw = fx.hot(i);
            float hd = fx.held(i);
            if (hw > 0.003f && appear > 0.003f) {
                float vis = appear * hw;
                if (s.adjustMode) {
                    int col = th.light ? glowShort : th.info;
                    d.sector(cx, cy, rHole, rSplitA + 0.6f, a0 + gapIn, a1 - gapIn,
                            WheelDraw.alpha(col, 0.10f * vis), WheelDraw.alpha(col, 0.26f * vis));
                    d.sector(cx, cy, rSplitB, rOuter + 0.8f, a0 + gapOut, a1 - gapOut,
                            WheelDraw.alpha(col, 0.07f * vis), WheelDraw.alpha(col, 0.18f * vis));
                } else if (s.zone == ConflictWheelScreen.ZONE_SHORT) {
                    d.sector(cx, cy, rHole, rSplitA + 1.6f * hw, a0 + gapIn, a1 - gapIn,
                            WheelDraw.alpha(glowShort, 0.10f * vis), WheelDraw.alpha(glowShort, 0.52f * vis));
                    d.sector(cx, cy, rSplitB, rOuter, a0 + gapOut, a1 - gapOut,
                            WheelDraw.alpha(glowShort, 0.045f * vis), WheelDraw.alpha(glowShort, 0.13f * vis));
                } else if (s.zone == ConflictWheelScreen.ZONE_LONG) {
                    d.sector(cx, cy, rSplitB, rOuter + 2.0f * hw, a0 + gapOut, a1 - gapOut,
                            WheelDraw.alpha(glowHold, 0.15f * vis), WheelDraw.alpha(glowHold, 0.50f * vis));
                    d.sector(cx, cy, rHole, rSplitA, a0 + gapIn, a1 - gapIn,
                            WheelDraw.alpha(glowHold, 0.04f * vis), WheelDraw.alpha(glowHold, 0.11f * vis));
                }
            }
            if (hd > 0.003f && appear > 0.003f) {
                float glow = hd * (0.55f + 0.45f * pulse);
                float vis = appear * glow;
                d.sector(cx, cy, rSplitB, rOuter + 1.2f, a0 + gapOut, a1 - gapOut,
                        WheelDraw.alpha(glowHold, 0.12f * vis), WheelDraw.alpha(glowHold, 0.40f * vis));
                d.sector(cx, cy, rOuter + 1.2f, rOuter + 9.5f, a0 + gapOut, a1 - gapOut,
                        WheelDraw.alpha(glowHold, 0.24f * vis), WheelDraw.alpha(glowHold, 0f));
                float mid = (a0 + a1) * 0.5f;
                float half = (a1 - a0) * 0.5f - gapOut * 1.3f;
                d.arcStroke(cx, cy, rOuter + 3.0f, 2.0f + 0.8f * glow, mid, half,
                        WheelDraw.alpha(glowHold, (0.55f + 0.40f * pulse) * appear * hd));
            }
        }

        // ---------- 结构环（外缘、内孔边、内/外圈分界） ----------
        d.sector(cx, cy, rOuter - 0.8f, rOuter + 1.0f, 0f, TAU,
                WheelDraw.alpha(th.outerRim, appear), WheelDraw.alpha(th.outerRim, appear));
        d.sector(cx, cy, Math.max(0f, rHole - 0.8f), rHole + 0.9f, 0f, TAU,
                WheelDraw.alpha(th.innerRim, appear), WheelDraw.alpha(th.innerRim, appear));
        float mid = (rSplitA + rSplitB) * 0.5f;
        float sw = th.bevel ? 1.8f : 1.5f;
        d.sector(cx, cy, mid - sw * 0.5f, mid + sw * 0.5f, 0f, TAU,
                WheelDraw.alpha(th.splitLine, appear), WheelDraw.alpha(th.splitLine, appear));

        // ---------- 调整模式参考线 ----------
        if (s.adjustMode) {
            float bx = WheelLayout.baseCx(W), by = WheelLayout.baseCy(H);
            boolean centered = Math.abs(cx - bx) < 2f && Math.abs(cy - by) < 2f;
            int cc = centered ? WheelDraw.alpha(th.text, 0.42f) : WheelDraw.alpha(th.info, 0.9f);
            d.stroke(bx - 8f, by, bx + 8f, by, 1.6f, cc);
            d.stroke(bx, by - 8f, bx, by + 8f, 1.6f, cc);
            d.circle(bx, by, 1.8f, cc);
            d.sector(cx, cy, rOuter + 3.0f * scale, rOuter + 3.8f * scale, 0f, TAU,
                    WheelDraw.alpha(th.info, 0.26f), WheelDraw.alpha(th.info, 0.26f));
        }

        // ---------- 外缘游标弧：松手会落在哪个扇区、哪一圈 ----------
        float cw = fx.cursorWeight();
        if (!s.adjustMode && cw > 0.01f) {
            int cs = s.zone == ConflictWheelScreen.ZONE_LONG ? glowHold : glowShort;
            float span = Math.min(step * 0.30f, 0.42f);
            float ang = fx.cursorAngle();
            d.sector(cx, cy, rOuter + 1.2f, rOuter + 12.5f, ang - span * 1.5f, ang + span * 1.5f,
                    WheelDraw.alpha(cs, 0.26f * cw * appear), WheelDraw.alpha(cs, 0f));
            d.arcStroke(cx, cy, rOuter + 3.6f, 2.6f, ang, span, WheelDraw.alpha(cs, 0.95f * cw * appear));
        }

        // ---------- 中心孔 ----------
        boolean centerHot = !s.adjustMode && s.zone == ConflictWheelScreen.ZONE_CENTER;
        float centerW = fx.hover(SLOT_CENTER_HUB, centerHot, dt);
        float hubR = rHole - 1.3f;
        d.disc(cx, cy, hubR, WheelDraw.alpha(th.centerTop, appear), WheelDraw.alpha(th.centerBottom, appear));
        if (centerW > 0.01f) {
            int ringCol = ConflictWheelClient.holdsOn(s.ref) > 0 ? th.centerDanger : (th.light ? glowShort : th.info);
            d.sector(cx, cy, Math.max(0f, hubR - 1f), hubR + 10f * centerW, 0f, TAU,
                    WheelDraw.alpha(ringCol, 0.30f * centerW * appear), WheelDraw.alpha(ringCol, 0f));
            d.arcStroke(cx, cy, hubR - 0.4f, 2.2f, 0f, (float) Math.PI, WheelDraw.alpha(ringCol, 0.95f * centerW * appear));
        } else {
            d.sector(cx, cy, Math.max(0f, hubR - 1.2f), hubR + 0.3f, 0f, TAU,
                    WheelDraw.alpha(th.centerRim, appear), WheelDraw.alpha(th.centerRim, appear));
        }

        // ---------- 调整模式：× 与被拿起的扇区、移动/缩放把手 ----------
        if (s.adjustMode) {
            for (int i = 0; i < count; i++) {
                float bx = s.crossX(i), by = s.crossY(i);
                float ang = base + (i + 0.5f) * step;
                float ex = cx + (float) Math.cos(ang) * (rOuter + 1.0f);
                float ey = cy + (float) Math.sin(ang) * (rOuter + 1.0f);
                boolean hot = s.hotCross == i;
                d.stroke(ex, ey, bx, by, 1.4f, WheelDraw.alpha(hot ? th.danger : th.textMuted, hot ? 0.85f : 0.32f));
                drawCrossBadge(d, th, bx, by, g.crossSize, hot, appear);
            }

            boolean mvHot = s.hotHandle == 1 || s.dragging;
            float mvW = fx.hover(SLOT_HANDLE_MOVE, mvHot, dt);
            d.stroke(cx + (g.mvx - cx) * 0.55f, cy + (g.mvy - cy) * 0.55f, g.mvx, g.mvy, 1.2f,
                    WheelDraw.alpha(th.info, 0.35f + 0.4f * mvW));
            buttonSurface(d, th, g.mvx, g.mvy, g.hb, mvW, th.info);
            iconMove(d, g.mvx, g.mvy, g.hb * 0.52f, iconInk(th, th.info, mvW));

            boolean scHot = s.hotHandle == 2 || s.scaling;
            float scW = fx.hover(SLOT_HANDLE_SCALE, scHot, dt);
            d.stroke(cx + (g.scx - cx) * 0.55f, cy + (g.scy - cy) * 0.55f, g.scx, g.scy, 1.2f,
                    WheelDraw.alpha(th.accentHold, 0.35f + 0.4f * scW));
            buttonSurface(d, th, g.scx, g.scy, g.hb, scW, th.accentHold);
            iconZoom(d, g.scx, g.scy, g.hb * 0.62f, iconInk(th, th.accentHold, scW));
        }

        // ---------- 提示区 ----------
        // 底部名称条/调整提示不再挂在右下角按钮组的高度上，而是贴着轮盘正下方居中，轮盘拖到哪它跟到哪
        int hintPadY = compact ? 3 : 4;
        int hintLineH = compact ? 10 : 11;
        float hintHPad = compact ? 6f : 10f;
        // 限制成一条小面板：宽度够文字舒展即可，不横贯全屏
        float hintSpan = Math.min(W - 12f, s.adjustMode ? 340f : 300f);
        float hintMaxW = Math.max(60f, hintSpan - hintHPad * 2f);
        List<String> hintLines = new ArrayList<>();
        List<Integer> hintCols = new ArrayList<>();
        int hintBorderAccent = -1;

        // 操作说明（怎么松手、内外圈各是什么）不再铺在底部：收进左上角的小悬浮卡片，左侧放得下才显示
        boolean legendOn = false;
        List<String> legendLines = new ArrayList<>();
        float legendX = 10f, legendY = 10f, legendW = 0f, legendH = 0f;
        final int legendLineH = 10;
        // 说明被关掉后在左上角留一个 "?" 小按钮，点一下可以再打开
        boolean helpChipOn = false;
        final float helpChipX = 15f, helpChipY = 15f, helpChipR = 9f;

        if (s.adjustMode) {
            boolean onCross = s.hotCross >= 0 && s.hotCross < count;
            if (!compact) {
                appendWrapped(hintLines, hintCols, font, Component.translatable("key_conflict_wheel.hint.adjust",
                        (int) (g.cx - WheelLayout.baseCx(W)), (int) (g.cy - WheelLayout.baseCy(H)),
                        (int) Math.round(WheelConfig.get().wheelScale * 100)).getString(), hintMaxW, th.info);
            }
            if (onCross) {
                appendWrapped(hintLines, hintCols, font, Component.translatable("key_conflict_wheel.wheel.unbind_hint",
                        s.bindings.get(s.hotCross).getDisplayName()).getString(), hintMaxW, th.danger);
            } else {
                appendWrapped(hintLines, hintCols, font, Component.translatable("key_conflict_wheel.wheel.adjust_tip").getString(),
                        hintMaxW, th.textMuted);
            }
        } else {
            // 操作说明小卡片（被玩家关掉后改成左上角一个 ? 小按钮）
            if (WheelConfig.get().helpHidden) {
                helpChipOn = true;
            } else {
                // 优先放左侧空白，宽度随左侧空间收缩；左侧被轮盘挤没了就换右侧，
                // 最后兜底放回左上角（哪怕窄一点、高一点也保证任何分辨率/窗口大小都能看到）
                String zones = Component.translatable("key_conflict_wheel.hint.zones").getString();
                float edge = 4f;
                float yTry = 4f;
                float wLeft = Math.min(212f, g.cx - g.rOuter - 6f - edge);
                if (wLeft >= 44f) {
                    List<String> linesTry = wrapText(font, zones, legendWrapWidth(wLeft));
                    float hTry = linesTry.size() * legendLineH + 9f;
                    if (!linesTry.isEmpty() && yTry + hTry <= H - 4f) {
                        legendX = edge;
                        legendY = yTry;
                        legendW = wLeft;
                        legendH = hTry;
                        legendLines = linesTry;
                        legendOn = true;
                    }
                }
                if (!legendOn) {
                    float wRight = Math.min(212f, W - edge - (g.cx + g.rOuter + 6f));
                    if (wRight >= 44f) {
                        List<String> linesTry = wrapText(font, zones, legendWrapWidth(wRight));
                        float hTry = linesTry.size() * legendLineH + 9f;
                        if (!linesTry.isEmpty() && yTry + hTry <= H - 4f) {
                            legendX = W - edge - wRight;
                            legendY = yTry;
                            legendW = wRight;
                            legendH = hTry;
                            legendLines = linesTry;
                            legendOn = true;
                        }
                    }
                }
                if (!legendOn) {
                    legendX = edge;
                    legendY = yTry;
                    legendW = Math.max(44f, Math.min(212f, W - edge * 2f));
                    legendLines = wrapText(font, zones, legendWrapWidth(legendW));
                    legendH = legendLines.size() * legendLineH + 9f;
                    legendOn = !legendLines.isEmpty();
                }
            }
            // 底部只留当前选中的快捷键名称与来源（分类），分两行显示，不再用小圆点串起来
            if (s.sector >= 0 && s.sector < count
                    && (s.zone == ConflictWheelScreen.ZONE_SHORT || s.zone == ConflictWheelScreen.ZONE_LONG)) {
                KeyMapping m = s.bindings.get(s.sector);
                appendWrapped(hintLines, hintCols, font, m.getDisplayName().getString(), hintMaxW, th.text);
                appendWrapped(hintLines, hintCols, font, Component.translatable(m.getCategory()).getString(), hintMaxW, th.textMuted);
                hintBorderAccent = s.zone == ConflictWheelScreen.ZONE_LONG ? th.accentHold : th.accentShort;
            }
        }
        boolean pillOn = !hintLines.isEmpty();
        float pillH = 0f, pillW = 0f, pillX = 0f, pillY = 0f, pillRadius = 0f;
        if (pillOn) {
            float maxHintLineW = 1f;
            for (String hl : hintLines) maxHintLineW = Math.max(maxHintLineW, font.width(hl));
            pillH = hintPadY * 2f + (hintLines.size() - 1) * hintLineH + font.lineHeight;
            pillW = Math.min(hintSpan, maxHintLineW + hintHPad * 2f);
            pillX = g.cx - pillW * 0.5f;
            float gapY = compact ? 4f : 6f;
            float belowY = g.cy + g.rOuter + gapY;
            float aboveY = g.cy - g.rOuter - gapY - pillH;
            if (belowY + pillH <= H - 4f) {
                pillY = belowY;                 // 轮盘正下方（首选）
            } else if (aboveY >= 4f) {
                pillY = aboveY;                 // 轮盘贴底时改放正上方
            } else {
                pillY = Math.max(4f, Math.min(belowY, H - pillH - 4f));
            }
            // 和右下角那排按钮在同一高度重叠时，把提示条往左让到按钮排左侧，不盖住按钮
            float rowTop = g.byc - g.bs - 2f, rowBottom = g.byc + g.bs + 2f;
            // 调整模式右侧只画目标与确认两颗（最左是 g.mxc），普通模式左端是移动轮盘的按钮 g.axc
            float rowLeft = (s.adjustMode ? g.mxc : g.axc) - g.bs - 2f;
            float rowRight = g.bxc + g.bs + 2f;
            if (pillY < rowBottom && pillY + pillH > rowTop && pillX + pillW > rowLeft && pillX < rowRight) {
                float leftOption = rowLeft - pillW - 2f;
                if (leftOption >= 4f) pillX = leftOption;
            }
            pillX = Math.max(4f, Math.min(pillX, W - pillW - 4f));
            pillRadius = Math.min(9f, pillH * 0.42f);
            int border = hintBorderAccent >= 0 ? WheelDraw.mix(th.hintBorder, hintBorderAccent, 0.55f) : th.hintBorder;
            d.roundShadow(pillX, pillY + 1f, pillW, pillH, pillRadius, 4f, th.shadow);
            d.roundPanel(pillX, pillY, pillW, pillH, pillRadius,
                    WheelDraw.alpha(th.hintFill, 0.60f * appear), WheelDraw.alpha(th.hintFill, appear),
                    WheelDraw.alpha(border, appear));
        }
        if (legendOn) {
            d.roundShadow(legendX, legendY + 1f, legendW, legendH, 7f, 4f, th.shadow);
            d.roundPanel(legendX, legendY, legendW, legendH, 7f,
                    WheelDraw.alpha(th.hintFill, 0.62f * appear), WheelDraw.alpha(th.hintFill, appear),
                    WheelDraw.alpha(th.hintBorder, appear));
            // 卡片右上角的关闭 × 小圆钮
            float cbx = legendX + legendW - 10f;
            float cby = legendY + 10f;
            float cbr = 5.5f;
            boolean hov = isNear((float) s.lastMouseX, (float) s.lastMouseY, cbx, cby, cbr + 2.5f);
            int cborder = WheelDraw.mix(th.hintBorder, th.info, hov ? 0.85f : 0.30f);
            d.circle(cbx, cby, cbr + 0.6f, WheelDraw.alpha(cborder, appear));
            d.circle(cbx, cby, cbr - 0.5f, WheelDraw.alpha(WheelDraw.mix(th.buttonTop, th.buttonBottom, 0.5f), appear));
            int cink = WheelDraw.mix(th.text, th.info, hov ? 0.75f : 0f);
            float k = 2.4f;
            d.stroke(cbx - k, cby - k, cbx + k, cby + k, 1.5f, WheelDraw.alpha(cink, appear));
            d.stroke(cbx - k, cby + k, cbx + k, cby - k, 1.5f, WheelDraw.alpha(cink, appear));
            s.helpCloseX = cbx;
            s.helpCloseY = cby;
            s.helpCloseR = cbr + 1.5f;
        }
        if (helpChipOn) {
            boolean hov = isNear((float) s.lastMouseX, (float) s.lastMouseY, helpChipX, helpChipY, helpChipR + 2.5f);
            int border = WheelDraw.mix(th.hintBorder, th.info, hov ? 0.85f : 0.30f);
            d.roundShadow(helpChipX - helpChipR, helpChipY - helpChipR + 1f, helpChipR * 2f, helpChipR * 2f, helpChipR, 3f, th.shadow);
            d.roundPanel(helpChipX - helpChipR, helpChipY - helpChipR, helpChipR * 2f, helpChipR * 2f, helpChipR,
                    th.buttonTop, th.buttonBottom, border);
            s.helpOpenX = helpChipX;
            s.helpOpenY = helpChipY;
            s.helpOpenR = helpChipR + 1.5f;
        }

        // ---------- 按钮（压在提示底板之上；只有图标，名称与说明走悬停提示框） ----------
        boolean holdsAny = ConflictWheelClient.holdsOn(s.ref) > 0;
        float hwAdjust = fx.hover(SLOT_ADJUST, s.inAdjustButton(s.lastMouseX, s.lastMouseY), dt);
        float hwStyle = fx.hover(SLOT_STYLE, s.inStyleButton(s.lastMouseX, s.lastMouseY), dt);
        float hwBlack = fx.hover(SLOT_BLACKLIST, s.inBlacklistButton(s.lastMouseX, s.lastMouseY), dt);
        float hwStop = fx.hover(SLOT_STOP, s.inStopButton(s.lastMouseX, s.lastMouseY), dt);
        float hwConfirm = fx.hover(SLOT_CONFIRM, s.inConfirmButton(s.lastMouseX, s.lastMouseY), dt);
        float hwCenter = fx.hover(SLOT_CENTER, s.inCenterButton(s.lastMouseX, s.lastMouseY), dt);
        float hwCancel = fx.hover(SLOT_CANCEL, s.inCancelButton(s.lastMouseX, s.lastMouseY), dt);

        if (!s.adjustMode) {
            buttonSurface(d, th, g.axc, g.cyc, g.bs, hwAdjust, th.info);
            iconMove(d, g.axc, g.cyc, g.bs * 0.44f, iconInk(th, th.info, hwAdjust));

            buttonSurface(d, th, g.stx, g.byc, g.bs, hwStyle, th.accentStyle);
            iconHalf(d, g.stx, g.byc, g.bs * 0.42f, iconInk(th, th.accentStyle, hwStyle));

            buttonSurface(d, th, g.bxc, g.byc, g.bs, hwBlack, th.danger);
            iconBan(d, g.bxc, g.byc, g.bs * 0.40f, iconInk(th, th.danger, hwBlack));

            if (holdsAny) {
                buttonSurface(d, th, g.sxc, g.syc, g.bs, hwStop, th.accentHold);
                iconStop(d, g.sxc, g.syc, g.bs * 0.34f, iconInk(th, th.accentHold, hwStop));
            }
        } else {
            buttonSurface(d, th, g.bxc, g.byc, g.bs, hwConfirm, th.success);
            iconCheck(d, g.bxc, g.byc, g.bs * 0.42f, iconInk(th, th.success, hwConfirm), 2.4f);

            buttonSurface(d, th, g.sxc, g.syc, g.bs, hwCancel, th.text);
            iconX(d, g.sxc, g.syc, g.bs * 0.38f, WheelDraw.mix(WheelDraw.alpha(th.text, 0.85f), th.textHot, hwCancel), 2.2f);

            buttonSurface(d, th, g.mxc, g.cyc, g.bs, hwCenter, th.info);
            iconTarget(d, g.mxc, g.cyc, g.bs * 0.44f, iconInk(th, th.info, hwCenter));
        }

        // 提示框底板与连线放在这一批几何的最后（最上层）；它的文字等所有轮盘字画完再画
        if (tip.visible()) {
            if (s.reorderFrom >= 0 && s.reorderFrom < count) {
                float connMid = base + (s.reorderFrom + 0.5f) * step;
                float ex = cx + (float) Math.cos(connMid) * rOuter;
                float ey = cy + (float) Math.sin(connMid) * rOuter;
                d.stroke(ex, ey, (float) s.lastMouseX, (float) s.lastMouseY, 1.4f, WheelDraw.alpha(th.info, 0.7f));
            }
            d.roundShadow(tip.x, tip.y, tip.w, tip.h, 6f, 5f, th.shadow);
            d.roundPanel(tip.x, tip.y, tip.w, tip.h, 6f, th.tooltipTop, th.tooltipBottom, th.tooltipBorder);
        }
        d.flush();

        // ---------- 文字层（与提示框重叠的文字一律不画，让提示框保持干净） ----------
        String titleStr = s.uiTitle().getString();
        if (!compact && ConflictWheelClient.holdsOn(s.ref) == 0 && !tip.blocks(font, titleStr, W * 0.5f, 10f, 1f)) {
            textCenteredOutlined(graphics, font, titleStr, W * 0.5f, 10f, WheelDraw.alpha(th.title, appear), th.light, !th.light);
        }

        for (int i = 0; i < count; i++) {
            float ang = base + (i + 0.5f) * step;
            float lx = cx + (float) Math.cos(ang) * labelR;
            float ly = cy + (float) Math.sin(ang) * labelR;
            String full = KeyMods.prefixText(s.mods) + s.bindings.get(i).getDisplayName().getString();
            float wFull = font.width(full);
            float fs = 1f;
            String txt = full;
            if (wFull > maxW) {
                fs = Math.max(0.72f, maxW / wFull);
                txt = fitElide(font, full, maxW / fs);
            }
            float hw = fx.hot(i);
            float hd = fx.held(i);
            int col;
            if (th.light) {
                // 毛玻璃：透明底上的白字 + 深色描边；长按中的扇区文字微微染暖
                col = WheelDraw.alpha(0xFFFFFFFF, appear);
                col = WheelDraw.mix(col, WheelDraw.alpha(0xFFFFE2B0, appear), hd * 0.65f);
            } else {
                col = WheelDraw.mix(WheelDraw.alpha(th.text, 0.88f * appear), WheelDraw.alpha(th.textHot, appear), hw);
                col = WheelDraw.mix(col, WheelDraw.alpha(th.accentHold, appear), hd * 0.55f);
            }
            float ty = ly - font.lineHeight * fs * 0.5f;
            if (tip.blocks(font, txt, lx, ty, fs)) continue;
            if (fs < 0.999f) {
                var pose = graphics.pose();
                pose.pushPose();
                pose.translate(lx, ty, 0f);
                pose.scale(fs, fs, 1f);
                textCenteredOutlined(graphics, font, txt, 0f, 0f, col, th.light, !th.light);
                pose.popPose();
            } else {
                textCenteredOutlined(graphics, font, txt, lx, ty, col, th.light, !th.light);
            }
        }

        // 中心：键名 + 当前状态
        int held = ConflictWheelClient.holdsOn(s.ref);
        String sub;
        int subCol;
        if (s.adjustMode) {
            sub = Component.translatable("key_conflict_wheel.wheel.adjusting", count).getString();
            subCol = th.light ? 0xFFEAF6FF : th.info;
        } else if (held > 0) {
            sub = Component.translatable("key_conflict_wheel.wheel.holding_n", held).getString();
            subCol = th.light ? glowHold : th.accentHold;
        } else {
            sub = Component.translatable("key_conflict_wheel.wheel.count", count).getString();
            subCol = th.light ? 0xFFEAF2F9 : th.textMuted;
        }
        float hubMax = Math.max(20f, (rHole - 2f) * 1.72f);
        String keyName = s.ref.display().getString();
        int keyCol = th.light ? WheelDraw.alpha(0xFFFFFFFF, appear) : WheelDraw.alpha(th.textHot, appear);
        // 中心孔很小的时候只显示键名；状态行放不下就不画，免得伸出去压到扇区文字（底部提示里仍有状态）
        if (font.width(sub) <= hubMax) {
            drawFitIfClear(graphics, font, tip, keyName, cx, cy - 11f, hubMax, keyCol, th.light, !th.light);
            drawFitIfClear(graphics, font, tip, sub, cx, cy + 1f, hubMax, WheelDraw.alpha(subCol, appear), th.light, !th.light);
        } else {
            drawFitIfClear(graphics, font, tip, keyName, cx, cy - font.lineHeight * 0.5f, hubMax, keyCol, th.light, !th.light);
        }

        // 调整模式只在缩放把手下面留一个百分比读数，其余说明走悬停提示框
        if (s.adjustMode) {
            float scW = fx.hover(SLOT_HANDLE_SCALE, s.hotHandle == 2 || s.scaling, dt);
            String pct = (int) Math.round(WheelConfig.get().wheelScale * 100) + "%";
            int pctY = Math.round(g.scy + g.hb + 10f);
            int half = font.width(pct) / 2;
            int tx = Math.max(half + 2, Math.min(Math.round(g.scx), W - half - 2));
            if (!tip.blocks(font, pct, tx, pctY, 1f)) {
                int pctCol = th.light ? WheelDraw.mix(WheelDraw.alpha(0xFFFFFFFF, 0.92f), glowHold, scW)
                        : WheelDraw.mix(th.textMuted, th.accentHold, scW);
                drawClamped(graphics, font, W, pct, g.scx, pctY, pctCol, th.light, !th.light);
            }
        }

        // 左上角的操作说明小卡片 / 关掉后的 ? 小按钮
        if (legendOn && !tip.overlaps(legendX, legendY, legendX + legendW, legendY + legendH)) {
            for (int i = 0; i < legendLines.size(); i++) {
                graphics.drawString(font, legendLines.get(i), legendX + 7f, legendY + 4f + i * legendLineH,
                        WheelDraw.alpha(th.text, appear), !th.light);
            }
        }
        if (helpChipOn && !tip.blocks(font, "?", helpChipX, helpChipY - font.lineHeight * 0.5f, 1f)) {
            textCenteredOutlined(graphics, font, "?", helpChipX, helpChipY - font.lineHeight * 0.5f,
                    th.light ? th.text : th.textHot, false, !th.light);
        }

        // 底部：只有当前选中的快捷键名称与来源（或调整模式的短提示）
        if (pillOn) {
            float hintTextMaxW = Math.max(40f, pillW - hintHPad * 2f);
            for (int i = 0; i < hintLines.size(); i++) {
                drawFitIfClear(graphics, font, tip, hintLines.get(i), pillX + pillW * 0.5f,
                        pillY + hintPadY + i * hintLineH, hintTextMaxW, WheelDraw.alpha(hintCols.get(i), appear), false, !th.light);
            }
        }

        // ---------- 提示框文字：最后画（底板此前的几何批次已经落地），不会再被别的字挡住 ----------
        if (tip.visible()) {
            int padX = 6, padY = 4, lh = font.lineHeight + 2;
            int ty = tip.y + padY;
            for (TipLine line : tip.lines) {
                graphics.drawString(font, line.text(), tip.x + padX, ty, line.color(), !th.light);
                ty += lh;
            }
        }
    }

    // ================================================================ 形状辅助

    private static void radial(WheelDraw d, float cx, float cy, float r0, float r1, float angle, float width, int color) {
        float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
        d.stroke(cx + c * r0, cy + s * r0, cx + c * r1, cy + s * r1, width, color);
    }

    /** 提示句的语义色：暗色主题直接用亮色；浅色底（毛玻璃）换成同主题的深强调色，保证在浅底上读得清 */
    private static int intentColor(WheelTheme th, int raw) {
        if (!th.light) return raw;
        if (raw == 0xFF7FE3A6) return th.success;
        if (raw == 0xFFFFC86B) return th.accentHold;
        if (raw == 0xFFFF9B6E) return WheelDraw.mix(th.accentHold, th.danger, 0.45f);
        if (raw == 0xFFFF8C9C) return th.danger;
        return th.textMuted;
    }

    private static int iconInk(WheelTheme th, int accent, float hw) {
        if (th.light) {
            // 浅色按钮底：常态用带一点强调色的深墨，悬停时直接换成强调色
            return WheelDraw.mix(WheelDraw.mix(th.text, accent, 0.30f), accent, hw * 0.70f);
        }
        int base = WheelDraw.mix(WheelDraw.alpha(th.text, 0.84f), accent, 0.35f);
        return WheelDraw.mix(base, WheelDraw.alpha(WheelDraw.mix(accent, 0xFFFFFFFF, 0.35f), 1f), hw * 0.75f);
    }

    private static void buttonSurface(WheelDraw d, WheelTheme th, float cx, float cy, float half, float hw, int accent) {
        float x = cx - half, y = cy - half, size = half * 2f;
        float r = Math.max(4f, half * 0.40f);
        float spread = Math.min(6f, Math.max(3f, half * 0.22f));
        d.roundShadow(x + 0.8f, y + 1.6f, size - 1.6f, size - 1.6f, r, spread, th.shadow);
        int border = WheelDraw.mix(th.buttonBorder, accent, 0.25f + 0.65f * hw);
        d.roundPanel(x + 0.8f, y + 0.8f, size - 1.6f, size - 1.6f, r, th.buttonTop, th.buttonBottom, border);
        if (hw > 0.004f) {
            d.roundRect(x + 1.8f, y + 1.8f, size - 3.6f, size - 3.6f, Math.max(0f, r - 1.2f),
                    WheelDraw.alpha(accent, 0.20f * hw), WheelDraw.alpha(accent, 0.08f * hw));
            // 顶部一道细亮边，像按钮微微浮起来
            d.stroke(x + r, y + 2.4f, x + size - r, y + 2.4f, 1.0f, WheelDraw.alpha(accent, 0.50f * hw));
        }
    }

    private static void drawCrossBadge(WheelDraw d, WheelTheme th, float x, float y, float cs, boolean hot, float appear) {
        float r = cs * 1.12f;
        if (hot) d.sector(x, y, r, r + cs * 1.6f, 0f, TAU, WheelDraw.alpha(th.danger, 0.32f * appear), WheelDraw.alpha(th.danger, 0f));
        int top = WheelDraw.mix(th.buttonTop, th.danger, hot ? 0.55f : 0.18f);
        int bot = WheelDraw.mix(th.buttonBottom, th.danger, hot ? 0.42f : 0.10f);
        int border = WheelDraw.mix(th.buttonBorder, th.danger, hot ? 0.90f : 0.35f);
        d.roundPanel(x - r, y - r, r * 2f, r * 2f, r, top, bot, border);
        int ink = WheelDraw.mix(th.text, th.danger, hot ? 0.45f : 0.12f);
        float k = cs * 0.46f;
        float w = Math.max(1.8f, cs * 0.28f);
        d.stroke(x - k, y - k, x + k, y + k, w, ink);
        d.stroke(x - k, y + k, x + k, y - k, w, ink);
    }

    private static void iconMove(WheelDraw d, float x, float y, float k, int color) {
        float a = k * 0.38f;
        float w = Math.max(1.4f, k * 0.19f);
        d.stroke(x - k, y, x + k, y, w, color);
        d.stroke(x, y - k, x, y + k, w, color);
        d.stroke(x + k, y, x + k - a, y - a, w, color);
        d.stroke(x + k, y, x + k - a, y + a, w, color);
        d.stroke(x - k, y, x - k + a, y - a, w, color);
        d.stroke(x - k, y, x - k + a, y + a, w, color);
        d.stroke(x, y + k, x - a, y + k - a, w, color);
        d.stroke(x, y + k, x + a, y + k - a, w, color);
        d.stroke(x, y - k, x - a, y - k + a, w, color);
        d.stroke(x, y - k, x + a, y - k + a, w, color);
    }

    private static void iconHalf(WheelDraw d, float x, float y, float k, int color) {
        d.arcStroke(x, y, k, 1.8f, 0f, (float) Math.PI, color);
        d.sector(x, y, 0f, Math.max(1f, k - 1.7f), (float) (-Math.PI / 2), (float) (Math.PI / 2), color, color);
    }

    private static void iconBan(WheelDraw d, float x, float y, float k, int color) {
        d.arcStroke(x, y, k, 1.8f, 0f, (float) Math.PI, color);
        float a = 0.70f;
        d.stroke(x - k * a, y - k * a, x + k * a, y + k * a, 1.9f, color);
    }

    private static void iconCheck(WheelDraw d, float x, float y, float k, int color, float w) {
        d.stroke(x - k, y + k * 0.05f, x - k * 0.28f, y + k * 0.72f, w, color);
        d.stroke(x - k * 0.28f, y + k * 0.72f, x + k, y - k * 0.70f, w, color);
    }

    private static void iconX(WheelDraw d, float x, float y, float k, int color, float w) {
        d.stroke(x - k, y - k, x + k, y + k, w, color);
        d.stroke(x - k, y + k, x + k, y - k, w, color);
    }

    private static void iconStop(WheelDraw d, float x, float y, float k, int color) {
        d.roundRect(x - k, y - k, k * 2f, k * 2f, k * 0.36f, color, color);
    }

    private static void iconTarget(WheelDraw d, float x, float y, float k, int color) {
        d.arcStroke(x, y, k * 0.66f, 1.8f, 0f, (float) Math.PI, color);
        d.circle(x, y, Math.max(1.4f, k * 0.16f), color);
        float in = k * 0.86f, out = k * 1.10f;
        d.stroke(x - out, y, x - in, y, 1.8f, color);
        d.stroke(x + in, y, x + out, y, 1.8f, color);
        d.stroke(x, y - out, x, y - in, 1.8f, color);
        d.stroke(x, y + in, x, y + out, 1.8f, color);
    }

    private static void iconZoom(WheelDraw d, float x, float y, float k, int color) {
        float r = k * 0.58f;
        float px = x - k * 0.16f, py = y - k * 0.16f;
        d.arcStroke(px, py, r, 1.8f, 0f, (float) Math.PI, color);
        d.stroke(px + r * 0.70f, py + r * 0.70f, x + k * 0.92f, y + k * 0.92f, 2.2f, color);
        d.stroke(px - r * 0.52f, py, px + r * 0.52f, py, 1.7f, color);
        d.stroke(px, py - r * 0.52f, px, py + r * 0.52f, 1.7f, color);
    }

    // ================================================================ 文字辅助

    private static boolean isNear(float mx, float my, float x, float y, float r) {
        float dx = mx - x, dy = my - y;
        return dx * dx + dy * dy <= r * r;
    }

    /** 帮助卡片里文字可用宽度：右上角留出关闭 × 的位置 */
    private static float legendWrapWidth(float cardW) {
        return Math.max(10f, cardW - 12f - (cardW >= 100f ? 16f : 12f));
    }

    /** 按宽度折行：英文优先在空格处断开，中文等无空格文本按字符断开 */
    private static List<String> wrapText(Font font, String text, float maxW) {
        List<String> out = new ArrayList<>();
        for (String paragraph : text.split("\\n", -1)) {
            String rest = paragraph.strip();
            while (!rest.isEmpty() && font.width(rest) > maxW) {
                int fit = rest.length();
                while (fit > 1 && font.width(rest.substring(0, fit)) > maxW) fit--;
                int space = rest.lastIndexOf(' ', fit);
                int cut = space > fit / 2 ? space : fit;
                String line = rest.substring(0, cut).stripTrailing();
                if (!line.isEmpty()) out.add(line);
                rest = rest.substring(cut).stripLeading();
            }
            if (!rest.isEmpty()) out.add(rest);
        }
        return out;
    }

    private static void appendWrapped(List<String> lines, List<Integer> colors, Font font, String text, float maxW, int color) {
        for (String line : wrapText(font, text, maxW)) {
            lines.add(line);
            colors.add(color);
        }
    }

    private static String fitElide(Font font, String s, float maxW) {
        if (font.width(s) <= maxW) return s;
        String out = s;
        while (!out.isEmpty() && font.width(out + "…") > maxW) {
            out = out.substring(0, out.length() - 1);
        }
        return out.isEmpty() ? "…" : out + "…";
    }

    private static float fitScale(Font font, String text, float maxW) {
        float w = font.width(text);
        if (w <= maxW || w <= 0.01f) return 1f;
        return Math.max(0.45f, maxW / w);
    }

    private static void drawFit(GuiGraphics graphics, Font font, String text, float cx, float y, float maxW, int color,
                                boolean darkShadow, boolean shadow) {
        float fs = fitScale(font, text, maxW);
        if (fs >= 0.999f) {
            textCenteredOutlined(graphics, font, text, cx, y, color, darkShadow, shadow);
            return;
        }
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(cx, y, 0f);
        pose.scale(fs, fs, 1f);
        textCenteredOutlined(graphics, font, text, 0f, 0f, color, darkShadow, shadow);
        pose.popPose();
    }

    /** 画自动缩放的居中文字；若会压到提示框就不画 */
    private static void drawFitIfClear(GuiGraphics graphics, Font font, TipBox tip, String text,
                                       float cx, float y, float maxW, int color, boolean darkShadow, boolean shadow) {
        float fs = fitScale(font, text, maxW);
        if (tip.blocks(font, text, cx, y, fs)) return;
        drawFit(graphics, font, text, cx, y, maxW, color, darkShadow, shadow);
    }

    private static void drawClamped(GuiGraphics graphics, Font font, int screenW, String text, float x, int y, int color,
                                    boolean darkShadow, boolean shadow) {
        int half = font.width(text) / 2;
        int tx = Math.max(half + 2, Math.min(Math.round(x), screenW - half - 2));
        textCenteredOutlined(graphics, font, text, tx, y, color, darkShadow, shadow);
    }

    // ================================================================ 提示框

    private static void addTip(List<TipLine> lines, Component c, int color) {
        lines.add(new TipLine(c.getVisualOrderText(), color));
    }

    private static void addWrapped(List<TipLine> lines, Font font, Component c, int maxW, int color) {
        for (FormattedCharSequence seq : font.split(c, maxW)) lines.add(new TipLine(seq, color));
    }

    private static TipBox buildTooltip(ConflictWheelScreen s, WheelTheme th, Font font, int truncatedIdx) {
        int count = s.count;
        TipBox tip = new TipBox();
        List<TipLine> lines = tip.lines;
        int maxTextW = Math.min(170, s.width - 50);

        if (s.reorderFrom >= 0 && s.reorderFrom < count) {
            KeyMapping m = s.bindings.get(s.reorderFrom);
            addTip(lines, Component.translatable("key_conflict_wheel.wheel.tip_reorder_now"), th.info);
            addWrapped(lines, font, m.getDisplayName(), 150, th.text);
            addTip(lines, Component.translatable("key_conflict_wheel.wheel.tip_reorder_pos", s.reorderFrom + 1, count), th.textMuted);
        } else if (s.hudDragging) {
            // 显示相对新默认位置的当前像素偏移，方便拖回原位
            int dx = Math.round(s.geo.bxc - WheelLayout.hudDefaultX(s.width, s.geo.bs));
            int dy = Math.round(s.geo.byc - WheelLayout.hudDefaultY(s.height, s.geo.bs));
            addTip(lines, Component.translatable("key_conflict_wheel.wheel.tip_dragging"), th.info);
            addWrapped(lines, font, Component.translatable("key_conflict_wheel.wheel.tip_drag_offset", dx, dy), maxTextW, th.textMuted);
        } else if (s.adjustMode) {
            if (!(s.dragging || s.scaling)) {
                if (s.inConfirmButton(s.lastMouseX, s.lastMouseY)) {
                    addTip(lines, Component.translatable("key_conflict_wheel.wheel.tip_confirm"), th.success);
                } else if (s.inCancelButton(s.lastMouseX, s.lastMouseY)) {
                    addTip(lines, Component.translatable("key_conflict_wheel.wheel.tip_cancel"), th.textMuted);
                } else if (s.inCenterButton(s.lastMouseX, s.lastMouseY)) {
                    addTip(lines, Component.translatable("key_conflict_wheel.wheel.tip_center"), th.info);
                } else if (s.hotHandle == 1) {
                    addTip(lines, Component.translatable("key_conflict_wheel.wheel.handle_move"), th.info);
                    addTip(lines, Component.translatable("key_conflict_wheel.wheel.tip_handle_move"), th.textMuted);
                } else if (s.hotHandle == 2) {
                    addTip(lines, Component.translatable("key_conflict_wheel.wheel.handle_scale"), th.accentHold);
                    addTip(lines, Component.translatable("key_conflict_wheel.wheel.tip_handle_scale",
                            (int) Math.round(WheelConfig.get().wheelScale * 100)), th.textMuted);
                } else {
                    int idx = s.hotCross >= 0 ? s.hotCross : s.hoverSector;
                    if (idx >= 0 && idx < count) {
                        KeyMapping m = s.bindings.get(idx);
                        if (s.hotCross >= 0) {
                            addTip(lines, Component.translatable("key_conflict_wheel.wheel.tip_unbind"), th.danger);
                        } else {
                            addTip(lines, Component.translatable("key_conflict_wheel.wheel.tip_reorder", idx + 1, count), th.info);
                        }
                        addWrapped(lines, font, m.getDisplayName(), maxTextW, th.text);
                        addWrapped(lines, font, Component.translatable("key_conflict_wheel.wheel.tip_category",
                                Component.translatable(m.getCategory())), maxTextW, th.textMuted);
                        if (ConflictWheelClient.isHeld(m)) {
                            addTip(lines, Component.translatable("key_conflict_wheel.wheel.tip_holding"), th.accentHold);
                        }
                    }
                }
            }
        } else if (WheelConfig.get().helpHidden
                && isNear((float) s.lastMouseX, (float) s.lastMouseY, 15f, 15f, 12f)) {
            addTip(lines, Component.translatable("key_conflict_wheel.wheel.tip_help_show"), th.info);
        } else {
            String head = null, body = null;
            int headCol = th.info;
            if (s.inBlacklistButton(s.lastMouseX, s.lastMouseY)) {
                head = "key_conflict_wheel.wheel.blacklist_btn"; body = "key_conflict_wheel.wheel.tip_blacklist"; headCol = th.danger;
            } else if (s.inAdjustButton(s.lastMouseX, s.lastMouseY)) {
                head = "key_conflict_wheel.wheel.adjust_btn"; body = "key_conflict_wheel.wheel.tip_adjust"; headCol = th.info;
            } else if (s.inStyleButton(s.lastMouseX, s.lastMouseY)) {
                head = "key_conflict_wheel.wheel.style_btn"; body = "key_conflict_wheel.wheel.tip_style"; headCol = th.accentStyle;
            } else if (s.inStopButton(s.lastMouseX, s.lastMouseY)) {
                head = "key_conflict_wheel.wheel.stop_btn"; body = "key_conflict_wheel.wheel.tip_stop"; headCol = th.accentHold;
            }
            if (head != null) {
                addTip(lines, Component.translatable(head), headCol);
                addWrapped(lines, font, Component.translatable(body), Math.min(160, s.width - 50), th.textMuted);
                if (!s.inStopButton(s.lastMouseX, s.lastMouseY)) {
                    addTip(lines, Component.translatable("key_conflict_wheel.wheel.tip_drag_buttons"), th.info);
                }
            } else if (truncatedIdx >= 0 && truncatedIdx < count) {
                KeyMapping m = s.bindings.get(truncatedIdx);
                addWrapped(lines, font, m.getDisplayName(), maxTextW, th.text);
                addWrapped(lines, font, Component.translatable("key_conflict_wheel.wheel.tip_category",
                        Component.translatable(m.getCategory())), maxTextW, th.textMuted);
            }
        }

        if (lines.isEmpty()) return tip;

        int maxW = 0;
        for (TipLine line : lines) maxW = Math.max(maxW, font.width(line.text()));
        int padX = 6, padY = 4;
        int lh = font.lineHeight + 2;
        int tipW = maxW + padX * 2;
        int tipH = lines.size() * lh + padY * 2 - 2;
        int mx = (int) s.lastMouseX, my = (int) s.lastMouseY;
        int x = mx + 14, y = my - tipH / 2;
        if (x + tipW > s.width - 3) x = mx - tipW - 14;
        if (x < 3) x = 3;
        if (x + tipW > s.width - 3) x = Math.max(3, s.width - 3 - tipW);
        if (y + tipH > s.height - 3) y = s.height - 3 - tipH;
        if (y < 3) y = 3;
        tip.x = x;
        tip.y = y;
        tip.w = tipW;
        tip.h = tipH;
        return tip;
    }
}
