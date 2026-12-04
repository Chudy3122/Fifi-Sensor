package pl.fifisensor.dash;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.View;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Widok na InTouch: bitmapa tla, odswiezanie i dotyk. Logika ekranow jest w Ui. */
final class DashView extends View implements Ui.Host {
    private final VehicleData data;
    private final SharedPreferences prefs;
    private final Ui ui;
    private Bitmap background;
    private int bgKind = -1;
    private float scale = 1f, ox, oy, downX;
    private long downAt;
    private long drawSum, drawMax, ringSum;
    private int drawN, ringN;
    private long lastRefresh;
    private int skip;
    private final Rect clip = new Rect();
    private volatile String[] probe = {"Trwa zbieranie danych..."};
    private volatile boolean probing;

    DashView(Context ctx, VehicleData data) {
        super(ctx);
        this.data = data;
        prefs = ctx.getSharedPreferences("config", Context.MODE_PRIVATE);
        Renderer r = new Renderer(font(ctx, "fonts/dash.ttf"), font(ctx, "fonts/num.ttf"), new Bitmap[] {
            icon(ctx, "gear.png"), icon(ctx, "logo.png"), icon(ctx, "emblem.png")});
        ui = new Ui(data, r, this, prefs.getString("cfg", ""), prefs.getString("perf", ""));
    }

    private static Bitmap icon(Context ctx, String name) {
        try {
            InputStream in = ctx.getAssets().open(name);
            try {
                return BitmapFactory.decodeStream(in);
            } finally {
                in.close();
            }
        } catch (IOException e) {
            return null;
        }
    }

    private static Typeface font(Context ctx, String path) {
        try {
            return Typeface.createFromAsset(ctx.getAssets(), path);
        } catch (RuntimeException e) {
            return Typeface.DEFAULT_BOLD;
        }
    }

    @Override
    public void saveConfig(String s) { prefs.edit().putString("cfg", s).putBoolean("autoOff", false).commit(); }

