package com.connectan.gameturboplus;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** 起動できる全アプリ。公式と違い、対応リストで絞り込まない。 */
class Apps {
    static class App { ComponentName name; String label; Drawable icon; }
    static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static List<App> cache = new ArrayList<>();

    /** 前回の一覧をすぐ渡し、読み直しが終わったらもう一度渡す。 */
    static void load(Context context, Consumer<List<App>> done) {
        Context c = context.getApplicationContext();
        if (!cache.isEmpty()) done.accept(sorted(c, cache));
        IO.execute(() -> {
            PackageManager pm = c.getPackageManager();
            List<App> l = new ArrayList<>();
            for (ResolveInfo r : pm.queryIntentActivities(
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
                if (r.activityInfo.packageName.equals(c.getPackageName())) continue;
                App a = new App();
                a.name = new ComponentName(r.activityInfo.packageName, r.activityInfo.name);
                a.label = r.loadLabel(pm).toString();
                a.icon = r.loadIcon(pm);
                l.add(a);
            }
            MAIN.post(() -> { cache = l; done.accept(sorted(c, l)); });
        });
    }

    private static List<App> sorted(Context c, List<App> in) {
        List<String> pin = new Prefs(c).apps();
        List<App> l = new ArrayList<>(in);
        Collator k = Collator.getInstance(Locale.JAPANESE);
        l.sort((a, b) -> {
            int x = pin.indexOf(a.name.flattenToString()), y = pin.indexOf(b.name.flattenToString());
            if (x != y) return x < 0 ? 1 : y < 0 ? -1 : x - y;
            return k.compare(a.label, b.label);
        });
        return l;
    }
}
