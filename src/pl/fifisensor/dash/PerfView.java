package pl.fifisensor.dash;

import android.graphics.Canvas;
import android.graphics.Paint;

/** Ekrany CZASY i HAMOWNIA. */
final class PerfView {
    private static final Paint.Align L = Paint.Align.LEFT, C = Paint.Align.CENTER, R = Paint.Align.RIGHT;
    private static final int LABEL = Renderer.LABEL, VALUE = Renderer.VALUE, OK = Renderer.OK, AMBER = Renderer.AMBER,
            RED = Renderer.RED;
    private static final String[] TAB = {"ZEGARY", "TRASA", "CZASY", "HAMOWNIA"};
    private static final float PX = 54, PY = 96, PW = 478, PH = 306, RPM0 = 2000, RPM1 = 8000;

    static final int START = 100, PREV = 101, NEXT = 102;

    private final Renderer r;

    PerfView(Renderer r) { this.r = r; }

    // ------------------------------------------------------------- dotyk

    /** 0 zegary, 1 trasa, 2 czasy, 3 hamownia, -1 nic. */
    static int hitTab(float x, float y) {
        return y < 46 && x >= 236 && x < 732 ? (int) ((x - 236) / 124) : -1;
    }

    /** 0..4 test, START albo -1. */
    static int hitTimes(float x, float y) {
        if (x < 210 && y >= 52) return Math.min(Perf.TESTS - 1, (int) ((y - 52) / 84));
        return x >= 540 && x < 722 && y >= 388 ? START : -1;
    }

    static int hitDyno(float x, float y) {
        if (x < 564) return -1;
        if (y >= 404 && x < 722) return START;
        if (y >= 338 && y < 400) return x < 640 ? PREV : x >= 720 ? NEXT : -1;
        return -1;
    }

    // ------------------------------------------------------------- tlo

    private void top(Canvas c, int active) {
        for (int i = 0; i < TAB.length; i++) {
            float x = 240 + i * 124;
            r.tmp.reset();
            r.tmp.moveTo(x + 10, 8);
            r.tmp.lineTo(x + 122, 8);
            r.tmp.lineTo(x + 110, 40);
            r.tmp.lineTo(x - 2, 40);
            r.tmp.close();
            r.fill.setColor(i == active ? r.accent : 0xFF1E2228);
            c.drawPath(r.tmp, r.fill);
            r.tf(c, TAB[i], x + 60, 32, 20, 104, i == active ? r.onAccent() : LABEL, C);
        }
    }

    void staticTimes(Canvas c) {
        top(c, 2);
        r.panel(c, 8, 50, 208, 472, 16);
        r.panel(c, 216, 50, 792, 378, 18);
        r.panel(c, 216, 386, 792, 472, 14);
        r.t(c, "OSTATNI", 240, 412, 16, LABEL, L);
        r.t(c, "REKORD", 390, 412, 16, LABEL, L);
        r.gearIcon(c, 756, 449);
    }

    void staticDyno(Canvas c) {
        top(c, 3);
        r.panel(c, 8, 50, 560, 472, 18);
        r.panel(c, 568, 50, 792, 262, 16);
        r.panel(c, 568, 270, 792, 334, 12);
        r.panel(c, 568, 342, 792, 398, 12);
        r.panel(c, 568, 406, 792, 472, 14);
        for (int v = 2000; v <= 8000; v += 250) {
            r.stroke.setColor(v % 1000 == 0 ? 0xFF353B45 : v % 500 == 0 ? 0xFF22272E : 0xFF191D22);
            r.stroke.setStrokeWidth(1f);
            c.drawLine(x(v), PY, x(v), PY + PH, r.stroke);
            if (v % 1000 == 0) r.t(c, String.valueOf(v), x(v), PY + PH + 19, 15, LABEL, C);
        }
        r.gearIcon(c, 756, 449);
    }

    // ------------------------------------------------------------- TRASA

    private static final String[] SMALL = {"DYSTANS", "CZAS", "ŚR. PRĘDKOŚĆ", "MAKS. PRĘDKOŚĆ", "PALIWO", "ZASIĘG", "BIEG", ""};

