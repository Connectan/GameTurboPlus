package com.connectan.gameturboplus;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

class Ui {
    static final int BG = 0xFF0B0E10, CARD = 0xFF171C1F, TEXT = 0xFFF2F5F3, SUB = 0xFF8B9599, LINE = 0xFF2B3337;
    static boolean TURBO;
    static int ACCENT = 0xFF9BFF2E, PICK = 0xFF1C2A0D; // 強調色と、選択中の板の色。theme() で入れ替わる
    /** eco はライム、Turbo+ はオレンジ。 */
    static boolean theme(Context c) {
        boolean turbo = Saver.allowed(c) && !new Prefs(c).save();
        ACCENT = turbo ? 0xFFFF6A13 : 0xFF9BFF2E; PICK = turbo ? 0xFF33190A : 0xFF1C2A0D;
        TURBO = turbo;
        return turbo;
    }
    static final android.graphics.Typeface FONT = android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD_ITALIC);

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static GradientDrawable round(int color, float radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(radius); return d;
    }
    /** 左上と右下を斜めに落とした板。lineが0なら枠なし。 */
    static Drawable cut(int color, int line, float cut, float stroke) {
        return new Drawable() {
            final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            final android.graphics.Path path = new android.graphics.Path();
            @Override protected void onBoundsChange(android.graphics.Rect b) {
                float i = stroke / 2, c = Math.min(cut, b.height() / 2f), l = b.left + i, t = b.top + i, r = b.right - i, e = b.bottom - i;
                path.reset(); path.moveTo(l + c, t); path.lineTo(r, t); path.lineTo(r, e - c); path.lineTo(r - c, e); path.lineTo(l, e); path.lineTo(l, t + c); path.close();
            }
            @Override public void draw(android.graphics.Canvas v) {
                p.setStyle(android.graphics.Paint.Style.FILL); p.setColor(color); v.drawPath(path, p);
                if (line != 0) { p.setStyle(android.graphics.Paint.Style.STROKE); p.setStrokeWidth(stroke); p.setColor(line); v.drawPath(path, p); }
            }
            @Override public void setAlpha(int a) { }
            @Override public void setColorFilter(android.graphics.ColorFilter f) { }
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        };
    }
    static Drawable card(Context c, int color) { return cut(color, LINE, dp(c, 14), dp(c, 1)); }
    static Drawable press(Context c, int color, float r, int line) {
        return new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), cut(color, line, dp(c, r * .55f), dp(c, 1)), cut(Color.WHITE, 0, dp(c, r * .55f), 0));
    }
    static Drawable press(Context c, int color, float r) {
        return press(c, color, r, color == 0 || color == ACCENT ? 0 : LINE);
    }
    /** 横並びの択一ボタン。 */
    static LinearLayout chips(Context c, String[] names, int selected, IntConsumer pick) {
        LinearLayout row = new LinearLayout(c);
        for (int i = 0; i < names.length; i++) {
            final int n = i;
            TextView t = text(c, names[i], 11, TEXT);
            t.setGravity(Gravity.CENTER); t.setSingleLine();
            t.setOnClickListener(v -> { paint(c, row, n); pick.accept(n); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(c, 32), 1);
            if (i > 0) p.leftMargin = dp(c, 6);
            row.addView(t, p);
        }
        paint(c, row, selected);
        return row;
    }
    private static void paint(Context c, LinearLayout row, int on) {
        for (int i = 0; i < row.getChildCount(); i++) {
            TextView t = (TextView) row.getChildAt(i);
            t.setTextColor(i == on ? ACCENT : SUB);
            t.setBackground(press(c, i == on ? PICK : CARD, 12, i == on ? ACCENT : LINE));
        }
    }

    static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c); t.setText(s); t.setTextSize(sp); t.setTextColor(color); return t;
    }

    /** 画面が出せる最高のリフレッシュレートを使う。 */
    static void fastest(Display d, WindowManager.LayoutParams p) {
        Display.Mode now = d.getMode(), best = now;
        for (Display.Mode m : d.getSupportedModes())
            if (m.getPhysicalWidth() == now.getPhysicalWidth() && m.getPhysicalHeight() == now.getPhysicalHeight()
                && m.getRefreshRate() > best.getRefreshRate()) best = m;
        p.preferredDisplayModeId = best.getModeId();
    }

    // 窓の形の選択肢。先頭は「自動（アプリまかせ）」= Prefs.AUTO。
    private static final float[][] SHAPE_WH = {{20, 20}, {26, 15}, {24, 16}, {19, 19}, {16, 21}, {11, 22}};

    /** 窓の形の選択。文字の上に実際の比率の枠を描く。値は Prefs.AUTO(-1) 〜 4。 */
    static LinearLayout shapes(Context c, int selected, IntConsumer pick) {
        LinearLayout row = new LinearLayout(c);
        String[] shapeNames = c.getResources().getStringArray(R.array.shape_names);
        for (int j = 0; j <= Popup.SHAPE_COUNT; j++) { // j=0 が自動、以降が各形
            final int value = j - 1;
            String name = value == Prefs.AUTO ? c.getString(R.string.auto) : shapeNames[value];
            float[] wh = SHAPE_WH[j];
            TextView t = text(c, name, 10, TEXT);
            t.setGravity(Gravity.CENTER); t.setSingleLine();
            GradientDrawable box = new GradientDrawable();
            box.setCornerRadius(dp(c, 3));
            box.setBounds(0, 0, dp(c, wh[0]), dp(c, wh[1]));
            if (value == Prefs.AUTO) box.setCornerRadius(dp(c, 10)); // 自動は丸みで区別
            t.setCompoundDrawables(null, box, null, null);
            t.setCompoundDrawablePadding(dp(c, 2));
            t.setPadding(0, dp(c, 5 + (22 - wh[1]) / 2), 0, dp(c, 4));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(c, 48), 1);
            p.setMargins(dp(c, 2), 0, dp(c, 2), 0);
            row.addView(t, p);
            t.setOnClickListener(v -> { mark(row, value); pick.accept(value); });
        }
        mark(row, selected);
        return row;
    }
    static void mark(LinearLayout row, int selected) {
        Context c = row.getContext();
        for (int j = 0; j < row.getChildCount(); j++) {
            TextView t = (TextView) row.getChildAt(j);
            boolean on = (j - 1) == selected;
            t.setTextColor(on ? ACCENT : SUB);
            t.setBackground(press(c, on ? PICK : CARD, 12, on ? ACCENT : LINE));
            Drawable box = t.getCompoundDrawables()[1];
            if (box instanceof GradientDrawable) ((GradientDrawable) box).setStroke(dp(c, 1.6f), on ? ACCENT : SUB);
            t.setSelected(on);
        }
    }

    static class Grid extends BaseAdapter {
        List<Apps.App> all = new ArrayList<>(), shown = all;
        String query = "";
        java.util.Set<String> pinned = new java.util.HashSet<>();
        boolean edit;
        boolean compact; // アイコンだけの細い列
        boolean curate; // trueのときだけ通常表示を選択済みに絞る（パネル用）。メインは全表示。
        void pins(java.util.Set<String> p) { pinned = p; filter(query); }
        void setEdit(boolean e) { edit = e; filter(query); }
        void set(List<Apps.App> l) { all = l; filter(query); }
        void filter(String q) {
            query = q.trim().toLowerCase();
            // パネルでは通常時は選んだアプリだけ、編集中・未選択・メインは全アプリ
            List<Apps.App> base;
            if (edit || !curate || pinned.isEmpty()) base = all;
            else {
                base = new ArrayList<>();
                for (Apps.App a : all) if (pinned.contains(a.name.flattenToString())) base.add(a);
            }
            if (query.isEmpty()) shown = base;
            else {
                shown = new ArrayList<>();
                for (Apps.App a : base) if (a.label.toLowerCase().contains(query)) shown.add(a);
            }
            notifyDataSetChanged();
        }
        public int getCount() { return shown.size(); }
        public Apps.App getItem(int i) { return shown.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int i, View v, ViewGroup parent) {
            Context c = parent.getContext();
            if (v == null) {
                LinearLayout l = new LinearLayout(c);
                l.setOrientation(LinearLayout.VERTICAL); l.setGravity(Gravity.CENTER_HORIZONTAL);
                l.setPadding(dp(c, 4), dp(c, 10), dp(c, 4), dp(c, 8));
                l.addView(new ImageView(c), new LinearLayout.LayoutParams(dp(c, 46), dp(c, 46)));
                TextView t = text(c, "", 11, TEXT);
                t.setSingleLine(); t.setEllipsize(TextUtils.TruncateAt.END); t.setGravity(Gravity.CENTER);
                t.setPadding(0, dp(c, 5), 0, 0);
                l.addView(t, new LinearLayout.LayoutParams(-1, -2));
                v = l;
            }
            Apps.App a = shown.get(i);
            ((ImageView) ((LinearLayout) v).getChildAt(0)).setImageDrawable(a.icon);
            TextView t = (TextView) ((LinearLayout) v).getChildAt(1);
            t.setText(a.label); v.setContentDescription(a.label);
            if (compact) {
                t.setVisibility(View.GONE); v.setPadding(0, dp(c, 5), 0, dp(c, 5));
                ViewGroup.LayoutParams ip = ((LinearLayout) v).getChildAt(0).getLayoutParams();
                ip.width = ip.height = dp(c, 36);
                v.setAlpha(edit && !pinned.contains(a.name.flattenToString()) ? .4f : 1);
            }
            boolean on = edit && pinned.contains(a.name.flattenToString());
            t.setTextColor(on ? ACCENT : TEXT);
            v.setBackground(on ? cut(ACCENT & 0xFFFFFF | 0x22000000, ACCENT, dp(c, 8), dp(c, 1)) : null); // 編集中だけ、追加済みを薄い緑で示す
            return v;
        }
    }
    static GridView grid(Context c, Grid adapter, int cellDp) {
        GridView g = new GridView(c);
        g.setNumColumns(GridView.AUTO_FIT); g.setColumnWidth(dp(c, cellDp));
        g.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        g.setVerticalScrollBarEnabled(false); g.setClipToPadding(false);
        g.setSelector(press(c, 0, 14)); g.setAdapter(adapter);
        return g;
    }
}
