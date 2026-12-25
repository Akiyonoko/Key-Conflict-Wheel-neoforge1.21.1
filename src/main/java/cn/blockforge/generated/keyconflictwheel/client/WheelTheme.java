package cn.blockforge.generated.keyconflictwheel.client;

/**
 * 一套界面的语义色板。渲染器只认这里的意思（底色、短按强调、长按强调、字体层级……），
 * 两套风格各自给值，不在绘制代码里写死某个色码。
 */
final class WheelTheme {
    // ---- 压暗与底盘 ----
    final int screenDim, adjustDim;
    final int backdropCenter, backdropEdge, halo;

    // ---- 扇区底色（叠在底盘上的薄色） ----
    final int innerA, innerB, outerA, outerB;

    // ---- 强调色 ----
    final int accentShort, accentHold, accentStyle, danger, success, info;

    // ---- 结构线 ----
    final int outerRim, innerRim, splitLine;

    // ---- 中心孔 ----
    final int centerTop, centerBottom, centerRim, centerDanger;

    // ---- 文字 ----
    final int title, text, textHot, textMuted;

    // ---- 按钮 / 面板 ----
    final int buttonTop, buttonBottom, buttonBorder;
    final int tooltipTop, tooltipBottom, tooltipBorder, shadow;
    final int hintFill, hintBorder;

    /** 原版风格独有的上亮下暗立体边 */
    final boolean bevel;
    /** 浅色底（毛玻璃）：文字用深墨色，主按钮用白字，提示语气色取深色强调色 */
    final boolean light;

    private WheelTheme(Builder b) {
        screenDim = b.screenDim;
        adjustDim = b.adjustDim;
        backdropCenter = b.backdropCenter;
        backdropEdge = b.backdropEdge;
        halo = b.halo;
        innerA = b.innerA;
        innerB = b.innerB;
        outerA = b.outerA;
        outerB = b.outerB;
        accentShort = b.accentShort;
        accentHold = b.accentHold;
        accentStyle = b.accentStyle;
        danger = b.danger;
        success = b.success;
        info = b.info;
        outerRim = b.outerRim;
        innerRim = b.innerRim;
        splitLine = b.splitLine;
        centerTop = b.centerTop;
        centerBottom = b.centerBottom;
        centerRim = b.centerRim;
        centerDanger = b.centerDanger;
        title = b.title;
        text = b.text;
        textHot = b.textHot;
        textMuted = b.textMuted;
        buttonTop = b.buttonTop;
        buttonBottom = b.buttonBottom;
        buttonBorder = b.buttonBorder;
        tooltipTop = b.tooltipTop;
        tooltipBottom = b.tooltipBottom;
        tooltipBorder = b.tooltipBorder;
        shadow = b.shadow;
        hintFill = b.hintFill;
        hintBorder = b.hintBorder;
        bevel = b.bevel;
        light = b.light;
    }

    /** 暗色玻璃仪表盘：深蓝黑底盘，冷青＝短按，琥珀＝长按，柔和外发光。 */
    static final WheelTheme GLASS = new Builder()
            .dims(0x66040A12, 0x40040A12)
            .backdrop(0xF0162438, 0xF6080D17, 0x90000000)
            .sectors(0x3046D6EE, 0x2446D6EE, 0x30F0A84A, 0x22F0A84A)
            .accents(0xFF5BE7F5, 0xFFFFC15A, 0xFFB9A8FF, 0xFFFF6B7A, 0xFF6FE3A1, 0xFF63D8F0)
            .lines(0xE6BFE6FF, 0x8ABFE9FF, 0xE6BCEBFF)
            .center(0xFA1B2A40, 0xF6070C15, 0x66C9E6FA, 0xFFFF8C9C)
            .textColors(0xFFA8D8EA, 0xFFE6F1FA, 0xFFFFFFFF, 0xFF94A9BF)
            .controls(0xE61A2638, 0xE60D131F, 0x66A9D8F5)
            .panels(0xF5162336, 0xF5090E18, 0x66A9D5F0, 0x99000000, 0x9909121E, 0x2E9CC9DE)
            .bevel(false)
            .light(false)
            .build();