    @Override
    public void startProbe() {
        if (probing) return;
        probing = true;
        final Context ctx = getContext().getApplicationContext();
        Thread t = new Thread("FifiProbe") {
            @Override
            public void run() {
                try {
                    probe = Probe.run(ctx);
                } catch (Throwable e) {        // test nigdy nie moze wylaczyc zegarow
                    probe = new String[] {"Test przerwany: " + e};
                } finally {
                    probing = false;
                }
            }
        };
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    @Override
    public String[] systemInfo() {
        List<String> out = new ArrayList<String>();
        int boots = prefs.getInt("boots", 0);
        out.add("Autostart: sygnałów startu systemu " + boots + (boots == 0 ? " (jeszcze żadnego)"
                : ", ostatni " + new Date(prefs.getLong("bootAt", 0)).toLocaleString()));
        if (prefs.getBoolean("autoOff", false)) out.add("Autostart wyłączył się sam po 3 nieudanych startach");
        out.add(drawN == 0 ? "Rysowanie: brak pomiaru, wróć na zegary" : "Rysowanie zegarów: średnio " + drawSum / drawN / 1000 + " ms, najdłużej "
                + drawMax / 1000 + " ms; obrotomierz " + (ringN == 0 ? "-" : ringSum / ringN / 1000 + "." + ringSum / ringN % 1000 / 100) + " ms; ekran " + getWidth() + "x" + getHeight());
        out.add(data.rate());
        out.add(data.link(SystemClock.elapsedRealtime()));
        for (String s : probe) out.add(s);
        return out.toArray(new String[out.size()]);
    }

    void clearBadStarts() { if (prefs.getInt("bad", 0) != 0) prefs.edit().putInt("bad", 0).commit(); }

    @Override
    public String uninstall() {
        Uri me = Uri.parse("package:" + getContext().getPackageName());
        String[] actions = {Intent.ACTION_DELETE, Settings.ACTION_APPLICATION_DETAILS_SETTINGS};
        for (String a : actions) {
            try {
                Intent i = new Intent(a, me);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                getContext().startActivity(i);
                return "Potwierdź w oknie systemu";
            } catch (RuntimeException e) {     // brak takiego okna albo zakaz
                continue;
            }
        }
        return "Użyj App Garage Settings > All Apps";
    }

    @Override
    public void saveText(String key, String value) { prefs.edit().putString(key, value).commit(); }

    @Override
    public String loadText(String key) { return prefs.getString(key, ""); }

    @Override
    public void savePerf() { prefs.edit().putString("perf", data.savePerf()).commit(); }

    void refresh() {
        ui.refresh(SystemClock.elapsedRealtime());
        invalidate();
    }

    /** Co 50 ms: pelne odswiezenie 4x/s, a miedzy nimi klatki animacji obrotomierza. */
    void tick() {
        long now = SystemClock.elapsedRealtime();
        if (now - lastRefresh >= Ui.PERIOD_MS) {
            lastRefresh = now;
            refresh();
            return;
        }
        ui.poll(now);
        if (ui.screen != Ui.DASH || ui.config.light == 1 || !ui.animating(now)) return;
        // radio nie nadaza: rzadziej (sredni koszt klatki ponad 25 ms)
        if (ringN > 20 && ringSum / ringN > 25000 && (skip++ & 1) == 1) return;
        invalidate((int) ox, (int) oy, (int) (ox + Renderer.W * scale) + 1,
                (int) (oy + Renderer.FAST_BOTTOM * scale) + 1);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        if (w <= 0 || h <= 0) return;
        scale = Math.min(w / (float) Renderer.W, h / (float) Renderer.H);
        ox = (w - Renderer.W * scale) / 2f;
        oy = (h - Renderer.H * scale) / 2f;
        release();
    }

    /** Tlo zalezy od ekranu i wygladu; budowane tylko przy zmianie. */
    private void ensureBackground() {
        int kind = ui.staticKind();
        if (background != null && kind == bgKind) return;
        if (getWidth() <= 0 || getHeight() <= 0) return;
        if (background == null) {
            background = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
        }
        Canvas c = new Canvas(background);
        c.drawColor(Renderer.BG);
        c.translate(ox, oy);
        c.scale(scale, scale);
        ui.renderer.drawStatic(c, kind);
        bgKind = kind;
    }

    @Override
    protected void onDetachedFromWindow() {
        release();
        super.onDetachedFromWindow();
    }

    private void release() {
        if (background != null) {
            background.recycle();
            background = null;
        }
        bgKind = -1;
    }

    @Override
    protected void onDraw(Canvas c) {
        ensureBackground();
        long t0 = System.nanoTime();
        if (background == null) {
            c.drawColor(Renderer.BG);
            return;
        }
        boolean blade = c.getClipBounds(clip) && clip.bottom <= oy + (Renderer.FAST_BOTTOM + 2) * scale;
        c.drawBitmap(background, 0, 0, null);
        c.save();
        c.translate(ox, oy);
        c.scale(scale, scale);
        ui.draw(c, SystemClock.elapsedRealtime(), blade);
        c.restore();
        if (ui.screen != Ui.DASH) return;
        long us = (System.nanoTime() - t0) / 1000;
        if (blade) {
            ringSum += us;
            ringN++;
        } else {
            drawSum += us;
            drawN++;
            drawMax = Math.max(drawMax, us);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = (e.getX() - ox) / scale, y = (e.getY() - oy) / scale;
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
            downAt = e.getEventTime();
            downX = x;
        } else if (e.getAction() == MotionEvent.ACTION_UP) {
            boolean held = e.getEventTime() - downAt >= 800L;
            if (ui.touch(x, y, x - downX, held, SystemClock.elapsedRealtime())) bgKind = -1;
            invalidate();
        }
        return true;
    }
}
