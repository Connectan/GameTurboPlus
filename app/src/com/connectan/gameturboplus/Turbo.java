package com.connectan.gameturboplus;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.text.TextUtils;

/** オーバーレイをどこで出すか選ぶ。ユーザー補助が有効ならそちら（ゲーム中でも消えにくい）、無ければ通常の重ね表示。 */
class Turbo {
    static final String ACCESS = "com.connectan.gameturboplus/.TurboAccess";

    /** ユーザー補助サービスが有効か。 */
    static boolean accessEnabled(Context c) {
        String on = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(on)) return false;
        TextUtils.SimpleStringSplitter sp = new TextUtils.SimpleStringSplitter(':');
        sp.setString(on);
        ComponentName me = new ComponentName(c, TurboAccess.class);
        for (String s : sp) {
            ComponentName cn = ComponentName.unflattenFromString(s);
            if (cn != null && cn.equals(me)) return true;
        }
        return false;
    }

    /** 設定に合わせて取っ手を出す・消す。 */
    static void sync(Context c) {
        TurboAccess a = TurboAccess.instance;
        if (Settings.canDrawOverlays(c)) { // ユーザー補助はシステムに切られることがあるので、通常の重ね表示を優先
            PanelService.sync(c);
            if (a != null) a.apply();
        } else if (a != null) {
            a.apply();
            try { c.stopService(new Intent(c, PanelService.class)); } catch (RuntimeException ignored) { }
        } else {
            PanelService.sync(c);
        }
    }

    /** 画面を暗くする。 */
    static void blackout(Context c) {
        TurboAccess a = TurboAccess.instance;
        if (!Settings.canDrawOverlays(c)) { if (a != null) a.overlay().blackout(); }
        else
            try { c.startForegroundService(new Intent(c, PanelService.class).setAction(PanelService.ACTION_BLACKOUT)); }
            catch (RuntimeException ignored) { }
    }

    /** 取っ手を出せる状態か（重ね表示 or ユーザー補助のどちらか）。 */
    static boolean canOverlay(Context c) {
        return Settings.canDrawOverlays(c) || TurboAccess.instance != null;
    }
}