    void staticTrip(Canvas c) {
        top(c, 1);
        r.panel(c, 8, 50, 396, 256, 18);
        r.panel(c, 404, 50, 792, 256, 18);
        r.t(c, "SPALANIE CHWILOWE", 30, 80, 20, LABEL, L);
        r.t(c, "ŚREDNIO OD ODPALENIA", 426, 80, 20, LABEL, L);
        for (int i = 0; i < 8; i++) {
            float x = 8 + (i % 4) * 196, y = 264 + (i / 4) * 106;
            r.panel(c, x, y, x + 188, y + 100, 12);
            r.t(c, SMALL[i], x + 16, y + 26, 16, LABEL, L);
        }
        r.gearIcon(c, 756, 449);
    }

    void drawTrip(Canvas c, Ui ui, long now) {
        Frame f = ui.frame;
        Config cfg = ui.config;
        r.drawStatus(c, f, 10, 31);
        boolean moving = Frame.ok(f.instL100);
        float inst = moving ? f.instL100 : f.lph;
        r.df(c, Frame.ok(inst) ? Renderer.one(inst) : "--", 300, 196, 96, 260, Frame.ok(inst) ? VALUE : LABEL, R);
        r.t(c, moving ? "l/100 km" : "l/h", 308, 196, 22, LABEL, L);
        r.t(c, moving ? "" : Frame.ok(f.lph) ? "na postoju" : "brak danych o paliwie", 30, 236, 18, LABEL, L);
        cells(c, 30, 236, 344, moving ? f.instL100 / 30f : 0, moving ? r.rpmColor(r.red * Math.min(1f, f.instL100 / 30f)) : Renderer.TRACK);
        r.df(c, Frame.ok(f.avgL100) ? Renderer.one(f.avgL100) : "--", 696, 196, 96, 260, Frame.ok(f.avgL100) ? r.accent : LABEL, R);
        r.t(c, "l/100 km", 704, 196, 22, LABEL, L);
        r.t(c, Frame.ok(f.avgL100) ? "zużyto " + Renderer.one(f.tripL) + " l" : "po pierwszych 300 m", 426, 236, 18, LABEL, L);
        String dist = cfg.speedUnit == 0 ? " km" : " mi";
        long min = f.tripMs / 60000;
        String[] v = {Renderer.one(cfg.speed(f.tripKm)) + dist, min / 60 + ":" + (min % 60 < 10 ? "0" : "") + min % 60,
            Frame.ok(f.avgKmh) ? Renderer.num(cfg.speed(f.avgKmh)) + " " + cfg.speedName() : "--",
            Renderer.num(cfg.speed(f.maxKmh)) + " " + cfg.speedName(), Renderer.one(f.tripL) + " l",
            Frame.ok(f.range) ? Renderer.num(cfg.speed(f.range)) + dist : "--", f.gear, ""};
        for (int i = 0; i < 7; i++) {
            float x = 8 + (i % 4) * 196, y = 264 + (i / 4) * 106;
            r.df(c, v[i], x + 172, y + 80, 36, 156, VALUE, R);
        }
        r.tf(c, f.gearsLearned == 0 ? "biegi: przejedź chwilę w M" : "nauczone biegi " + f.gearsLearned + " z 7", 412, 466, 14, 170, LABEL, L);
        r.t(c, "przytrzymaj: nowa trasa", 600, 340 + 106, 15, LABEL, L);
        r.drawAlarm(c, f, cfg, now);
    }

    // ------------------------------------------------------------- CZASY

