package com.connectan.gameturboplus;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.view.Choreographer;
import java.io.RandomAccessFile;

/**
 * スピードメーター用の実測。1秒ごとにCPUクロック負荷・温度・電池電流を読み、
 * 画面のフレームレートはChoreographerの発火数で数える。見えている間だけ動く省電力設計。
 */
class Metrics {
    interface Sink { void update(float cpu, float fps, float temp, int currentMa); }

    private final Context c;
    private final Sink sink;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final int cores = Runtime.getRuntime().availableProcessors();
    private boolean running;
    private int frames;
    private long first, last; // 数え始めと最後のフレームの時刻
    private float cpuEma = -1;

    Metrics(Context c, Sink s) { this.c = c.getApplicationContext(); this.sink = s; }

    private final Choreographer.FrameCallback frame = new Choreographer.FrameCallback() {
        @Override public void doFrame(long n) { if (running) { if (first == 0) first = n; else frames++; last = n; Choreographer.getInstance().postFrameCallback(this); } }
    };
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            float cpu = cpuLoad();
            cpuEma = cpuEma < 0 ? cpu : cpuEma * .5f + cpu * .5f;
            if (frames > 0) { // 平均でならさず、この区間で実際に出た枚数 ÷ 実際にかかった時間
                float fps = frames * 1e9f / (last - first);
                sink.update(cpuEma, fps, temp(), current());
            }
            frames = 0; first = last;
            h.postDelayed(this, 700);
        }
    };

    void start() {
        if (running) return;
        running = true; frames = 0; first = last = 0;
        Choreographer.getInstance().postFrameCallback(frame);
        h.postDelayed(tick, 300);
    }
    void stop() { running = false; h.removeCallbacks(tick); }

    /** 全コアの現在クロック / 最大クロック の平均。読めないコアは無視。 */
    private float cpuLoad() {
        float sum = 0; int n = 0;
        for (int i = 0; i < cores; i++) {
            long cur = readLong("/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq");
            long max = readLong("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq");
            if (cur > 0 && max > 0) { sum += Math.min(1f, (float) cur / max); n++; }
        }
        return n == 0 ? Math.max(0, cpuEma) : sum / n * 100f;
    }
    private float temp() {
        long t = readLong("/sys/class/thermal/thermal_zone0/temp");
        if (t > 1000) return t / 1000f;
        Intent b = battery();
        return b == null ? 0 : b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
    }
    private int current() {
        long raw = c.getSystemService(BatteryManager.class).getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        return (int) (Math.abs(raw) >= 20000 ? raw / 1000 : raw); // µA/mAの機種差を吸収
    }
    Intent battery() { return c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)); }
    int level() {
        Intent b = battery();
        return b == null ? 0 : b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / Math.max(1, b.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
    }
    boolean plugged() { Intent b = battery(); return b != null && b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0; }

    private static long readLong(String path) {
        try (RandomAccessFile f = new RandomAccessFile(path, "r")) { return Long.parseLong(f.readLine().trim()); }
        catch (Throwable t) { return -1; }
    }
}
