package com.connectan.gameturboplus;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.os.IBinder;
import android.provider.Settings;
import android.util.Log;
import android.view.Display;
import android.view.WindowManager;

/**
 * 「重ねて表示」での取っ手ホスト（ユーザー補助が無効なときのフォールバック）。
 * ゲーム中はHuaweiに遮断されるので、ゲーム中も出したい場合はTurboAccessを使う。
 */
public class PanelService extends Service {
    static final String ACTION_BLACKOUT = "com.connectan.gameturboplus.BLACKOUT";
    static PanelService instance;
    private Overlay overlay;

    /** ユーザー補助が登録アプリを見つけたとき（縦画面のゲーム用）。横画面はOverlay自身が判断する。 */
    void target(boolean on) { overlay.handleVisible(on); }

    /** 設定に合わせて開始または停止する（ユーザー補助が無効なときだけ使う）。 */
    static void sync(Context c) {
        Intent i = new Intent(c, PanelService.class);
        try {
            if (new Prefs(c).panel() && Settings.canDrawOverlays(c)) c.startForegroundService(i);
            else c.stopService(i);
        } catch (RuntimeException e) { Log.w("TurboPlus", "service", e); }
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        Display d = getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        Context ui = createDisplayContext(d).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        ui.setTheme(R.style.App);
        WindowManager wm = ui.getSystemService(WindowManager.class);
        overlay = new Overlay(ui, wm, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, this::stopSelf);
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel("panel", getString(R.string.notif_channel), NotificationManager.IMPORTANCE_MIN));
        startForeground(1, new Notification.Builder(this, "panel").setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(getString(R.string.notif_title)).setContentText(getString(R.string.notif_text))
            .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE)).build());
    }

    @Override public int onStartCommand(Intent i, int f, int id) {
        if (i != null && ACTION_BLACKOUT.equals(i.getAction())) overlay.blackout();
        else overlay.refresh();
        return START_STICKY;
    }

    @Override public void onDestroy() {
        instance = null;
        if (overlay != null) overlay.release();
        super.onDestroy();
    }
}
