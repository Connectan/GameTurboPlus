package com.connectan.gameturboplus;

import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.provider.Settings;
import android.view.Display;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 取っ手・引き出しパネル・画面オフを描く共通処理。ウィンドウの種類を差し替えられるので、
 * 通常の「重ねて表示」(TYPE_APPLICATION_OVERLAY) でも、ゲーム中でも消えにくい
 * ユーザー補助 (TYPE_ACCESSIBILITY_OVERLAY) でも、同じ見た目で動く。
 */
class Overlay {
    private static final PathInterpolator EASE = new PathInterpolator(.2f, 0, 0, 1);
    private final Context ui;
    private final WindowManager wm;
    private final int type;
    private final Prefs prefs;
    private final Runnable onStop; // 画面オフだけのために起動していたとき片付ける合図
    private View handle;
    private WindowManager.LayoutParams handleAt;
    private FrameLayout panel;
    private Metrics panelMetrics;
    private View black;
    private boolean closing;
    private boolean want; // 取っ手を見せたいか（ゲーム中のみモードで切り替わる）

    Overlay(Context ui, WindowManager wm, int type, Runnable onStop) {
        this.ui = ui; this.wm = wm; this.type = type; this.prefs = new Prefs(ui); this.onStop = onStop;
        Ui.theme(ui);
        ui.getSystemService(DisplayManager.class).registerDisplayListener(turn, null);
    }

    // 横向きのまま左右を入れ替える回転は設定変更として届かないので、画面側を見る
    private int turned = -1;
    private final DisplayManager.DisplayListener turn = new DisplayManager.DisplayListener() {
        public void onDisplayAdded(int id) { }
        public void onDisplayRemoved(int id) { }
        public void onDisplayChanged(int id) {
            if (id != Display.DEFAULT_DISPLAY || display().getRotation() == turned) return;
            rotated();
        }
    };
    void release() { ui.getSystemService(DisplayManager.class).unregisterDisplayListener(turn); removeAll(); }

    /** 横画面で取っ手側の端にあるノッチ。無ければnull。 */
    private Rect notch(boolean left) {
        Point s = screen();
        int mode = prefs.notch(), rot = display().getRotation();
        if (mode == Prefs.NOTCH_OFF || s.x < s.y) return null;
        android.view.DisplayCutout cut = display().getCutout();
        Rect real = null;
        if (cut != null) for (Rect r : cut.getBoundingRects())
            if (left ? r.left <= 0 : r.right >= s.x) real = new Rect(r);
        if (mode == Prefs.NOTCH_AUTO) return real;
        if ((rot == android.view.Surface.ROTATION_90) != left) return null; // ノッチは反対側
        float at = prefs.notchAt() / 100f;
        if (rot == android.view.Surface.ROTATION_90) at = 1 - at;
        int mid = Math.round(s.y * at), half = Math.round(s.y * prefs.notchLen() / 200f), deep = real != null ? real.width() : Ui.dp(ui, 34);
        return new Rect(left ? 0 : s.x - deep, mid - half, left ? deep : s.x, mid + half);
    }

    boolean accessibility() { return type == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY; }

