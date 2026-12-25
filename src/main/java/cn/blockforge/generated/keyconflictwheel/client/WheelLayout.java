package cn.blockforge.generated.keyconflictwheel.client;

/**
 * 一轮的几何布局：按屏幕尺寸与配置算一次全部半径、圆心、按钮与把手位置。
 * 渲染、命中判定、松手结算都用这一份结果，所以看到的位置就是会点到、会触发的位置。
 */
final class WheelLayout {
    float cx, cy, rHole, rSplitA, rSplitB, rOuter;
    float bs, crossSize, rCross, hb;
    float bxc, byc, stx, axc, cyc, sxc, syc, mxc, mvx, mvy, scx, scy;

    static float baseCx(int width) {
        return width / 2.0f;
    }

    static float baseCy(int height) {
        return height / 2.0f - 4.0f;
    }

    void update(int width, int height, WheelConfig cfg) {
        int min = Math.min(width, height);
        float scale = (float) cfg.wheelScale;
        // 圆盘不要大于屏幕的 42%，否则"调整位置"根本没法移动
        this.rOuter = Math.min(Math.max(60.0f, min * 0.34f * scale), min * 0.42f);
        // 内圈（短按带）约占半径三分之二，外圈（长按带）约占三分之一
        this.rHole = rOuter * 0.30f;
        this.rSplitA = rOuter * 0.62f;
        this.rSplitB = rOuter * 0.70f;
        this.bs = Math.max(9.0f, rOuter * 0.15f);
        this.crossSize = Math.max(5.0f, bs * 0.5f);
        this.rCross = rOuter + bs * 0.6f;

        float baseCx = baseCx(width);
        float baseCy = baseCy(height);
        float margin = rOuter + bs * 1.15f;
        this.cx = clampAxis(baseCx + (float) cfg.offsetX, margin, width - margin, baseCx);
        this.cy = clampAxis(baseCy + (float) cfg.offsetY, margin + 10.0f, height - margin - 22.0f, baseCy);

        // 右下角那排小按钮：默认在右下角靠里一点，不贴着屏幕边；玩家右键拖动后按屏幕比例记住位置，
        // 全屏拖到哪，缩成小窗口也按同样比例落点，不会因为像素偏移被夹到轮盘上去
        float defX = hudDefaultX(width, bs), defY = hudDefaultY(height, bs);
        this.bxc = clampAxis(defX + (float) cfg.hudShiftX * width, bs + 2.0f, width - bs - 2.0f, defX);
        this.byc = clampAxis(defY + (float) cfg.hudShiftY * height, bs + 2.0f, height - bs - 2.0f, defY);
        this.stx = Math.max(this.bxc - bs * 2.5f, bs + 2.0f);
        this.axc = Math.max(this.bxc - bs * 5.0f, bs + 2.0f);
        this.cyc = this.byc;
        this.mxc = this.stx;
        // 屏幕左下角：正常=结束该键全部长按（确有长按时才出现）；调整=取消调整
        this.sxc = bs + 2.0f;
        this.syc = defY;

        // 调整模式：贴在轮盘右下角外侧的两个把手（跟着轮盘一起动、一起缩放）
        this.hb = Math.max(7.0f, bs * 0.66f);
        float ring = rOuter + bs * 1.5f;
        this.mvx = cx + (float) Math.cos(Math.toRadians(26)) * ring;
        this.mvy = cy + (float) Math.sin(Math.toRadians(26)) * ring;
        this.scx = cx + (float) Math.cos(Math.toRadians(56)) * ring;
        this.scy = cy + (float) Math.sin(Math.toRadians(56)) * ring;
        float pad = hb + 2.0f;
        this.mvx = clampAxis(this.mvx, pad, width - pad, this.mvx);
        this.mvy = clampAxis(this.mvy, pad, height - pad, this.mvy);
        this.scx = clampAxis(this.scx, pad, width - pad, this.scx);
        this.scy = clampAxis(this.scy, pad, height - pad, this.scy);
    }

    /** 小按钮排右边那颗（屏蔽键）的默认中心横坐标：离右边缘约两颗按钮半径，落在右下角靠里一点 */
    static float hudDefaultX(int width, float bs) {
        return width - bs * 3.0f;
    }

    static float hudDefaultY(int height, float bs) {
        return height - bs - 15.0f;
    }

    /** 把数值夹在 [lo,hi] 内；范围无效时退回 fallback（避免屏幕太小时出现 lo>hi） */
    static float clampAxis(float v, float lo, float hi, float fallback) {
        if (lo > hi) return fallback;
        return Math.max(lo, Math.min(hi, v));
    }
}