    void drawTimes(Canvas c, Ui ui, long now) {
        Frame f = ui.frame;
        Perf p = ui.perf;
        Config cfg = ui.config;
        r.drawStatus(c, f, 10, 31);
        int sel = ui.test;
        boolean mine = !p.dyno && p.test == sel;
        int st = mine ? p.state : Perf.IDLE;

        for (int i = 0; i < Perf.TESTS; i++) {
            float y = 58 + i * 82;
            boolean on = i == sel;
            if (on) r.litPlate(c, 16, y, 200, y + 74, 12, r.accent);
            else r.plate(c, 16, y, 200, y + 74, 12, 0xFF2A3038, 0xFF12151A, 0xFF3D444F);
            r.t(c, Perf.NAME[i], 30, y + 33, 27, on ? r.onAccent() : VALUE, L);
            r.t(c, p.best[i] > 0 ? "rekord " + Renderer.one(p.best[i]) + " s" : "brak wyniku", 30, y + 60, 18,
                    on ? r.onAccent() : LABEL, L);
        }

        chip(c, 240, 66, st, now, p);
        r.t(c, sel == Perf.QUARTER ? "402 m" : "km/h", 772, 92, 20, LABEL, R);
        r.d(c, Perf.NAME[sel], sel == Perf.QUARTER ? 715 : 725, 92, 26, VALUE, R);

        if (st == Perf.RUN) {
            r.df(c, Renderer.one((float) Math.max(0, (now - p.startT) / 1000.0)), 504, 224, 118, 520, VALUE, C);
        } else if (st == Perf.DONE) {
            r.df(c, Renderer.one(p.result) + " s", 504, 208, 104, 520, p.record ? r.accent : VALUE, C);
            String s = p.record ? p.previousBest > 0 ? "NOWY REKORD, lepiej o " + Renderer.one(p.previousBest - p.result) + " s"
                    : "PIERWSZY WYNIK" : "do rekordu brakło " + Renderer.one(p.result - p.previousBest) + " s";
            r.t(c, s, 504, 250, 25, p.record ? r.accent : LABEL, C);
        } else if (st == Perf.IDLE) {
            r.df(c, "NACIŚNIJ START", 504, 182, 46, 520, LABEL, C);
            r.t(c, sel == 0 || sel == Perf.QUARTER ? "Potem stań i rusz. Czas zacznie liczyć się sam."
                    : "Potem zwolnij poniżej " + Math.round(Perf.LO[sel] - 2) + " i wciśnij gaz. Czas ruszy sam przy "
                    + Math.round(Perf.LO[sel]) + ".", 504, 226, 22, LABEL, C);
        } else {
            boolean bad = p.showsFail(now);
            r.df(c, p.hint.length() == 0 ? "CZEKAM NA DANE" : p.hint, 504, 182, 50, 530,
                    st == Perf.READY ? OK : AMBER, C);
            r.t(c, bad ? "Przerwano: " + p.fail : st == Perf.READY ? "pomiar zacznie się sam" : "pomiar jeszcze nie działa",
                    504, 228, 24, bad ? RED : LABEL, C);
        }

        // pasek postepu
        float k = 0;
        if (sel == Perf.QUARTER) k = st == Perf.RUN ? p.dist / Perf.QUARTER_M : st == Perf.DONE ? 1 : 0;
        else if (st == Perf.DONE) k = 1;
        else if (Frame.ok(f.speed)) k = (f.speed - Perf.LO[sel]) / (Perf.HI[sel] - Perf.LO[sel]);
        cells(c, 240, 290, 532, k, st == Perf.RUN || st == Perf.DONE ? r.accent : 0xFF59616D);
        r.t(c, sel == Perf.QUARTER ? "0" : String.valueOf(Math.round(Perf.LO[sel])), 240, 322, 18, LABEL, L);
        r.t(c, sel == Perf.QUARTER ? "402 m" : String.valueOf(Math.round(Perf.HI[sel])), 772, 322, 18, LABEL, R);

        r.df(c, Frame.ok(f.speed) ? Renderer.num(f.speed) : "--", 440, 364, 44, 120, VALUE, R);
        r.t(c, "km/h", 448, 364, 18, LABEL, L);
        r.df(c, f.gear, 560, 364, 40, 80, VALUE, C);
        r.df(c, Frame.ok(f.rpm) ? Renderer.num(f.rpm) : "--", 716, 364, 36, 100, f.rpm >= r.red ? RED : LABEL, R);
        r.t(c, "obr", 722, 364, 18, LABEL, L);

        r.df(c, p.last[sel] > 0 ? Renderer.one(p.last[sel]) : "--", 240, 456, 42, 130, VALUE, L);
        r.df(c, p.best[sel] > 0 ? Renderer.one(p.best[sel]) : "--", 390, 456, 42, 130, r.accent, L);
        r.t(c, "±0,3 s", 480, 456, 17, LABEL, L);
        startButton(c, 552, 396, 716, 464, st);
        r.drawAlarm(c, f, cfg, now);
    }

