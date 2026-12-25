package com.connectan.gameturboplus;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

class Prefs {
    static final int AUTO = -1; // 窓の形：アプリまかせ
    final SharedPreferences p;
    Prefs(Context c) { p = c.getApplicationContext().getSharedPreferences("turbo", Context.MODE_PRIVATE); }

    int shape() { return Math.max(AUTO, Math.min(Popup.SHAPE_COUNT - 1, p.getInt("shape", AUTO))); }
    void shape(int v) { p.edit().putInt("shape", v).apply(); }
    int size() { return p.getInt("size", 90); }
    void size(int v) { p.edit().putInt("size", v).apply(); }

    boolean panel() { return p.getBoolean("panel", false); }
    void panel(boolean v) { p.edit().putBoolean("panel", v).apply(); }
    static final int ALWAYS = 0, GAME_ONLY = 1; // 取っ手を出すタイミング
    int showMode() { return p.getInt("showMode", ALWAYS); }
    void showMode(int v) { p.edit().putInt("showMode", v).apply(); }
    boolean landscapeOnly() { return p.getBoolean("landscapeOnly", false); }
    void landscapeOnly(boolean v) { p.edit().putBoolean("landscapeOnly", v).apply(); }
    boolean left() { return p.getBoolean("left", true); }
    void left(boolean v) { p.edit().putBoolean("left", v).apply(); }
    boolean save() { return p.getBoolean("save", false); } // ゲーム中は省電力（60Hz）
    void save(boolean v) { p.edit().putBoolean("save", v).apply(); }
    boolean saving() { return p.getBoolean("saving", false); } // このアプリが省電力を入れたままか（戻し忘れ防止）
    void saving(boolean v) { p.edit().putBoolean("saving", v).commit(); }
    static final int NOTCH_AUTO = 0, NOTCH_MANUAL = 1, NOTCH_OFF = 2;
    int notch() { return p.getInt("notch", NOTCH_AUTO); }
    void notch(int v) { p.edit().putInt("notch", v).apply(); }
    /** 手動のときのノッチ中心と長さ。縦持ちの画面幅に対する%（左端が0）。 */
    int notchAt() { return p.getInt("notchAt", 50); }
    void notchAt(int v) { p.edit().putInt("notchAt", v).apply(); }
    int notchLen() { return p.getInt("notchLen", 45); }
    void notchLen(int v) { p.edit().putInt("notchLen", v).apply(); }
    float handleY() { return p.getFloat("handleY", .35f); }
    void handleY(float v) { p.edit().putFloat("handleY", v).apply(); }
    boolean gauges() { return p.getBoolean("gauges", true); }
    void gauges(boolean v) { p.edit().putBoolean("gauges", v).apply(); }

    /** パネルとメイン画面に並べるアプリ（コンポーネント名）。ユーザーが追加・削除する。 */
    List<String> apps() {
        String s = p.getString("apps", "");
        return s.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(s.split("\n")));
    }
    void apps(List<String> l) { p.edit().putString("apps", String.join("\n", l)).apply(); }
    /** 指定パッケージのアプリが一覧に登録されているか（前景がゲームかの判定に使う）。 */
    boolean hasPackage(String pkg) {
        if (pkg == null) return false;
        String pre = pkg + "/";
        for (String s : apps()) if (s.startsWith(pre)) return true;
        return false;
    }
    void addApp(String key) {
        List<String> l = apps();
        if (!l.contains(key)) { l.add(key); apps(l); }
    }
    void removeApp(String key) { List<String> l = apps(); l.remove(key); apps(l); }
    void moveApp(int from, int to) {
        List<String> l = apps();
        if (from < 0 || from >= l.size() || to < 0 || to >= l.size()) return;
        l.add(to, l.remove(from)); apps(l);
    }
}
