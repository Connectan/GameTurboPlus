package com.connectan.gameturboplus;

import android.app.StatusBarManager;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** コントロールセンターのタイル。パネル（ゲーム中の取っ手）の有効・無効を切り替える。 */
public class TurboTile extends TileService {
    @Override public void onStartListening() { refresh(); }

    @Override public void onClick() {
        boolean want = !new Prefs(this).panel();
        if (want && !Turbo.canOverlay(this)) { // 重ねて表示 or ユーザー補助が要る
            Intent i = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (Build.VERSION.SDK_INT >= 34)
                startActivityAndCollapse(android.app.PendingIntent.getActivity(this, 0, i, android.app.PendingIntent.FLAG_IMMUTABLE));
            else startActivityAndCollapse(i);
            return;
        }
        new Prefs(this).panel(want);
        Turbo.sync(this);
        refresh();
    }

    private void refresh() {
        Tile t = getQsTile();
        if (t == null) return;
        boolean on = new Prefs(this).panel() && Turbo.canOverlay(this);
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel(getString(R.string.app_name));
        if (Build.VERSION.SDK_INT >= 29) t.setSubtitle(getString(on ? R.string.tile_on : R.string.tile_off));
        t.updateTile();
    }

    /** 設定変更をタイルに反映させる。 */
    static void refreshAll(android.content.Context c) {
        try { requestListeningState(c, new android.content.ComponentName(c, TurboTile.class)); }
        catch (RuntimeException ignored) { }
    }
}