    private void chip(Canvas c, float x, float y, int st, long now, Perf p) {
        String[] s = {"WYŁĄCZONY", "CZEKAM", "GOTOWE", "POMIAR", "WYNIK"};
        int col = st == Perf.IDLE ? 0xFF59616D : st == Perf.WAIT ? p.showsFail(now) ? RED : AMBER
                : st == Perf.READY ? OK : r.accent;
        r.tmp.reset();
        r.tmp.moveTo(x + 8, y);
        r.tmp.lineTo(x + 132, y);
        r.tmp.lineTo(x + 124, y + 30);
        r.tmp.lineTo(x, y + 30);
        r.tmp.close();
        r.fill.setColor(st == Perf.RUN && (now / 400) % 2 == 0 ? Renderer.mix(col, 0xFF000000, 0.35f) : col);
        c.drawPath(r.tmp, r.fill);
        r.t(c, s[st], x + 66, y + 23, 20, st == Perf.IDLE ? VALUE : st >= Perf.RUN ? r.onAccent() : 0xFF07080A, C);
    }

    private void startButton(Canvas c, float l, float t, float rr, float b, int st) {
        boolean stop = st == Perf.WAIT || st == Perf.READY || st == Perf.RUN;
        r.panelPath(l, t, rr, b, 14);
        r.fill.setColor(stop ? 0xFF3A1418 : 0xFF123322);
        c.drawPath(r.tmp, r.fill);
        r.stroke.setColor(stop ? RED : OK);
        r.stroke.setStrokeWidth(2f);
        c.drawPath(r.tmp, r.stroke);
        r.d(c, stop ? "STOP" : st == Perf.DONE ? "PONÓW" : "START", (l + rr) / 2, (t + b) / 2 + 12, 33,
                stop ? RED : OK, C);
    }

    private void cells(Canvas c, float x, float y, float w, float k, int color) {
        int n = 44, lit = k > 0 ? Math.min(n, Math.round(k * n)) : 0;
        float s = w / n;
        for (int i = 0; i < n; i++) {
            r.tmp.reset();
            r.tmp.moveTo(x + i * s + 5, y - 10);
            r.tmp.lineTo(x + i * s + s + 2, y - 10);
            r.tmp.lineTo(x + i * s + s - 3, y + 12);
            r.tmp.lineTo(x + i * s, y + 12);
            r.tmp.close();
            r.fill.setColor(i < lit ? color : Renderer.TRACK);
            c.drawPath(r.tmp, r.fill);
        }
    }

    // ------------------------------------------------------------- HAMOWNIA

