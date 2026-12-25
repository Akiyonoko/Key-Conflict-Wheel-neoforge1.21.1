package cn.blockforge.generated.keyconflictwheel.client;

import java.util.Arrays;
import java.util.function.IntPredicate;

/**
 * 纯显示用的动画权重。只负责“看起来过渡到哪了”，不参与任何命中判定、
 * 不参与松开结算，也不写配置。时间取自帧间隔（覆盖层不走原版界面 tick）。
 */
final class WheelFx {
    private static final float INTRO_TIME = 0.16f;
    private static final float TAU = (float) (Math.PI * 2);

    private long lastNanos;
    private float time;
    private float intro;
    private float lastDt = 1f / 60f;

    private float[] hot = new float[0];
    private float[] held = new float[0];
    private final float[] hover = new float[10];

    private float cursorAngle;
    private float cursorWeight;
    private boolean cursorPlaced;

    /** 重新打开轮盘：时间、入场、所有权重归零 */
    void restart() {
        lastNanos = 0L;
        time = 0f;
        intro = 0f;
        lastDt = 1f / 60f;
        hot = new float[0];
        held = new float[0];
        Arrays.fill(hover, 0f);
        cursorAngle = 0f;
        cursorWeight = 0f;
        cursorPlaced = false;
    }

    /** 每帧调用一次，返回本帧间隔（秒，已夹到 0..0.05） */
    float frame() {
        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 1f / 60f : (now - lastNanos) / 1_000_000_000f;
        lastNanos = now;
        if (dt < 0f) dt = 0f;
        if (dt > 0.05f) dt = 0.05f;
        lastDt = dt;
        time += dt;
        intro = Math.min(1f, intro + dt / INTRO_TIME);
        return dt;
    }

    float dt() {
        return lastDt;
    }

    float time() {
        return time;
    }

    /** 入场原始进度 0..1（线性） */
    float intro() {
        return intro;
    }

    /** 底色/文字的不透明度：比缩放更快到位，保证第一眼就能读 */
    float appear() {
        return Math.min(1f, intro * 2.8f);
    }

    /** 轮盘缩放的缓出曲线 */
    float introScale() {
        float inv = 1f - intro;
        return 1f - inv * inv * inv;
    }

    void sectors(int count, IntPredicate hotTarget, boolean[] heldTarget, float dt) {
        if (hot.length != count) {
            hot = new float[count];
            held = new float[count];
        }
        for (int i = 0; i < count; i++) {
            hot[i] = approach(hot[i], hotTarget.test(i) ? 1f : 0f, dt, 0.045f);
            held[i] = approach(held[i], heldTarget[i] ? 1f : 0f, dt, 0.11f);
        }
    }

    float hot(int i) {
        return i >= 0 && i < hot.length ? hot[i] : 0f;
    }

    float held(int i) {
        return i >= 0 && i < held.length ? held[i] : 0f;
    }

    /** 外缘游标：角度沿最短弧滑向新扇区中心，同时按 active 淡入淡出 */
    void cursor(float targetAngle, boolean active, float dt) {
        if (active) {
            if (!cursorPlaced) {
                cursorAngle = targetAngle;
                cursorPlaced = true;
            } else {
                float d = targetAngle - cursorAngle;
                d = (float) ((d % TAU + TAU + Math.PI) % TAU - Math.PI);
                cursorAngle += d * (1f - (float) Math.exp(-dt / 0.038f));
            }
        }
        cursorWeight = approach(cursorWeight, active ? 1f : 0f, dt, active ? 0.07f : 0.045f);
    }

    float cursorAngle() {
        return cursorAngle;
    }

    float cursorWeight() {
        return cursorWeight;
    }

    /** 某个按钮/把手的悬停权重，slot 见 WheelRenderer 的 SLOT_* */
    float hover(int slot, boolean target, float dt) {
        if (slot < 0 || slot >= hover.length) return 0f;
        hover[slot] = approach(hover[slot], target ? 1f : 0f, dt, 0.055f);
        return hover[slot];
    }

    private static float approach(float cur, float target, float dt, float tau) {
        if (dt <= 0f) return cur;
        return cur + (target - cur) * (1f - (float) Math.exp(-dt / tau));
    }
}
