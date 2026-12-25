package com.connectan.gameturboplus;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;

public class MainActivity extends Activity {
    private Prefs prefs;
    private Ui.Grid adapter;
    private Switch panel;
    private Gauge cpuG, fpsG;
    private TextView readout;
    private View gaugeBox;
    private Metrics metrics;
    private LinearLayout shapes;

    @Override protected void onCreate(Bundle b) {
        setTheme(Ui.theme(this) ? R.style.AppTurbo : R.style.App);
        accent = Ui.ACCENT;
        super.onCreate(b);
        prefs = new Prefs(this);
        WindowManager.LayoutParams a = getWindow().getAttributes();
        Ui.fastest(getDisplay(), a);
        getWindow().setAttributes(a);
        getWindow().setDecorFitsSystemWindows(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFocusableInTouchMode(true);
        int pad = Ui.dp(this, 16);
        root.setOnApplyWindowInsetsListener((v, in) -> {
            android.graphics.Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            v.setPadding(i.left + pad, i.top + pad, i.right + pad, i.bottom);
            return WindowInsets.CONSUMED;
        });

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(this, getString(R.string.app_name), 20, Ui.TEXT);
        title.setTypeface(Ui.FONT); title.setTextColor(Ui.ACCENT);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView gear = Ui.text(this, getString(R.string.settings), 13, Ui.ACCENT);
        gear.setPadding(pad, Ui.dp(this, 8), pad, Ui.dp(this, 8));
        gear.setBackground(Ui.press(this, Ui.CARD, 16));
        gear.setOnClickListener(v -> settings());
        head.addView(gear);
        root.addView(head);

        // スピードメーター
        gaugeBox = gauges();
        add(root, gaugeBox, 10);

        // よく使うスイッチ
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(pad, Ui.dp(this, 2), pad, Ui.dp(this, 6));
        card.setBackground(Ui.card(this, 0xFF101416));
        panel = toggle(card, getString(R.string.panel_switch), prefs.panel(), on -> {
            prefs.panel(on);
            if (on && !Turbo.canOverlay(this)) askOverlay();
            Turbo.sync(this);
            TurboTile.refreshAll(this);
        });
        LinearLayout btns = new LinearLayout(this);
        btns.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        flat(btns, getString(R.string.blackout_btn), () -> blackout());
        flat(btns, getString(R.string.game_show_btn), () -> openAccess());
        card.addView(btns, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout btns2 = new LinearLayout(this);
        btns2.setPadding(0, 0, 0, Ui.dp(this, 4));
        flat(btns2, getString(R.string.official_turbo_btn), () -> Official.open(this, Official.ASSISTANT));
        card.addView(btns2, new LinearLayout.LayoutParams(-1, -2));
        add(root, card, 10);

        // アプリ一覧（タップで開く・長押しで固定/解除）
        EditText search = new EditText(this);
        search.setHint(getString(R.string.search_hint));
        search.setTextSize(14); search.setTextColor(Ui.TEXT); search.setHintTextColor(Ui.SUB); search.setSingleLine();
        search.setBackground(Ui.card(this, 0xFF101416));
        search.setPadding(pad, 0, pad, 0);
        add(root, search, 10);
        LinearLayout.LayoutParams slp = (LinearLayout.LayoutParams) search.getLayoutParams();
        slp.height = Ui.dp(this, 38);

        adapter = new Ui.Grid();
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { adapter.filter(s.toString()); }
            public void afterTextChanged(Editable e) { }
        });
        GridView grid = Ui.grid(this, adapter, 76);
        grid.setPadding(0, Ui.dp(this, 6), 0, pad);
        grid.setOnItemClickListener((p, v, i, id) -> Popup.open(this, adapter.getItem(i).name, prefs.shape(), prefs.size()));
        grid.setOnItemLongClickListener((p, v, i, id) -> { menu(adapter.getItem(i)); return true; });
        root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    static boolean wantSettings; // パネルの設定ボタンから来た
    private int accent;

    @Override protected void onResume() {
        super.onResume();
        if (accent != Ui.ACCENT) { recreate(); return; } // パネル側で eco / Turbo+ が変わった
        if (wantSettings) { wantSettings = false; getWindow().getDecorView().post(this::settings); }
        panel.setChecked(prefs.panel() && Settings.canDrawOverlays(this));
        gaugeBox.setVisibility(prefs.gauges() ? View.VISIBLE : View.GONE);
        startMetrics();
        Turbo.sync(this);
        adapter.pins(new java.util.HashSet<>(prefs.apps()));
        Apps.load(this, adapter::set);
    }

    @Override protected void onPause() { super.onPause(); if (metrics != null) metrics.stop(); }

    private void startMetrics() {
        if (!prefs.gauges()) return;
        if (metrics == null) metrics = new Metrics(this, (cpu, fps, temp, ma) -> {
            cpuG.set(cpu); fpsG.set(fps);
            readout.setText(metrics.level() + "%・" + getString(metrics.plugged() ? R.string.charging : R.string.unplugged)
                + "・" + getString(R.string.battery) + " " + (ma > 0 ? "+" : "") + ma + "mA・" + (Math.round(temp * 10) / 10f) + "℃");
        });
        metrics.start();
    }

    /** スピードメーターの2つ組と、下の実測テキスト。 */
    private View gauges() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(this);
        cpuG = new Gauge(this); cpuG.config("CPU", "%", 100);
        fpsG = new Gauge(this); fpsG.config("FPS", "fps", 120, true);
        boolean port = getResources().getConfiguration().orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        int gaugeH = Ui.dp(this, port ? 112 : 130); // 縦画面では小さめに
        row.addView(cpuG, new LinearLayout.LayoutParams(0, gaugeH, 1));
        row.addView(fpsG, new LinearLayout.LayoutParams(0, gaugeH, 1));
        box.addView(row, new LinearLayout.LayoutParams(-1, -2));
        readout = Ui.text(this, "", 12, Ui.SUB);
        readout.setGravity(Gravity.CENTER);
        box.addView(readout, new LinearLayout.LayoutParams(-1, -2));
        return box;
    }

