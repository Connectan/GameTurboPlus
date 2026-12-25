package com.connectan.gameturboplus;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;

/** ゲーム中だけシステムの省電力を入れる（画面とゲームが60Hzに下がる）。
 *  adbで一度だけ WRITE_SECURE_SETTINGS を許可した端末で使える。自分が入れたときだけ、自分で戻す。 */
class Saver {
    static boolean allowed(Context c) {
        return c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED;
    }
    private static final android.os.Handler UI = new android.os.Handler(android.os.Looper.getMainLooper());

    private static void again(Context c) {
        if (!new Prefs(c).saving()) return;
        try {
            Settings.Global.putInt(c.getContentResolver(), "low_power", 0);
            Settings.Global.putInt(c.getContentResolver(), "low_power", 1);
        } catch (RuntimeException e) { android.util.Log.w("TurboPlus", "saver", e); }
    }

    static void apply(Context c, boolean game) {
        if (!allowed(c)) return;
        Prefs p = new Prefs(c);
        boolean want = game && p.save();
        if (want == p.saving()) return;
        try {
            if (want && Settings.Global.getInt(c.getContentResolver(), "low_power", 0) == 1) return; // ユーザー自身が入れている
            if (want) p.saving(true);
            Settings.Global.putInt(c.getContentResolver(), "low_power", want ? 1 : 0);
            if (!want) p.saving(false);
            UI.removeCallbacksAndMessages(null);
            // ゲームの立ち上がりで更新速度が120へ戻されることがあるので、落ち着いた頃に入れ直す
            if (want) for (int ms : new int[] {1500, 5000, 12000, 25000}) UI.postDelayed(() -> again(c), ms);
        } catch (RuntimeException e) { android.util.Log.w("TurboPlus", "saver", e); }
    }
}
