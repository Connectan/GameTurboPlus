package com.connectan.gameturboplus;

import android.app.ActivityOptions;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Bundle;
import android.hardware.display.DisplayManager;
import android.util.Log;
import android.view.Display;
import android.widget.Toast;

/** Huaweiのポップアップウィンドウ（モード102）を開く。形が「アプリまかせ」なら大きさを指定せず、アプリ自身の既定サイズで開く。 */
class Popup {
    static final int SHAPE_COUNT = 5; // 形の数（名前は R.array.shape_names）
    private static final float[] RATIO = {16f / 9, 1.5f, 1f, .75f, .5f};
    private static final int HW_FREEFORM = 102;
    private static final float CAPTION_DP = 45; // システムが付ける上部バーの高さ

    static Point screen(Context c) {
        Point p = new Point();
        Display d = c.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        d.getRealSize(p);
        // 回転直後は getRealSize だけ前の向きのままのことがある。縦横は必ず回転の値から決める
        boolean land = d.getRotation() == android.view.Surface.ROTATION_90 || d.getRotation() == android.view.Surface.ROTATION_270;
        return new Point(land ? Math.max(p.x, p.y) : Math.min(p.x, p.y), land ? Math.min(p.x, p.y) : Math.max(p.x, p.y));
    }

    /** 画面上の見た目の大きさから、アプリに渡す広さ（out）と縮小率を決める。 */
    static float bounds(Point screen, float density, int shape, int sizePercent, Rect out) {
        float r = RATIO[shape];
        int shortSide = Math.min(screen.x, screen.y);
        int caption = Math.round(CAPTION_DP * density);
        // アプリ側の短辺は画面の短辺と同じにする。こうすると縮めてもレイアウトが崩れない
        int w = r >= 1 ? Math.round(shortSide * r) : shortSide;
        int h = (r >= 1 ? shortSide : Math.round(shortSide / r)) + caption;
        float maxW = screen.x * .96f, maxH = screen.y * .86f;
        float scale = Math.min(maxW / w, maxH / h) * sizePercent / 100f;
        scale = Math.max(.3f, Math.min(1f, scale));
        int left = Math.round((screen.x - w * scale) / 2), top = Math.round((screen.y - h * scale) / 2);
        if (screen.y > screen.x) top = Math.round(screen.y * .12f);
        out.set(left, top, left + w, top + h);
        return scale;
    }

    static boolean isLandscape(int o) { return o == 0 || o == 6 || o == 8 || o == 11; }
    private static boolean isPortrait(int o) { return o == 1 || o == 7 || o == 9 || o == 12; }

    /** 「自動」のとき、アプリが宣言する向きから横長/縦長の形を選ぶ。
     *  まず起動するアクティビティ自身の向きを見る（ゲームはここが横向き）。未指定なら全アクティビティの多数決。 */
    static int autoShape(Context c, ComponentName app) {
        PackageManager pm = c.getPackageManager();
        try { // 起動するアクティビティ自身（例：Honor of Kings は sensorLandscape）
            int o = pm.getActivityInfo(app, 0).screenOrientation;
            if (isLandscape(o)) return 0; // 横長
            if (isPortrait(o)) return 4;  // 縦長
        } catch (Exception e) { Log.w("TurboPlus", "autoShape launcher " + app, e); }
        int land = 0, all = 0; // 未指定：過半数が横向きのアプリだけ横長（広告や動画用の数画面に引きずられない）
        try {
            PackageInfo pi = pm.getPackageInfo(app.getPackageName(), PackageManager.GET_ACTIVITIES);
            if (pi.activities != null) for (ActivityInfo ai : pi.activities) {
                all++;
                if (isLandscape(ai.screenOrientation)) land++;
            }
        } catch (Exception e) { Log.w("TurboPlus", "autoShape " + app, e); }
        if (land * 2 > all) return 0; // 横長（16:9）
        return 4;                  // 縦長（スマホ既定）。縦向き・不明はこちら
    }

    /** 出境易などが作るアイコンは中継だけのアプリで、普通に開くと本体が全画面になる。中継先が書いてあれば直接窓で開く。 */
    private static Intent forwarded(Context c, ComponentName app) {
        try {
            Bundle m = c.getPackageManager().getActivityInfo(app, PackageManager.GET_META_DATA).metaData;
            String t = m == null ? null : m.getString("target");
            if (t == null || !t.startsWith("intent:")) return null;
            Intent i = Intent.parseUri(t, Intent.URI_INTENT_SCHEME);
            i.setSelector(null);
            if (i.getComponent() == null || i.getComponent().getPackageName().equals(c.getPackageName())) return null;
            i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK); // 他アプリが書いた値なので、権限を渡すフラグは落とす
            return i;
        } catch (Exception e) { return null; }
    }

    static boolean open(Context c, ComponentName app, int shape, int sizePercent) {
        if (shape == Prefs.AUTO) shape = autoShape(c, app); // アプリの向きに合わせた形へ
        ActivityOptions ao = ActivityOptions.makeBasic();
        Rect b = new Rect();
        // 「自動」でも大きさを明示的に渡す。渡さないとアプリにより正方形や全画面になってしまう
        float scale = bounds(screen(c), c.getResources().getDisplayMetrics().density, shape, sizePercent, b);
        ao.setLaunchBounds(b);
        Bundle o = ao.toBundle();
        o.putInt("android.activity.windowingMode", HW_FREEFORM);
        o.putFloat("android:activity.mStackScale", scale);
        Log.i("TurboPlus", "open " + app.getPackageName() + " shape=" + shape + " " + b + " x" + scale);
        try {
            Intent fwd = forwarded(c, app);
            if (fwd != null) try { c.startActivity(fwd, o); return true; }
                catch (RuntimeException e) { Log.w("TurboPlus", "forward failed", e); } // 通常の開き方へ
            c.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(app)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED), o);
            return true;
        } catch (RuntimeException e) {
            Log.w("TurboPlus", "open failed", e);
            Toast.makeText(c, c.getString(R.string.open_failed, e.getMessage()), Toast.LENGTH_LONG).show();
            return false;
        }
    }
}