    /**
     * 毛玻璃（默认）：轮盘圆形范围内才做真实背景模糊 + 极淡冷白磨砂罩，轮盘以外完全透明不压暗。
     * 扇区只留极淡的冷蓝/暖杏薄染，白细线勾边，白字加深色阴影/描边；
     * 工具面板（提示条、提示框、总控菜单、按钮）仍用浅色磨砂底 + 深墨字，保证可读。
     */
    static final WheelTheme FROSTED = new Builder()
            .dims(0x660B131C, 0x400B131C)
            .backdrop(0x00FFFFFF, 0x00FFFFFF, 0x40081420)
            .sectors(0x1E6FC3EE, 0x146FC3EE, 0x1AF2A25E, 0x10F2A25E)
            .accents(0xFF0B72A8, 0xFFB8630A, 0xFF6B4FD1, 0xFFC53B4A, 0xFF157A4B, 0xFF0B72A8)
            .lines(0xE6FFFFFF, 0xA6FFFFFF, 0x99FFFFFF)
            .center(0x32081420, 0x26081420, 0xB3FFFFFF, 0xFFFF8A8A)
            .textColors(0xFFF2F8FC, 0xFF1B2A38, 0xFF0A1520, 0xFF42596E)
            .controls(0xE8FFFFFF, 0xDCE6EFF6, 0x997C9AB0)
            .panels(0xF5FFFFFF, 0xF0E4EDF5, 0xCC84A0B5, 0x800B1826, 0xC4F2F6FA, 0x997C9AB0)
            .bevel(false)
            .light(true)
            .build();

    private static final class Builder {
        int screenDim, adjustDim, backdropCenter, backdropEdge, halo;
        int innerA, innerB, outerA, outerB;
        int accentShort, accentHold, accentStyle, danger, success, info;
        int outerRim, innerRim, splitLine;
        int centerTop, centerBottom, centerRim, centerDanger;
        int title, text, textHot, textMuted;
        int buttonTop, buttonBottom, buttonBorder;
        int tooltipTop, tooltipBottom, tooltipBorder, shadow, hintFill, hintBorder;
        boolean bevel;
        boolean light;

        Builder dims(int screenDim, int adjustDim) { this.screenDim = screenDim; this.adjustDim = adjustDim; return this; }
        Builder backdrop(int center, int edge, int halo) { this.backdropCenter = center; this.backdropEdge = edge; this.halo = halo; return this; }
        Builder sectors(int innerA, int innerB, int outerA, int outerB) {
            this.innerA = innerA; this.innerB = innerB; this.outerA = outerA; this.outerB = outerB; return this;
        }
        Builder accents(int shortA, int hold, int style, int danger, int success, int info) {
            this.accentShort = shortA; this.accentHold = hold; this.accentStyle = style;
            this.danger = danger; this.success = success; this.info = info; return this;
        }
        Builder lines(int outerRim, int innerRim, int splitLine) { this.outerRim = outerRim; this.innerRim = innerRim; this.splitLine = splitLine; return this; }
        Builder center(int top, int bottom, int rim, int danger) {
            this.centerTop = top; this.centerBottom = bottom; this.centerRim = rim; this.centerDanger = danger; return this;
        }
        Builder textColors(int title, int text, int hot, int muted) {
            this.title = title; this.text = text; this.textHot = hot; this.textMuted = muted; return this;
        }
        Builder controls(int top, int bottom, int border) {
            this.buttonTop = top; this.buttonBottom = bottom; this.buttonBorder = border; return this;
        }
        Builder panels(int tipTop, int tipBottom, int tipBorder, int shadow, int hintFill, int hintBorder) {
            this.tooltipTop = tipTop; this.tooltipBottom = tipBottom; this.tooltipBorder = tipBorder;
            this.shadow = shadow; this.hintFill = hintFill; this.hintBorder = hintBorder; return this;
        }
        Builder bevel(boolean bevel) { this.bevel = bevel; return this; }
        Builder light(boolean light) { this.light = light; return this; }
        WheelTheme build() { return new WheelTheme(this); }
    }
}