    void drawDyno(Canvas c, Ui ui, long now) {
        Frame f = ui.frame;
        Perf p = ui.perf;
        Config cfg = ui.config;
        r.drawStatus(c, f, 10, 31);
        int st = p.dyno ? p.state : Perf.IDLE;
        Perf.Run run = ui.shownRun(), ref = ui.referenceRun();
        chart(c, cfg, run, ref);

        chip(c, 584, 64, st, now, p);
        boolean results = run != null && (st == Perf.IDLE || st == Perf.DONE);
        if (results) {
            results(c, cfg, run);
        } else if (st == Perf.IDLE) {
            r.df(c, "NACIŚNIJ START", 680, 142, 26, 180, LABEL, C);
            r.t(c, "Jeden przejazd na biegu", 680, 178, 19, LABEL, C);
            r.t(c, Settings.value(Settings.GEAR, cfg) + ", od ok. 2500 obr.,", 680, 202, 19, LABEL, C);
            r.t(c, "gaz do oporu do odcięcia.", 680, 226, 19, LABEL, C);
        } else if (st == Perf.RUN) {
            r.df(c, Frame.ok(f.rpm) ? Renderer.num(f.rpm) : "--", 680, 168, 62, 200, r.accent, C);
            r.t(c, "trzymaj gaz", 680, 206, 24, VALUE, C);
            float k = (f.rpm - 2500f) / (r.red - 2500f);
            r.fill.setColor(Renderer.TRACK);
            c.drawRect(586, 226, 774, 238, r.fill);
            if (k > 0) {
                r.fill.setColor(r.accent);
                c.drawRect(586, 226, 586 + 188 * Math.min(1, k), 238, r.fill);
            }
        } else {
            boolean bad = p.showsFail(now);
            r.df(c, bad ? "PRZERWANO" : p.hint.length() == 0 ? "CZEKAM NA DANE" : p.hint, 680, 124, 25, 184,
                    bad ? RED : st == Perf.READY ? OK : AMBER, C);
            if (bad) r.tf(c, p.fail, 680, 148, 18, 204, RED, C);
            String[] n = {"Bieg " + Settings.value(Settings.GEAR, cfg), "Olej od 80 °C", "Ok. 2000-3000 obr.", "Jazda prosto"};
            for (int i = 0; i < 4; i++) {
                float y = 172 + i * 25;
                r.fill.setColor(p.cond[i] ? OK : 0xFF4A515C);
                c.drawCircle(594, y - 6, 6, r.fill);
                r.t(c, n[i], 610, y, 20, p.cond[i] ? VALUE : LABEL, L);
            }
        }

        r.df(c, Frame.ok(f.speed) ? Renderer.num(cfg.speed(f.speed)) : "--", 636, 315, 32, 56, VALUE, R);
        r.t(c, cfg.speedName(), 640, 315, 13, LABEL, L);
        r.df(c, Frame.ok(f.rpm) ? Renderer.num(f.rpm) : "--", 730, 315, 23, 52, f.rpm >= r.red ? RED : LABEL, R);
        r.df(c, f.gear, 778, 315, 27, 38, r.accent, R);

        boolean many = p.runs.size() > 0;
        r.button(c, 576, 349, 636, 391, "<", 26);
        r.button(c, 724, 349, 784, 391, ">", 26);
        r.tf(c, !many ? "brak" : ui.runIndex < 0 ? "ŚREDNIA" : (ui.runIndex + 1) + " z " + p.runs.size(), 680, 378, 22, 80,
                many ? VALUE : LABEL, C);
        startButton(c, 580, 412, 716, 464, st);
        r.drawAlarm(c, f, cfg, now);
    }

    private void results(Canvas c, Config cfg, Perf.Run run) {
        String[] n = {"MOC ECU", "MOMENT ECU", cfg.crank == 1 ? "SILNIK, szac." : "KOŁA, szac."};
        for (int s = 0; s < 3; s++) {
            int i = run.peak(s);
            float y = 116 + s * 50;
            r.t(c, n[s], 586, y, 16, color(s), L);
            if (i < 0) continue;
            r.t(c, Renderer.num(run.rpm[i]) + " obr", 774, y, 15, LABEL, R);
            String u = s == 1 ? cfg.torqueName() : cfg.powerName();
            r.df(c, Renderer.num(scaled(cfg, run, s, i)), 700, y + 29, 30, 110, VALUE, R);
            r.t(c, u, 708, y + 29, 18, LABEL, L);
        }
    }

    private int color(int s) { return s == 0 ? VALUE : s == 1 ? r.cold : r.accent; }

    private static float scaled(Config cfg, Perf.Run run, int s, int i) {
        float v = run.y(s, i);
        return s == 1 ? cfg.torque(v) : cfg.power(v) / (s == 2 && cfg.crank == 1 ? 1f - cfg.loss / 100f : 1f);
    }

    private static float x(float rpm) { return PX + PW * (rpm - RPM0) / (RPM1 - RPM0); }