    private void add(LinearLayout root, View v, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = Ui.dp(this, top);
        root.addView(v, p);
    }

    private void flat(LinearLayout row, String label, Runnable r) {
        TextView t = Ui.text(this, label, 13, Ui.TEXT);
        t.setGravity(Gravity.CENTER); t.setSingleLine();
        t.setBackground(Ui.press(this, Ui.CARD, 14));
        t.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(this, 36), 1);
        if (row.getChildCount() > 0) p.leftMargin = Ui.dp(this, 8);
        row.addView(t, p);
    }

    private void askOverlay() {
        Toast.makeText(this, getString(R.string.overlay_perm_toast), Toast.LENGTH_LONG).show();
        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
    }

    private void blackout() {
        if (!Turbo.canOverlay(this)) { askOverlay(); return; }
        Turbo.blackout(this);
        Toast.makeText(this, getString(R.string.blackout_toast), Toast.LENGTH_SHORT).show();
    }

    /** ゲーム中にも取っ手を出すためのユーザー補助設定を開く。 */
    private void openAccess() {
        if (Turbo.accessEnabled(this)) { Toast.makeText(this, getString(R.string.access_on_toast), Toast.LENGTH_SHORT).show(); return; }
        new AlertDialog.Builder(this).setTitle(R.string.game_show_btn)
            .setMessage(R.string.access_message)
            .setNegativeButton(R.string.close, null)
            .setPositiveButton(R.string.open_settings, (d, i) -> {
                try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
                catch (RuntimeException e) { Toast.makeText(this, getString(R.string.open_settings_failed), Toast.LENGTH_SHORT).show(); }
            }).show();
    }

    /** 使用頻度の低い設定はまとめてダイアログに。 */
    private void settings() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 20);
        v.setPadding(pad, Ui.dp(this, 8), pad, 0);

        toggle(v, getString(R.string.show_meter), prefs.gauges(), on -> {
            prefs.gauges(on);
            gaugeBox.setVisibility(on ? View.VISIBLE : View.GONE);
            if (on) startMetrics(); else if (metrics != null) metrics.stop();
        });
        toggle(v, getString(R.string.landscape_only), prefs.landscapeOnly(), on -> { prefs.landscapeOnly(on); Turbo.sync(this); });
        toggle(v, getString(R.string.handle_left), prefs.left(), on -> { prefs.left(on); Turbo.sync(this); });
        modeChooser(v);
        notchChooser(v);

        v.addView(Ui.text(this, getString(R.string.popup_shape), 13, Ui.SUB));
        shapes = Ui.shapes(this, prefs.shape(), prefs::shape);
        v.addView(shapes, new LinearLayout.LayoutParams(-1, -2));
        v.addView(Ui.text(this, getString(R.string.auto_desc), 11, Ui.SUB));

        LinearLayout size = new LinearLayout(this);
        size.setGravity(Gravity.CENTER_VERTICAL);
        TextView st = Ui.text(this, getString(R.string.size_label, prefs.size()), 13, Ui.SUB);
        size.addView(st, new LinearLayout.LayoutParams(Ui.dp(this, 92), -2));
        SeekBar bar = new SeekBar(this);
        bar.setMin(50); bar.setMax(100); bar.setProgress(prefs.size());
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int val, boolean u) { st.setText(getString(R.string.size_label, val)); }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { prefs.size(s.getProgress()); }
        });
        size.addView(bar, new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1));
        v.addView(size, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout pins = new LinearLayout(this);
        TextView p1 = Ui.text(this, getString(R.string.pin_space), 13, Ui.ACCENT);
        p1.setGravity(Gravity.CENTER); p1.setSingleLine();
        p1.setBackground(Ui.press(this, Ui.CARD, 14));
        p1.setOnClickListener(x -> pinned(Official.pin(this, Official.SPACE)));
        pins.addView(p1, new LinearLayout.LayoutParams(-1, Ui.dp(this, 44)));
        v.addView(pins, lp(10));

        ScrollView sc = new ScrollView(this);
        sc.addView(v);
        new AlertDialog.Builder(this).setTitle(R.string.settings).setView(sc).setPositiveButton(R.string.close, null).show();
    }

    /** 常時 / ゲーム中のみ の選択。 */
    private void modeChooser(LinearLayout v) {
        v.addView(Ui.text(this, getString(R.string.show_timing), 13, Ui.SUB), lp(10));
        LinearLayout row = new LinearLayout(this);
        final TextView[] mt = new TextView[2];
        final String[] mn = {getString(R.string.mode_always), getString(R.string.mode_game_only)};
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            TextView t = Ui.text(this, mn[i], 13, Ui.TEXT);
            t.setGravity(Gravity.CENTER); t.setSingleLine();
            t.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
            t.setOnClickListener(x -> {
                prefs.showMode(idx);
                paintModes(mt);
                Turbo.sync(this);
                if (idx == Prefs.GAME_ONLY && !Turbo.canOverlay(this)) openAccess();
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) p.leftMargin = Ui.dp(this, 8);
            row.addView(t, p);
            mt[i] = t;
        }
        paintModes(mt);
        v.addView(row, new LinearLayout.LayoutParams(-1, -2));
        v.addView(Ui.text(this, getString(R.string.mode_game_only_desc), 11, Ui.SUB));
    }

    private void chip(TextView t, boolean on) {
        t.setTextColor(on ? Ui.ACCENT : Ui.SUB);
        t.setBackground(Ui.press(this, on ? Ui.PICK : Ui.CARD, 12, on ? Ui.ACCENT : Ui.LINE));
    }

    /** ノッチをよける方法。手動なら位置と長さをスライダーで合わせる。 */
    private void notchChooser(LinearLayout v) {
        v.addView(Ui.text(this, getString(R.string.notch), 13, Ui.SUB), lp(10));
        LinearLayout row = new LinearLayout(this), manual = new LinearLayout(this);
        manual.setOrientation(LinearLayout.VERTICAL);
        manual.setVisibility(prefs.notch() == Prefs.NOTCH_MANUAL ? View.VISIBLE : View.GONE);
        int[] names = {R.string.auto, R.string.notch_manual, R.string.notch_off};
        for (int i = 0; i < 3; i++) {
            final int n = i;
            TextView t = Ui.text(this, getString(names[i]), 13, Ui.TEXT);
            t.setGravity(Gravity.CENTER);
            chip(t, prefs.notch() == i);
            t.setOnClickListener(x -> {
                prefs.notch(n);
                for (int j = 0; j < 3; j++) chip((TextView) row.getChildAt(j), j == n);
                manual.setVisibility(n == Prefs.NOTCH_MANUAL ? View.VISIBLE : View.GONE);
                Turbo.sync(this);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(this, 36), 1);
            if (i > 0) p.leftMargin = Ui.dp(this, 6);
            row.addView(t, p);
        }
        v.addView(row, lp(4));
        slider(manual, R.string.notch_at, 0, 100, prefs.notchAt(), prefs::notchAt);
        slider(manual, R.string.notch_len, 5, 80, prefs.notchLen(), prefs::notchLen);
        v.addView(manual, new LinearLayout.LayoutParams(-1, -2));
        v.addView(Ui.text(this, getString(R.string.notch_desc), 11, Ui.SUB));
    }

    private void slider(LinearLayout to, int label, int min, int max, int now, java.util.function.IntConsumer set) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = Ui.text(this, getString(label, now), 13, Ui.SUB);
        row.addView(t, new LinearLayout.LayoutParams(Ui.dp(this, 92), -2));
        SeekBar bar = new SeekBar(this);
        bar.setMin(min); bar.setMax(max); bar.setProgress(now);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int val, boolean u) { t.setText(getString(label, val)); }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { set.accept(s.getProgress()); Turbo.sync(MainActivity.this); }
        });
        row.addView(bar, new LinearLayout.LayoutParams(0, Ui.dp(this, 36), 1));
        to.addView(row);
    }

    private void paintModes(TextView[] mt) {
        for (int i = 0; i < mt.length; i++) {
            boolean on = prefs.showMode() == i;
            chip(mt[i], on);
        }
    }

    private LinearLayout.LayoutParams lp(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = Ui.dp(this, top); return p;
    }

    private void pinned(boolean ok) {
        if (ok) { Toast.makeText(this, getString(R.string.pin_toast), Toast.LENGTH_LONG).show(); return; }
        new AlertDialog.Builder(this).setTitle(R.string.perm_needed_title)
            .setMessage(R.string.pin_perm_message)
            .setNegativeButton(R.string.close, null)
            .setPositiveButton(R.string.open_settings, (d, i) -> startActivity(new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())))).show();
    }

    interface Toggle { void set(boolean on); }
    private Switch toggle(LinearLayout to, String label, boolean on, Toggle t) {
        Switch s = new Switch(this);
        s.setText(label); s.setTextSize(14); s.setTextColor(Ui.TEXT); s.setChecked(on);
        s.setOnClickListener(v -> t.set(s.isChecked()));
        to.addView(s, new LinearLayout.LayoutParams(-1, Ui.dp(this, 44)));
        return s;
    }

    private void menu(Apps.App a) {
        String key = a.name.flattenToString();
        List<String> list = prefs.apps();
        boolean has = list.contains(key);
        new AlertDialog.Builder(this).setTitle(a.label).setItems(new String[]{
            getString(has ? R.string.unpin_item : R.string.pin_item), getString(R.string.pin_popup_home)}, (d, i) -> {
            if (i == 0) {
                if (has) prefs.removeApp(key); else prefs.addApp(key);
                adapter.pins(new java.util.HashSet<>(prefs.apps()));
                Apps.load(this, adapter::set);
            } else pinned(Official.pin(this, "popup:" + key, a.label, a.icon, new Intent(Intent.ACTION_MAIN)
                .setClass(this, PopupActivity.class).putExtra("app", key).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        }).show();
    }
}
