package com.connectan.gameturboplus;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.widget.Toast;

/** 端末に入っている公式ゲームターボの入口。 */
class Official {
    static final String PKG = "com.huawei.gameassistant";
    static final String ASSISTANT = PKG + ".views.GameassistantMainActivity";
    static final String SPACE = PKG + ".gamespace.activity.GameSpaceMainActivity";

    static Intent intent(String cls) {
        return new Intent(Intent.ACTION_MAIN).setComponent(new ComponentName(PKG, cls))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
    static void open(Context c, String cls) {
        try { c.startActivity(intent(cls)); }
        catch (RuntimeException e) { Toast.makeText(c, c.getString(R.string.official_open_failed, e.getMessage()), Toast.LENGTH_LONG).show(); }
    }
    static String label(Context c, String cls) {
        PackageManager pm = c.getPackageManager();
        try {
            pm.getActivityInfo(new ComponentName(PKG, cls), 0); // 入っていなければ例外
            return c.getString(cls.equals(SPACE) ? R.string.official_space : R.string.official_turbo);
        } catch (PackageManager.NameNotFoundException e) { return null; }
    }
    static boolean pin(Context c, String cls) {
        try {
            return pin(c, "official:" + cls, label(c, cls), c.getPackageManager().getApplicationIcon(PKG), intent(cls));
        } catch (PackageManager.NameNotFoundException e) { return false; }
    }
    static boolean pin(Context c, String id, String label, Drawable d, Intent i) {
        ShortcutManager sm = c.getSystemService(ShortcutManager.class);
        if (sm == null || !sm.isRequestPinShortcutSupported()) return false;
        int n = 192;
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Rect0.draw(d, new Canvas(b), n);
        return sm.requestPinShortcut(new ShortcutInfo.Builder(c, id).setShortLabel(label)
            .setIcon(Icon.createWithBitmap(b)).setIntent(i).build(), null);
    }
    private static class Rect0 {
        static void draw(Drawable d, Canvas c, int n) {
            android.graphics.Rect old = d.copyBounds();
            d.setBounds(0, 0, n, n); d.draw(c); d.setBounds(old);
        }
    }
}
