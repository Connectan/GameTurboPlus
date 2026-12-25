package com.connectan.gameturboplus;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Point;
import android.util.Log;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

/**
 * ユーザー補助サービス。ここから出すオーバーレイ (TYPE_ACCESSIBILITY_OVERLAY) は、
 * Huaweiのゲーム空間が悬浮窗を遮断するゲーム中でも消えにくい。常駐もこのサービスが担う。
 * 画面の内容は読まない。前景アプリのパッケージ名だけ見て「ゲーム中のみ」表示を切り替える。
 */
public class TurboAccess extends AccessibilityService {
    static TurboAccess instance;
    private Overlay overlay;
    private String fg;        // 前景アプリのパッケージ
    private String next;      // ゲームの上に出た別アプリ（ポップアップか、離れたのか未確定）

    Overlay overlay() { return overlay; }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        setTheme(R.style.App);
        WindowManager wm = getSystemService(WindowManager.class);
        overlay = new Overlay(this, wm, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null);
        apply();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || e.getPackageName() == null) return;
        String pkg = e.getPackageName().toString();
        // 公式ゲームターボはゲームの上に窓を重ねるだけ。前景が変わったとは数えない
        if (pkg.equals(getPackageName()) || pkg.equals(Official.PKG)) return;
        if (!isActivity(pkg, e.getClassName())) return; // 通知欄・キーボード・浮遊窓など
        Prefs prefs = new Prefs(this);
        if (!isTarget(this, prefs, pkg) && isTarget(this, prefs, fg) && landscape()) {
            next = pkg; // ゲームの上のポップアップかもしれない。画面が縦に戻ったら離れたとみなす
            return;
        }
        next = null;
        if (!pkg.equals(fg)) { fg = pkg; apply(false); }
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (overlay == null) return;
        if (next != null && !landscape()) { fg = next; next = null; apply(false); }
        else if (landscape()) apply(false);
    }

    /** 起動の通知を取りこぼしたとき用。ホームは縦だけなので、ホームのまま横になったら何かが全画面で動いている。 */
    private boolean missed() {
        if (!landscape()) return false;
        if (fg == null) return true;
        android.content.pm.ResolveInfo h = getPackageManager().resolveActivity(new android.content.Intent(
            android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME), 0);
        return h != null && fg.equals(h.activityInfo.packageName);
    }

    private boolean landscape() { Point s = Popup.screen(this); return s.x > s.y; }

    /** そのクラスがアクティビティか。見えないパッケージは確かめられないので、OS標準の部品名でなければ認める。 */
    private boolean isActivity(String pkg, CharSequence cls) {
        if (cls == null) return false;
        PackageManager pm = getPackageManager();
        try { pm.getActivityInfo(new ComponentName(pkg, cls.toString()), 0); return true; }
        catch (PackageManager.NameNotFoundException ignored) { }
        try { pm.getPackageInfo(pkg, 0); return false; }
        catch (PackageManager.NameNotFoundException e) { return !cls.toString().startsWith("android."); }
    }

    void apply() { apply(true); } // Turbo.sync 用：設定変更を反映するため作り直す

    /** 設定と前景アプリに合わせて取っ手を出す・消す。force=false なら窓は作り直さず表示だけ切り替える。 */
    void apply(boolean force) {
        if (overlay == null) return;
        Prefs prefs = new Prefs(this);
        if (!prefs.panel()) { overlay.removeAll(); return; }
        if (android.provider.Settings.canDrawOverlays(this)) { // 取っ手はPanelServiceが出す。ここは前景を知らせるだけ
            overlay.removeAll();
            if (PanelService.instance != null) PanelService.instance.target(isTarget(this, prefs, fg));
            return;
        }
        if (force) overlay.refresh();
        boolean vis = prefs.showMode() == Prefs.ALWAYS || isTarget(this, prefs, fg) || missed();
        Log.i("TurboPlus", "handle " + (vis ? "show" : "hide") + " fg=" + fg);
        overlay.handleVisible(vis);
    }

    /** 前景アプリを「ゲーム（取っ手を出す対象）」とみなすか。登録アプリ、またはゲーム属性のアプリ。 */
    static boolean isTarget(Context c, Prefs prefs, String pkg) {
        if (pkg == null) return false;
        if (prefs.hasPackage(pkg)) return true;
        try {
            ApplicationInfo ai = c.getPackageManager().getApplicationInfo(pkg, 0);
            if (ai.category == ApplicationInfo.CATEGORY_GAME) return true;
            if ((ai.flags & ApplicationInfo.FLAG_IS_GAME) != 0) return true;
            // ゲームと申告しないゲームも多い（Honor of Kingsなど）。横画面固定で起動するアプリはゲームとみなす
            android.content.Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
            return i != null && i.getComponent() != null
                && Popup.isLandscape(c.getPackageManager().getActivityInfo(i.getComponent(), 0).screenOrientation);
        } catch (Exception e) { return false; }
    }

    @Override public void onInterrupt() { }

    @Override public boolean onUnbind(android.content.Intent i) {
        if (overlay != null) overlay.release();
        instance = null;
        // ユーザー補助が切られたら、通常の重ね表示に戻す
        PanelService.sync(this);
        return super.onUnbind(i);
    }
}
