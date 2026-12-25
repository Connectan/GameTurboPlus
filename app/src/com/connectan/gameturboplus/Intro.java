package com.connectan.gameturboplus;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.PathInterpolator;

/** ゲーム開始時の「有効になった」合図。取っ手の横から板が滑り出る→メーターが回り稲妻が光る→取っ手へ戻る。 */
class Intro extends View {
    static final int MS = 2300;
    private static final PathInterpolator OUT = new PathInterpolator(.15f, 0, 0, 1), IN = new PathInterpolator(.7f, 0, 1, .4f);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), glint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path plate = new Path(), bolt = new Path();
    private final RectF ring = new RectF();
    private final String name, state;
    private float t;

    private final boolean left;

    Intro(Context c, boolean left) {
        super(c);
        this.left = left;
        name = c.getString(R.string.app_name); state = c.getString(R.string.intro_on);
        p.setTypeface(Ui.FONT);
        float[] b = {3, -11, -8, 2, -1, 2, -4, 11, 8, -3, 1, -3}; // アイコンと同じ稲妻
        bolt.moveTo(b[0], b[1]);
        for (int i = 2; i < b.length; i += 2) bolt.lineTo(b[i], b[i + 1]);
        bolt.close();
    }

    void at(float v) { t = v; invalidate(); }

    /** 全体の進み a〜b を 0〜1 に直す。 */
    private float part(float a, float b) { return Math.max(0, Math.min(1, (t - a) / (b - a))); }
    private static int lime(float a) { return Math.round(255 * a) << 24 | Ui.ACCENT & 0xFFFFFF; }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        glint.setShader(new LinearGradient(0, 0, h, 0, new int[] {0, 0x66FFFFFF, 0}, null, Shader.TileMode.CLAMP));
    }

    @Override protected void onDraw(Canvas cv) {
        float w = getWidth(), h = getHeight(), cx = w / 2, cy = h / 2, u = h / 64;
        // 取っ手の横から滑り出て、最後に同じ所へ戻る。窓の端で切れるので取っ手から生えて見える
        float out = OUT.getInterpolation(part(0, .24f)) * (1 - IN.getInterpolation(part(.84f, 1)));
        float hw = cx - 2 * u, hh = cy - 2 * u, c = 12 * u;
        cv.translate((out - 1) * w * (left ? 1 : -1), 0);
        plate.reset();
        plate.moveTo(cx - hw + c, cy - hh); plate.lineTo(cx + hw, cy - hh); plate.lineTo(cx + hw, cy + hh - c);
        plate.lineTo(cx + hw - c, cy + hh); plate.lineTo(cx - hw, cy + hh); plate.lineTo(cx - hw, cy - hh + c); plate.close();
        p.setStyle(Paint.Style.FILL); p.setColor(Ui.BG); cv.drawPath(plate, p);
        cv.save(); cv.clipPath(plate);
        float gx = cx - hw + 34 * u, spin = OUT.getInterpolation(part(.22f, .55f)), pop = OUT.getInterpolation(part(.3f, .46f));
        float flash = part(.42f, .48f) * (1 - part(.48f, .68f));
        if (flash > 0) { p.setColor(lime(.35f * flash)); cv.drawCircle(gx, cy, (20 + 14 * part(.42f, .68f)) * u, p); }
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3.5f * u);
        ring.set(gx - 19 * u, cy - 19 * u, gx + 19 * u, cy + 19 * u);
        for (int i = 0; i < 20; i++) {
            p.setColor(i < spin * 20 ? lime(.35f + .65f * i / 19) : 0xFF232A2E);
            cv.drawArc(ring, 140 + 13 * i, 8, false, p);
        }
        p.setStyle(Paint.Style.FILL); p.setColor(0xFFFFFFFF);
        cv.save(); cv.translate(gx, cy); cv.scale(pop * u, pop * u); cv.drawPath(bolt, p); cv.restore();

        float in = OUT.getInterpolation(part(.28f, .5f)), tx = gx + 30 * u + (1 - in) * 24 * u;
        p.setTextSize(19 * u); p.setColor(Math.round(255 * in) << 24 | 0xFFFFFF); cv.drawText(name, tx, cy + 1 * u, p);
        in = OUT.getInterpolation(part(.36f, .58f));
        p.setTextSize(12 * u); p.setColor(lime(in)); cv.drawText(state, gx + 30 * u + (1 - in) * 24 * u, cy + 18 * u, p);

        float g = part(.5f, .74f);
        if (g > 0 && g < 1) {
            cv.save(); cv.translate(-h + (w + h) * g, 0); cv.skew(-.4f, 0); cv.drawRect(0, 0, h, h, glint); cv.restore();
        }
        cv.restore();
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.5f * u); p.setColor(Ui.ACCENT); cv.drawPath(plate, p);
    }
}
