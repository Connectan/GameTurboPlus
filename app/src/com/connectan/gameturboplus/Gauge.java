package com.connectan.gameturboplus;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** 計器風のメーター。区切られた弧が光って伸び、針は外周だけ。中央は数字専用なので何も重ならない。 */
class Gauge extends View {
    private static final float START = 140, SWEEP = 260;
    private static final int SEG = 40;
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final Path tip = new Path();
    private float max = 100, shown;
    private String unitText = "%", labelText = "CPU";
    private boolean higherBetter;
    private ValueAnimator anim;

    Gauge(Context c) {
        super(c);
        arc.setStyle(Paint.Style.STROKE);
        text.setTextAlign(Paint.Align.CENTER); text.setTypeface(Ui.FONT);
    }
    void config(String label, String unit, float max) { config(label, unit, max, false); }
    void config(String label, String unit, float max, boolean higherBetter) {
        labelText = label; unitText = unit; this.max = max; this.higherBetter = higherBetter; invalidate();
    }
    private float t = 1, heat; // t = 演出の進み、heat = 光の強さ。針と数字には一切触らない
    private ValueAnimator glowRun;
    private android.graphics.Shader halo;
    private float haloR;

    void from(Gauge g) { if (g != null) shown = Math.min(max, g.shown); }

    /** Turbo+ に入った合図。光が一度だけ大きく膨らみ、弧に沿って流れて、静かな灯りに落ち着く。 */
    void rev() {
        if (glowRun != null) glowRun.cancel();
        glowRun = ValueAnimator.ofFloat(0, 1).setDuration(1700);
        glowRun.setInterpolator(null);
        glowRun.addUpdateListener(a -> {
            t = (float) a.getAnimatedValue();
            heat = t < .32f ? mix(0, 1, t / .32f) : mix(1, 0, (t - .32f) / .68f);
            invalidate();
        });
        glowRun.start();
    }
    private static float mix(float a, float b, float k) { k = k * k * (3 - 2 * k); return a + (b - a) * k; }
    /** 熱いほど白へ寄せた色。 */
    private static int hot(int c, float k) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        return 0xFF000000 | (int) (r + (255 - r) * k) << 16 | (int) (g + (240 - g) * k) << 8 | (int) (b + (190 - b) * k);
    }
    private static int alpha(int c, float a) { return c & 0xFFFFFF | (int) (255 * Math.max(0, Math.min(1, a))) << 24; }

    /** 弧の後ろの光と、外へ一度だけ広がる淡い輪。 */
    private void glow(Canvas cv, float cx, float cy, float r, float w) {
        float k = Ui.TURBO ? .22f + .78f * heat : heat;
        if (k <= 0) return;
        if (halo == null || haloR != r) {
            haloR = r;
            halo = new android.graphics.RadialGradient(0, 0, r * 1.55f, new int[] {alpha(Ui.ACCENT, .1f), alpha(Ui.ACCENT, .35f), alpha(Ui.ACCENT, .75f), alpha(Ui.ACCENT, .2f), alpha(Ui.ACCENT, 0)},
                new float[] {0, .42f, .645f, .8f, 1}, android.graphics.Shader.TileMode.CLAMP);
        }
        cv.save(); cv.translate(cx, cy); cv.scale(.95f + .13f * k, .95f + .13f * k);
        fill.setShader(halo); fill.setColor(0xFFFFFFFF); fill.setAlpha((int) (255 * k));
        cv.drawCircle(0, 0, r * 1.55f, fill);
        fill.setShader(null); fill.setAlpha(255); cv.restore();
        if (t >= 1) return;
        float o = 1 - (1 - t) * (1 - t) * (1 - t);
        arc.setStrokeWidth(w * (.5f - .4f * o)); arc.setColor(alpha(Ui.ACCENT, .45f * (1 - o) * Math.min(1, t / .08f)));
        cv.drawCircle(cx, cy, r + w * .5f + r * .55f * o, arc);
    }

    /** 弧に沿って流れる光の、その位置での明るさ。前は短く、後ろへ長く尾を引く。 */
    private float stream(float at) {
        if (t >= 1) return 0;
        float d = mix(-.15f, 1.7f, t) - at, s = d < 0 ? .06f : .32f;
        return (float) Math.exp(-d * d / (s * s));
    }

    void set(float v) {
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(shown, Math.max(0, Math.min(max, v))); anim.setDuration(420);
        anim.addUpdateListener(a -> { shown = (float) a.getAnimatedValue(); invalidate(); });
        anim.start();
    }
    private int color(float f) {
        if (higherBetter) f = 1 - f;
        return f < (Ui.TURBO ? .75f : .5f) ? Ui.ACCENT : f < .75f ? 0xFFFFD21A : 0xFFFF3B4E;
    }
    @Override protected void onDraw(Canvas cv) {
        float d = Math.min(getWidth(), getHeight()), cx = getWidth() / 2f, cy = getHeight() / 2f + d * .04f, r = d * .42f, w = d * .07f;
        float f = max <= 0 ? 0 : shown / max;
        int col = color(f);
        glow(cv, cx, cy, r, w);
        fill.setColor(0xFF12171A); cv.drawCircle(cx, cy, r - w, fill);
        oval.set(cx - r, cy - r, cx + r, cy + r);
        float step = SWEEP / SEG;
        for (int i = 0; i < SEG; i++) {
            boolean on = f > 0 && i < f * SEG;
            float a = START + step * i;
            float lit = stream((i + .5f) / SEG);
            if (on || lit > .01f) {
                arc.setStrokeWidth(w * 2.1f); arc.setColor(alpha(lit > .01f ? Ui.ACCENT : col, on ? .15f + .3f * lit : .3f * lit));
                cv.drawArc(oval, a, step, false, arc);
            }
            arc.setStrokeWidth(w);
            // 先端ほど明るく
            arc.setColor(on ? col & 0xFFFFFF | (int) (90 + 165 * (i + 1) / Math.max(1, f * SEG + 1)) << 24 : 0xFF232A2E);
            cv.drawArc(oval, a, step * .62f, false, arc);
            if (lit > .01f) { arc.setColor(alpha(hot(Ui.ACCENT, .75f * lit), lit * .95f)); cv.drawArc(oval, a, step * .62f, false, arc); }
        }
        double t = Math.toRadians(START + SWEEP * f);
        float x = (float) Math.cos(t), y = (float) Math.sin(t), in = r - w * 2.4f, out = r + w * .7f, b = w * .4f;
        tip.reset(); tip.moveTo(cx + x * in, cy + y * in);
        tip.lineTo(cx + x * out - y * b, cy + y * out + x * b); tip.lineTo(cx + x * out + y * b, cy + y * out - x * b); tip.close();
        fill.setColor(0xFFFFFFFF); cv.drawPath(tip, fill);
        text.setColor(Ui.SUB); text.setTextSize(d * .1f); cv.drawText(labelText, cx, cy - d * .15f, text);
        text.setColor(0xFFFFFFFF); text.setTextSize(d * .29f); cv.drawText(String.valueOf(Math.round(shown)), cx - d * .01f, cy + d * .11f, text);
        text.setColor(col); text.setTextSize(d * .1f); cv.drawText(unitText, cx, cy + d * .24f, text);
    }
}