    private WindowManager.LayoutParams params(int w, int h, int flags) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h, type,
            flags | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
        p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        p.setFitInsetsTypes(0);
        return p;
    }

    private Display display() {
        return ui.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
    }

    private Point screen() {
        return Popup.screen(ui);
    }

    /** 設定に合わせて取っ手を出す・消す。 */
    void refresh() {
        removePanel();
        place();
    }

    /** ウィンドウは外さず表示だけ切り替える。ゲーム中に追加し直すと公式ゲームターボに消されるため。 */
    void handleVisible(boolean v) {
        want = v;
        if (handle == null) place(); else showHandle();
    }

    /** 画面が回転した。ウィンドウは外さず、位置と表示だけ合わせ直す。 */
    void rotated() {
        turned = display().getRotation();
        removePanel();
        fit();
        // ノッチの値が遅れて変わることと、休止明けの取りこぼしに備えて、落ち着いた頃にもう一度合わせる
        if (handle != null) handle.postDelayed(this::fit, 400);
    }

    private void fit() {
        if (handle == null) return;
        turned = display().getRotation();
        handleAt.y = handleTop();
        showHandle();
    }

    /** 隠すときも窓は生かし、透明・タッチ無効にするだけ。システムからは「常時」と同じに見える。 */
    private void showHandle() {
        Point s = screen();
        boolean on = (want || prefs.showMode() == Prefs.ALWAYS || s.x > s.y) && !(prefs.landscapeOnly() && s.x < s.y);
        handleAt.alpha = !on ? 0 : want || s.x > s.y ? 1 : .45f; // ゲーム中以外は控えめに半透明
        if (on) handleAt.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        else handleAt.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        try { wm.updateViewLayout(handle, handleAt); } catch (RuntimeException ignored) { }
        boolean game = on && (want || s.x > s.y);
        if (game && !gaming) handle.postDelayed(this::intro, 500); // 回転が落ち着いてから
        gaming = game;
        Saver.apply(ui, game);
        if (!game && introRun != null) introRun.cancel();
    }

    private boolean gaming; // ゲーム中とみなしているか。入った瞬間だけ合図を出す
    private Intro intro;
    private android.animation.ValueAnimator introRun;

    /** ゲームに入った合図。触れない小窓なので操作の邪魔をしない。 */
    private void intro() {
        if (!gaming || handle == null || panel != null || intro != null) return;
        boolean left = prefs.left();
        Intro v = new Intro(ui, left);
        int w = Math.min(Ui.dp(ui, 230), screen().x), h = Ui.dp(ui, 58);
        WindowManager.LayoutParams at = params(w, h, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        at.gravity = Gravity.TOP | (left ? Gravity.LEFT : Gravity.RIGHT);
        at.x = Ui.dp(ui, 10); // 取っ手のすぐ横
        at.y = handleAt.y + (handleAt.height - h) / 2;
        at.alpha = .8f; // これより濃いと、下のゲームへのタッチをOSが止める
        try { wm.addView(v, at); } catch (RuntimeException e) { return; }
        intro = v;
        introRun = android.animation.ValueAnimator.ofFloat(0, 1).setDuration(Intro.MS);
        introRun.setInterpolator(null);
        introRun.addUpdateListener(a -> v.at((float) a.getAnimatedValue()));
        introRun.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) {
                try { wm.removeView(v); } catch (RuntimeException ignored) { }
                intro = null;
                if (handle == null) return;
                View bar = ((FrameLayout) handle).getChildAt(0); // 最後に取っ手が伸びて、場所を知らせる
                bar.setScaleY(.2f); bar.setScaleX(2);
                bar.animate().scaleX(1).scaleY(1).setDuration(420).setInterpolator(EASE).start();
            }
        });
        introRun.start();
        View grip = ((FrameLayout) handle).getChildAt(0);
        grip.setScaleX(2); grip.animate().scaleX(1).setDuration(420).setInterpolator(EASE).start();
    }

    private int handleTop() {
        int h = Ui.dp(ui, 84), room = screen().y - h, y = Math.round(room * prefs.handleY());
        Rect n = notch(prefs.left());
        if (n == null || y + h <= n.top || y >= n.bottom) return y;
        int up = n.top - h, down = n.bottom;
        if (up < 0 && down > room) return y + h / 2 < n.centerY() ? 0 : room; // どちらにも収まらなければ端へ
        return down > room || up >= 0 && y - up <= down - y ? up : down;
    }

    void removeAll() {
        gaming = false;
        Saver.apply(ui, false);
        if (introRun != null) introRun.cancel();
        removeBlack();
        removePanel();
        if (handle != null) { try { wm.removeView(handle); } catch (RuntimeException ignored) { } handle = null; }
    }

    private void place() {
        if (handle != null) { try { wm.removeView(handle); } catch (RuntimeException ignored) { } handle = null; }
        if (!prefs.panel()) return;
        boolean left = prefs.left();
        int w = Ui.dp(ui, 22), h = Ui.dp(ui, 84);
        FrameLayout v = new FrameLayout(ui) {
            @Override protected void onConfigurationChanged(android.content.res.Configuration c) {
                super.onConfigurationChanged(c);
                post(Overlay.this::fit); // 画面側の通知と二重に見張る
            }
        };
        View bar = new View(ui);
        bar.setBackground(grip());
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(Ui.dp(ui, 5), Ui.dp(ui, 60),
            (left ? Gravity.LEFT : Gravity.RIGHT) | Gravity.CENTER_VERTICAL);
        bp.leftMargin = bp.rightMargin = Ui.dp(ui, 3);
        v.addView(bar, bp);
        v.setContentDescription(ui.getString(R.string.open_panel_desc));
        v.addOnLayoutChangeListener((x, l, t, r, b, ol, ot, or, ob) ->
            x.setSystemGestureExclusionRects(java.util.Collections.singletonList(new Rect(0, 0, r - l, b - t))));
        handleAt = params(w, h, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        handleAt.gravity = Gravity.TOP | (left ? Gravity.LEFT : Gravity.RIGHT);
        handleAt.y = handleTop();
        int slop = Ui.dp(ui, 10);
        v.setOnTouchListener(new View.OnTouchListener() {
            float x0, y0; int start; boolean moving, opened;
            @Override public boolean onTouch(View view, MotionEvent e) {
                float dx = (e.getRawX() - x0) * (left ? 1 : -1), dy = e.getRawY() - y0;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        x0 = e.getRawX(); y0 = e.getRawY(); start = handleAt.y; moving = opened = false; return true;
                    case MotionEvent.ACTION_MOVE:
                        if (!opened && !moving && dx > slop && dx > Math.abs(dy)) { opened = true; open(); }
                        if (!opened && (moving || Math.abs(dy) > slop * 2)) {
                            moving = true;
                            handleAt.y = Math.max(0, Math.min(screen().y - h, start + Math.round(dy)));
                            try { wm.updateViewLayout(view, handleAt); } catch (RuntimeException ignored) { }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moving) { prefs.handleY(handleAt.y / (float) (screen().y - h)); rotated(); }
                        else if (!opened) open();
                        return true;
                }
                return true;
            }
        });
        try { wm.addView(v, handleAt); handle = v; showHandle(); } catch (RuntimeException ignored) { }
    }

    private android.graphics.drawable.Drawable grip() { return Ui.round(Ui.ACCENT & 0xFFFFFF | 0xD9000000, Ui.dp(ui, 3)); }

    /** eco / Turbo+ の切替。窓は開いたまま中身だけ新しい色に溶け替える。 */
    private void mode(boolean save) {
        if (prefs.save() == save || panel == null || closing) return;
        prefs.save(save);
        Saver.apply(ui, gaming);
        Ui.theme(ui);
        if (handle != null) ((FrameLayout) handle).getChildAt(0).setBackground(grip());
        show(true);
    }

    private void open() { if (panel == null) show(false); }

    private Gauge cpuNow, fpsNow; // 差し替えのとき針の位置を引き継ぐ

    /** パネルを出す。swap なら、開いているパネルの中身を新しい色に差し替える。 */
    private void show(boolean swap) {
        FrameLayout old = swap ? panel : null;
        if (panelMetrics != null) { panelMetrics.stop(); panelMetrics = null; }
        Point s = screen();
        boolean left = prefs.left(), land = s.x > s.y;
        boolean only = !land && !want; // 縦画面でゲーム中でないなら、アプリ列だけ
        int width = only ? Ui.dp(ui, 58) : Math.min(Math.round(s.x * .94f), Ui.dp(ui, 338));
        FrameLayout root = old != null ? old : new FrameLayout(ui) {
            @Override public boolean dispatchKeyEvent(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP) close(null); return true; }
                return super.dispatchKeyEvent(e);
            }
        };
        root.setBackgroundColor(0x66000000);
        root.setOnClickListener(v -> close(null));
        LinearLayout box = new LinearLayout(ui); // 左=アプリ列、右=メーター
        box.setClickable(true);
        int pad = Ui.dp(ui, 12);
        Ui.Grid adapter = new Ui.Grid();
        adapter.curate = adapter.compact = true;
        adapter.pins(new java.util.HashSet<>(prefs.apps()));

        LinearLayout rail = new LinearLayout(ui);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setBackground(Ui.card(ui, 0xF20B0E10));
        rail.setPadding(Ui.dp(ui, 6), Ui.dp(ui, 8), Ui.dp(ui, 6), Ui.dp(ui, 8));
        GridView grid = Ui.grid(ui, adapter, 44);
        grid.setNumColumns(1); grid.setClipToPadding(true);
        rail.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        android.widget.ImageView edit = new android.widget.ImageView(ui);
        edit.setImageResource(R.drawable.ic_edit);
        edit.setColorFilter(Ui.ACCENT);
        edit.setContentDescription(ui.getString(R.string.edit));
        edit.setScaleType(android.widget.ImageView.ScaleType.CENTER);
        edit.setBackground(Ui.press(ui, Ui.CARD, 14));
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(-1, Ui.dp(ui, 34));
        ep.topMargin = Ui.dp(ui, 6);
        rail.addView(edit, ep);
        if (only) { // メーター側が無いので、設定への入口もここに置く
            android.widget.ImageView tune = new android.widget.ImageView(ui);
            tune.setImageResource(R.drawable.ic_tune);
            tune.setColorFilter(Ui.TEXT);
            tune.setContentDescription(ui.getString(R.string.settings));
            tune.setScaleType(android.widget.ImageView.ScaleType.CENTER);
            tune.setBackground(Ui.press(ui, Ui.CARD, 14));
            tune.setOnClickListener(v -> close(this::settings));
            rail.addView(tune, new LinearLayout.LayoutParams(ep));
        }
        box.addView(rail, new LinearLayout.LayoutParams(Ui.dp(ui, 58), -1));

        LinearLayout dash = new LinearLayout(ui);
        dash.setOrientation(LinearLayout.VERTICAL);
        dash.setBackground(Ui.card(ui, 0xF20B0E10));
        dash.setPadding(pad, Ui.dp(ui, 10), pad, pad);
        LinearLayout bar = new LinearLayout(ui);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(ui, ui.getString(R.string.app_name), 14, Ui.ACCENT);
        title.setTypeface(Ui.FONT);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView setup = Ui.text(ui, ui.getString(R.string.settings), 11, Ui.TEXT);
        setup.setPadding(pad, Ui.dp(ui, 5), pad, Ui.dp(ui, 5));
        setup.setBackground(Ui.press(ui, Ui.CARD, 12));
        setup.setOnClickListener(v -> close(this::settings));
        bar.addView(setup);
        dash.addView(bar);

        LinearLayout gaugeRow = new LinearLayout(ui);
        Gauge cpuG = new Gauge(ui); cpuG.config("CPU", "%", 100);
        Gauge fpsG = new Gauge(ui); fpsG.config("FPS", "fps", 120, true);
        if (swap) { cpuG.from(cpuNow); fpsG.from(fpsNow); }
        cpuNow = cpuG; fpsNow = fpsG;
        gaugeRow.setClipChildren(false); dash.setClipChildren(false); dash.setClipToPadding(false); // 光をメーターの外へにじませる
        gaugeRow.addView(cpuG, new LinearLayout.LayoutParams(0, -1, 1));
        gaugeRow.addView(fpsG, new LinearLayout.LayoutParams(0, -1, 1));
        dash.addView(gaugeRow, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView power = Ui.text(ui, "", 11, Ui.SUB);
        power.setGravity(Gravity.CENTER); power.setTypeface(Ui.FONT);
        dash.addView(power, new LinearLayout.LayoutParams(-1, -2));
        panelMetrics = new Metrics(ui, (cpu, fps, temp, ma) -> {
            cpuG.set(cpu); fpsG.set(fps);
            power.setText((Math.round(temp * 10) / 10f) + "℃  /  " + ui.getString(R.string.battery) + " " + (ma > 0 ? "+" : "") + ma + "mA");
        });
        if (!only) panelMetrics.start(); // 見えない計測はしない

        LinearLayout tools = new LinearLayout(ui);
        tools.setPadding(0, Ui.dp(ui, 8), 0, Ui.dp(ui, 8));
        panelButton(tools, ui.getString(R.string.blackout_btn), () -> close(this::blackout));
        dash.addView(tools, new LinearLayout.LayoutParams(-1, -2));
        if (Saver.allowed(ui)) {
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
            rp.bottomMargin = Ui.dp(ui, 8);
            dash.addView(Ui.chips(ui, ui.getResources().getStringArray(R.array.rate_names), prefs.save() ? 0 : 1, v -> mode(v == 0)), rp);
        }
        dash.addView(Ui.shapes(ui, prefs.shape(), prefs::shape), new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(0, -1, 1);
        dp.leftMargin = Ui.dp(ui, 6);
        if (!only) box.addView(dash, dp);

        // 編集中は全アプリを出し、タップで追加・削除。未追加は薄く表示
        edit.setOnClickListener(v -> {
            adapter.setEdit(!adapter.edit);
            edit.setImageResource(adapter.edit ? R.drawable.ic_done : R.drawable.ic_edit);
            edit.setContentDescription(ui.getString(adapter.edit ? R.string.done : R.string.edit));
        });
        grid.setOnItemClickListener((p, v, i, id) -> {
            Apps.App a = adapter.getItem(i);
            if (adapter.edit) {
                String key = a.name.flattenToString();
                if (prefs.apps().contains(key)) prefs.removeApp(key); else prefs.addApp(key);
                adapter.pins(new java.util.HashSet<>(prefs.apps()));
            } else close(() -> Popup.open(ui, a.name, prefs.shape(), prefs.size()));
        });

        // 通常表示のとき、長押しでつまんで置いた位置へ並べ替え
        grid.setOnItemLongClickListener((p, v, i, id) -> !adapter.edit && !prefs.apps().isEmpty()
            && v.startDragAndDrop(null, new View.DragShadowBuilder(v), adapter.getItem(i).name.flattenToString(), 0));
        grid.setOnDragListener((v, e) -> {
            if (e.getAction() == DragEvent.ACTION_DROP) {
                int to = grid.pointToPosition(grid.getWidth() / 2, Math.round(e.getY()));
                java.util.List<String> l = prefs.apps();
                int src = l.indexOf((String) e.getLocalState());
                int dst = to < 0 ? l.size() - 1 : l.indexOf(adapter.getItem(to).name.flattenToString());
                if (src >= 0 && dst >= 0 && src != dst) {
                    prefs.moveApp(src, dst);
                    Apps.load(ui, x -> { if (panel == root) adapter.set(x); }); // 新しい順で並べ直す
                }
            }
            return true;
        });

        FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(width,
            Math.min(s.y - Ui.dp(ui, 20), Ui.dp(ui, only ? 420 : Saver.allowed(ui) ? 308 : 268)), (left ? Gravity.LEFT : Gravity.RIGHT) | Gravity.TOP);
        int m = Ui.dp(ui, 10);
        at.setMargins(m, m, m, m);
        // パネルの上端を、見えているバーの上端に揃える。下にはみ出すときだけ上へずらす
        int edge = Ui.dp(ui, land ? 10 : 40);
        at.topMargin = Math.max(edge, Math.min(s.y - at.height - edge, handleAt.y + (handleAt.height - Ui.dp(ui, 60)) / 2));
        Rect hole = notch(left);
        if (hole != null) { if (left) at.leftMargin += hole.width(); else at.rightMargin += hole.width(); }
        if (old != null) {
            View gone = root.getChildAt(0);
            for (int i = root.getChildCount() - 1; i > 0; i--) root.removeViewAt(i);
            box.setAlpha(0);
            root.addView(box, at);
            Apps.load(ui, l -> { // アイコンが揃ってから溶け替える
                if (panel != root || closing) return;
                adapter.set(l);
                box.animate().alpha(1).setDuration(200).withEndAction(() -> root.removeView(gone));
                if (prefs.save()) return;
                cpuG.rev(); fpsG.rev();
            });
            return;
        }
        root.addView(box, at);

        WindowManager.LayoutParams p = params(-1, -1, 0);
        // 縦画面ではステータスバーを隠さない（閉じた瞬間に戻ってちらつくため）
        if (land) root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        float off = (width + m) * (left ? -1 : 1);
        box.setTranslationX(off);
        root.setAlpha(0);
        try { wm.addView(root, p); } catch (RuntimeException e) { return; }
        panel = root;
        closing = false;
        root.animate().alpha(1).setDuration(160);
        box.animate().translationX(0).setDuration(260).setInterpolator(EASE).withLayer();
        Apps.load(ui, l -> { if (panel == root) adapter.set(l); });
    }

    private void panelButton(LinearLayout row, String label, Runnable r) {
        TextView t = Ui.text(ui, label, 12, Ui.TEXT);
        t.setGravity(Gravity.CENTER); t.setSingleLine();
        t.setBackground(Ui.press(ui, Ui.CARD, 14));
        t.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(ui, 34), 1);
        if (row.getChildCount() > 0) p.leftMargin = Ui.dp(ui, 8);
        row.addView(t, p);
    }

    private void close(Runnable then) {
        FrameLayout root = panel;
        if (root == null || closing) return;
        closing = true;
        if (panelMetrics != null) { panelMetrics.stop(); panelMetrics = null; }
        for (int i = root.getChildCount() - 1; i > 0; i--) root.removeViewAt(i); // 演出の途中でも畳む
        View box = root.getChildAt(0);
        box.animate().translationX(box.getWidth() * (prefs.left() ? -1.1f : 1.1f)).setDuration(180).setInterpolator(EASE).withLayer();
        root.animate().alpha(0).setDuration(180).withEndAction(() -> {
            // 透明な最後の1コマが画面に出てから窓を外す。すぐ外すと直前の絵が一瞬残ってちらつく
            box.setVisibility(View.INVISIBLE);
            root.setBackground(null);
            root.postOnAnimation(() -> root.postOnAnimation(() -> root.postOnAnimation(() -> { if (panel == root) removePanel(); })));
        });
        if (then != null) then.run();
    }

    /** このアプリの設定を、ゲームを離れずポップアップで開く。 */
    private void settings() {
        MainActivity.wantSettings = true;
        Popup.open(ui, new android.content.ComponentName(ui, MainActivity.class), 4, prefs.size());
    }

    private void removePanel() {
        if (panelMetrics != null) { panelMetrics.stop(); panelMetrics = null; }
        if (panel != null) { FrameLayout r = panel; panel = null; try { wm.removeView(r); } catch (RuntimeException ignored) { } }
    }

    /** 画面だけ消す。真っ黒・バックライト最小のまま下のゲームは動き続ける。スワイプで戻る。 */
    void blackout() {
        if (black != null) return;
        if (!accessibility() && !Settings.canDrawOverlays(ui)) return;
        FrameLayout v = new FrameLayout(ui);
        v.setBackgroundColor(0xFF000000);
        TextView hint = Ui.text(ui, ui.getString(R.string.swipe_back), 13, 0x66FFFFFF);
        v.addView(hint, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        hint.animate().alpha(0).setStartDelay(1500).setDuration(900);

        WindowManager.LayoutParams p = params(-1, -1, WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        p.screenBrightness = 0.01f;
        p.gravity = Gravity.TOP | Gravity.LEFT;
        int slop = Ui.dp(ui, 48);
        v.setOnTouchListener(new View.OnTouchListener() {
            float x0, y0;
            @Override public boolean onTouch(View view, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: x0 = e.getRawX(); y0 = e.getRawY(); return true;
                    case MotionEvent.ACTION_MOVE:
                        if (Math.abs(e.getRawX() - x0) > slop || Math.abs(e.getRawY() - y0) > slop) removeBlack();
                        return true;
                }
                return true;
            }
        });
        v.setFocusableInTouchMode(true);
        v.setOnKeyListener((view, code, e) -> { if (code == KeyEvent.KEYCODE_BACK) { removeBlack(); return true; } return false; });
        v.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        try { wm.addView(v, p); black = v; v.requestFocus(); } catch (RuntimeException ignored) { }
    }

    private void removeBlack() {
        if (black != null) { try { wm.removeView(black); } catch (RuntimeException ignored) { } black = null; }
        if (!prefs.panel() && onStop != null) onStop.run();
    }
}