    private void chart(Canvas c, Config cfg, Perf.Run run, Perf.Run ref) {
        float top = 0;
        for (int s = 0; s < 3; s++) {
            for (int k = 0; k < 2; k++) {
                Perf.Run q = k == 0 ? run : ref;
                int i = q == null ? -1 : q.peak(s);
                if (i >= 0) top = Math.max(top, scaled(cfg, q, s, i));
            }
        }
        float max = top <= 0 ? 400 : (float) Math.ceil(top * 1.08f / 50f) * 50f;
        for (int v = 0; v <= max; v += 50) {
            float y = PY + PH - PH * v / max;
            r.stroke.setColor(v % 100 == 0 ? 0xFF353B45 : 0xFF1D2127);
            r.stroke.setStrokeWidth(1f);
            c.drawLine(PX, y, PX + PW, y, r.stroke);
            if (v % 100 == 0) r.t(c, String.valueOf(v), PX - 6, y + 5, 15, LABEL, R);
        }
        String[] n = {"MOC ECU " + cfg.powerName(), "MOMENT ECU " + cfg.torqueName(),
            (cfg.crank == 1 ? "SILNIK " : "KOŁA ") + cfg.powerName()};
        for (int s = 0; s < 3; s++) {
            float lx = 56 + s * 170;
            r.fill.setColor(color(s));
            c.drawRect(lx, 72, lx + 18, 75, r.fill);
            r.t(c, n[s], lx + 24, 80, 17, color(s), L);
        }
        if (run == null) {
            r.t(c, "Brak przejazdów", PX + PW / 2, PY + PH / 2, 26, LABEL, C);
            r.t(c, "Tylko na zamkniętym torze. Ekran obsługuje pasażer.", PX, 448, 18, LABEL, L);
            return;
        }
        if (ref != null) for (int s = 0; s < 3; s += 2) curve(c, cfg, ref, s, max, (color(s) & 0x00FFFFFF) | 0x55000000, 1.2f);
        for (int s = 2; s >= 0; s--) {
            curve(c, cfg, run, s, max, color(s), 2f);
            for (int i = 0; run.gear > 0 && i < run.rpm.length; i++) {   // prawdziwe probki
                float v = scaled(cfg, run, s, i);
                if (!Frame.ok(v)) continue;
                r.fill.setColor(color(s));
                c.drawCircle(x(run.rpm[i]), PY + PH - PH * v / max, 2.2f, r.fill);
            }
        }
        for (int s = 0; s < 3; s++) {
            int i = run.peak(s);
            if (i < 0) continue;
            float v = scaled(cfg, run, s, i), px = x(run.rpm[i]), py = PY + PH - PH * v / max;
            r.stroke.setColor(color(s));
            r.stroke.setStrokeWidth(1.6f);
            c.drawCircle(px, py, 5.5f, r.stroke);
            r.t(c, Renderer.num(v), Math.max(PX + 16, Math.min(PX + PW - 16, px)), s == 2 ? py + 22 : py - 10, 17, color(s), C);
        }
        String foot = run.gear == 0 ? "Średnia z " + "przejazdów, wspólny zakres obrotów"
                : "Bieg M" + (run.gear - 15) + ", masa " + run.mass + " kg" + (ref != null ? ", cienka linia: poprzedni" : "");
        r.tf(c, foot, PX, 440, 17, 490, LABEL, L);
        r.t(c, "ECU: model sterownika. Koła: z przyspieszenia, ±12%.", PX, 461, 16, LABEL, L);
    }

    /** Gladka krzywa przez probki (Catmull-Rom), przycieta do wykresu. */
    private void curve(Canvas c, Config cfg, Perf.Run q, int s, float max, int color, float width) {
        r.tmp.reset();
        boolean open = false;
        int n = q.rpm.length;
        for (int i = 0; i + 1 < n; i++) {
            float a = scaled(cfg, q, s, i), b = scaled(cfg, q, s, i + 1);
            if (!Frame.ok(a) || !Frame.ok(b)) {
                open = false;
                continue;
            }
            float p0 = i > 0 && Frame.ok(scaled(cfg, q, s, i - 1)) ? scaled(cfg, q, s, i - 1) : a;
            float p3 = i + 2 < n && Frame.ok(scaled(cfg, q, s, i + 2)) ? scaled(cfg, q, s, i + 2) : b;
            if (!open) r.tmp.moveTo(x(q.rpm[i]), yy(a, max));
            open = true;
            for (int k = 1; k <= 5; k++) {
                float u = k / 5f, u2 = u * u, u3 = u2 * u;
                float v = 0.5f * (2 * a + (b - p0) * u + (2 * p0 - 5 * a + 4 * b - p3) * u2 + (3 * a - p0 - 3 * b + p3) * u3);
                r.tmp.lineTo(x(q.rpm[i] + (q.rpm[i + 1] - q.rpm[i]) * u), yy(v, max));
            }
        }
        r.stroke.setColor(color);
        r.stroke.setStrokeWidth(width);
        c.drawPath(r.tmp, r.stroke);
    }

    private static float yy(float v, float max) { return PY + PH - PH * Math.max(0, Math.min(max, v)) / max; }
}
