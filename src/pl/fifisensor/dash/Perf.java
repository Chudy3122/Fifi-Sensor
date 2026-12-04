package pl.fifisensor.dash;

import java.util.ArrayList;
import java.util.List;

/**
 * Pomiary z danych InTouch (ok. 2 probki/s). Nic nie liczy sie w tle: uzytkownik uzbraja jeden test,
 * a start i koniec wykrywane sa same. Wolany pod blokada VehicleData. Bez zaleznosci od Androida.
 */
final class Perf {
    static final String[] NAME = {"0-100", "60-100", "80-120", "100-200", "1/4 mili"};
    static final float[] LO = {0, 60, 80, 100, 0}, HI = {100, 100, 120, 200, 0};
    static final int TESTS = 5, QUARTER = 4;
    static final float QUARTER_M = 402.336f;

    static final int IDLE = 0, WAIT = 1, READY = 2, RUN = 3, DONE = 4;

    static final long MAX_GAP_MS = 800L;      // zgubiona probka = niewiarygodny pomiar
    private static final long FAIL_MS = 5000L, DISARM_MS = 15 * 60000L;
    private static final float START_RPM = 3200f;
    static final int MAX_RUNS = 5;
    private static final int MAX_N = 160;

    /** Jeden przejazd hamowni; po utworzeniu niezmienny. */
    static final class Run {
        final int gear, mass;
        final float[] rpm, nm, kw;            // moment ECU, moc na kolach (NaN na koncach)

        Run(int gear, int mass, float[] rpm, float[] nm, float[] kw) {
            this.gear = gear;
            this.mass = mass;
            this.rpm = rpm;
            this.nm = nm;
            this.kw = kw;
        }

        /** 0 moc ECU [kW], 1 moment ECU [Nm], 2 moc na kolach [kW] */
        float y(int series, int i) {
            return series == 0 ? nm[i] * rpm[i] / 9549f : series == 1 ? nm[i] : kw[i];
        }

        /** Indeks maksimum serii albo -1. */
        int peak(int series) {
            int b = -1;
            for (int i = 0; i < rpm.length; i++) {
                if (Frame.ok(y(series, i)) && (b < 0 || y(series, i) > y(series, b))) b = i;
            }
            return b;
        }

        private float at(float[] v, float r) {
            for (int i = 1; i < rpm.length; i++) {
                if (r >= rpm[i - 1] && r <= rpm[i] && rpm[i] > rpm[i - 1]) {
                    return v[i - 1] + (v[i] - v[i - 1]) * (r - rpm[i - 1]) / (rpm[i] - rpm[i - 1]);
                }
            }
            return Float.NaN;
        }
    }

    // --- stan widoczny na ekranie
    int state = IDLE, test;
    boolean dyno;
    String hint = "", fail = "";
    long failAt;
    double startT;                            // poczatek trwajacego pomiaru czasu
    float dist;                               // metry, dla 1/4 mili
    float result, previousBest;
    boolean record;
    /** Warunki hamowni: bieg, olej, obroty, prosto. */
    final boolean[] cond = new boolean[4];
    final float[] last = new float[TESTS], best = new float[TESTS];
    final List<Run> runs = new ArrayList<Run>();

    // --- z ustawien
    boolean awd;
    int gearSel = 2;                          // 0 M3, 1 M4, 2 oba
    float redline = 7500f;

    private float pv;
    private long pt, armedAt, launchT;
    private boolean launching;
    private float launchV, runMax;
    private double distD;
    private final long[] t = new long[MAX_N];
    private final float[] rpm = new float[MAX_N], spd = new float[MAX_N], tq = new float[MAX_N];
    private int n, pullGear;

    // ------------------------------------------------------------- sterowanie

    void armTest(int which, long now) {
        dyno = false;
        test = which;
        arm(now);
    }

    void armDyno(long now) {
        dyno = true;
        arm(now);
    }

    private void arm(long now) {
        state = WAIT;
        armedAt = now;
        fail = "";
        hint = "";
        record = false;
        result = 0;
        n = 0;
        launching = false;
    }

    void disarm() {
        state = IDLE;
        n = 0;
        hint = fail = "";
    }

    boolean active() { return state == WAIT || state == READY || state == RUN; }

    private void failed(String why, long now) {
        state = WAIT;                         // dalej uzbrojony: mozna od razu probowac znowu
        fail = why;
        failAt = now;
        n = 0;
        launching = false;
    }

    boolean showsFail(long now) { return fail.length() > 0 && now - failAt < FAIL_MS; }

    // ------------------------------------------------------------- dane

    /** Jedna spojna paczka z auta. NaN = brak. gear: kod 18 = M3, 19 = M4. */
    void onSample(long now, float v, float throttle, float r, float torque, int gear, float oil, float lat, int mass) {
        if (Float.isNaN(v)) return;
        if (active() && now - armedAt > DISARM_MS) disarm();
        boolean gap = pt == 0 || now <= pt || now - pt > MAX_GAP_MS;
        if (gap && state == RUN) failed("Zgubione dane z auta", now);
        else if (gap && state == READY) state = WAIT;
        if (active()) {
            if (dyno) dynoStep(now, v, throttle, r, torque, gear, oil, lat, mass);
            else timeStep(now, v, throttle);
        }
        pv = v;
        pt = now;
    }

    private void timeStep(long now, float v, float throttle) {
        boolean standing = test == 0 || test == QUARTER;
        if (state != RUN) {
            if (standing) {
                if (v < 0.5f) {
                    state = READY;
                    hint = "RUSZAJ";
                } else if (state == READY) {  // pierwsza probka w ruchu
                    state = RUN;
                    launching = true;
                    launchT = now;
                    launchV = v;
                    startT = (pt + now) / 2.0;
                    runMax = v;
                    distD = 0;
                    dist = 0;
                } else {
                    hint = "ZATRZYMAJ AUTO";
                }
                return;
            }
            float lo = LO[test];
            if (state == READY && pv < lo && v >= lo) {
                if (throttle < 80f) {
                    failed("Za mało gazu przy " + Math.round(lo) + " km/h", now);
                    hint = slowDown(lo);
                } else {
                    state = RUN;
                    startT = cross(lo, v, now);
                    runMax = v;
                }
            } else if (v < lo - 2f) {
                state = READY;
                hint = "GAZ! START PRZY " + Math.round(lo);
            } else if (v >= lo) {
                state = WAIT;
                hint = slowDown(lo);
            }
            return;
        }
        if (launching) {                      // druga probka: cofnij prosta do v=0
            launching = false;
            float slope = (v - launchV) / (now - launchT);
            double s = slope > 0f ? launchT - launchV / slope : startT;
            startT = Math.max(2 * startT - launchT, Math.min(launchT, s));
            distD = launchV / 3.6 * (launchT - startT) / 2000.0;
        }
        runMax = Math.max(runMax, v);
        if (test == QUARTER) {
            double step = (pv + v) / 7.2 * (now - pt) / 1000.0;
            if (distD + step >= QUARTER_M) {
                finish(pt + (QUARTER_M - distD) / step * (now - pt), now);
                return;
            }
            distD += step;
            dist = (float) distD;
        } else if (pv < HI[test] && v >= HI[test]) {
            finish(cross(HI[test], v, now), now);
            return;
        }
        if (v < runMax - 3f) failed("Prędkość spadła", now);
        else if (!standing && throttle < 60f) failed("Puszczony gaz", now);
        else if (now - startT > 60000) failed("Trwało ponad minutę", now);
    }

    private static String slowDown(float lo) { return "ZWOLNIJ PONIŻEJ " + Math.round(lo - 2); }

    private double cross(float level, float v, long now) {
        return pt + (now - pt) * (double) ((level - pv) / (v - pv));
    }

    private void finish(double end, long now) {
        result = (float) ((end - startT) / 1000.0);
        last[test] = result;
        previousBest = best[test];
        record = best[test] == 0f || result < best[test];
        if (record) best[test] = result;
        state = DONE;
        fail = "";
    }

    // ------------------------------------------------------------- hamownia

    private boolean gearOk(int g) { return g == 18 && gearSel != 1 || g == 19 && gearSel != 0; }

    private void dynoStep(long now, float v, float throttle, float r, float torque, int gear, float oil, float lat,
            int mass) {
        if (state == RUN) {
            if (gear != pullGear || throttle < 90f || r < rpm[n - 1] - 150f) {
                evaluate(now, mass);
            } else if (Math.abs(lat) >= 0.25f) {
                failed("Zakręt w czasie pomiaru", now);
            } else if (Frame.ok(r)) {
                put(now, r, v, torque);
                if (r >= redline - 60f || n == MAX_N) evaluate(now, mass);
            }
            return;
        }
        cond[0] = gearOk(gear);
        cond[1] = oil >= 80f;
        cond[3] = !(Math.abs(lat) >= 0.2f);
        boolean full = throttle >= 95f;
        if (state == READY && full && cond[0] && cond[1] && cond[3] && r <= START_RPM + 600f) {
            state = RUN;
            pullGear = gear;
            n = 0;
            put(now, r, v, torque);
            return;
        }
        cond[2] = r <= START_RPM && v > 20f;
        if (cond[0] && cond[1] && cond[2] && cond[3]) {
            state = full ? WAIT : READY;
            hint = full ? "PUŚĆ GAZ I WCIŚNIJ PONOWNIE" : "GAZ DO OPORU";
        } else {
            state = WAIT;
            hint = !cond[0] ? "WŁĄCZ " + (gearSel == 1 ? "M4" : "M3") : !cond[1] ? "ROZGRZEJ OLEJ DO 80 °C"
                    : !cond[2] ? (v > 20f ? "ZWOLNIJ DO 3000 OBR." : "RUSZ, OK. 2500 OBR.") : "JEDŹ PROSTO";
        }
    }

    private void put(long now, float r, float v, float torque) {
        t[n] = now;
        rpm[n] = r;
        spd[n] = v / 3.6f;
        tq[n] = torque;
        n++;
    }

    private void evaluate(long now, int mass) {
        int cnt = n;
        n = 0;
        if (cnt < 8 || rpm[cnt - 1] - rpm[0] < 2500f || rpm[cnt - 1] < 6000f) {
            failed("Za krótko: od 3000 do min. 6000 obr.", now);
            return;
        }
        // skala v = k * rpm z tego przejazdu; usuwa kwantyzacje predkosci i blad opony
        double svn = 0, snn = 0;
        for (int i = 0; i < cnt; i++) {
            svn += spd[i] * (double) rpm[i];
            snn += (double) rpm[i] * rpm[i];
        }
        double k = svn / snn;
        int off = 0;
        for (int i = 0; i < cnt; i++) {
            if (Math.abs(spd[i] / (k * rpm[i]) - 1) > 0.04) off++;
        }
        if (off > cnt / 5) {
            failed("Poślizg kół lub konwertera", now);
            return;
        }
        float[] rr = new float[cnt], nm = new float[cnt], kw = new float[cnt];
        double delta = pullGear == 18 ? 1.11 : 1.07;   // masy wirujace
        double[] fit = new double[2];
        for (int i = 0; i < cnt; i++) {
            rr[i] = rpm[i];
            nm[i] = tq[i];
            kw[i] = Float.NaN;                // skrajne punkty nie maja dobrej pochodnej
            if (i == 0 || i == cnt - 1 || !local(i, cnt, k, fit)) continue;
            double v = fit[0];
            // opory: wybieg EPA dla Q50 2014 3.7
            double loss = awd ? 156 + 3.63 * v + 0.305 * v * v : 145 + 3.25 * v + 0.2655 * v * v;
            double p = v * (mass * delta * fit[1] + loss) / 1000.0;
            if (p > 0 && p < 500) kw[i] = (float) p;
        }
        add(new Run(pullGear, mass, rr, nm, kw));
        state = DONE;
        fail = "";
    }

    void add(Run r) {
        if (runs.size() == MAX_RUNS) runs.remove(0);
        runs.add(r);
    }

    /** Lokalny wielomian 2. stopnia: out[0] = v, out[1] = a w chwili t[i]. */
    private boolean local(int i, int cnt, double k, double[] out) {
        double s0 = 0, s1 = 0, s2 = 0, s3 = 0, s4 = 0, y0 = 0, y1 = 0, y2 = 0;
        for (int j = 0; j < cnt; j++) {
            double x = (t[j] - t[i]) / 1000.0;
            if (Math.abs(x) > 1.6) continue;
            double y = k * rpm[j], x2 = x * x;
            s0++;
            s1 += x;
            s2 += x2;
            s3 += x2 * x;
            s4 += x2 * x2;
            y0 += y;
            y1 += x * y;
            y2 += x2 * y;
        }
        if (s0 < 4) return false;
        double det = s0 * (s2 * s4 - s3 * s3) - s1 * (s1 * s4 - s3 * s2) + s2 * (s1 * s3 - s2 * s2);
        if (Math.abs(det) < 1e-9) return false;
        out[0] = (y0 * (s2 * s4 - s3 * s3) - s1 * (y1 * s4 - s3 * y2) + s2 * (y1 * s3 - s2 * y2)) / det;
        out[1] = (s0 * (y1 * s4 - y2 * s3) - y0 * (s1 * s4 - s3 * s2) + s2 * (s1 * y2 - y1 * s2)) / det;
        return true;
    }

    /** Srednia wszystkich przejazdow, tylko w zakresie wspolnym dla wszystkich. null, gdy mniej niz 2. */
    Run average() {
        if (runs.size() < 2) return null;
        float[] rr = new float[61], nm = new float[61], kw = new float[61];
        int c = 0;
        for (int r = 2000; r <= 8000; r += 100) {
            float a = 0, b = 0;
            for (Run x : runs) {
                a += x.at(x.nm, r);
                b += x.at(x.kw, r);
            }
            if (!Frame.ok(a)) continue;
            rr[c] = r;
            nm[c] = a / runs.size();
            kw[c++] = b / runs.size();
        }
        return c < 2 ? null : new Run(0, 0, cut(rr, c), cut(nm, c), cut(kw, c));
    }

    private static float[] cut(float[] v, int c) {
        float[] o = new float[c];
        System.arraycopy(v, 0, o, 0, c);
        return o;
    }

    void clearCurve() {
        runs.clear();
        if (dyno) disarm();
    }

    void clearTimes() {
        for (int i = 0; i < TESTS; i++) last[i] = best[i] = 0f;
        if (!dyno) disarm();
    }

    void copyTo(Perf p) {
        p.state = state;
        p.test = test;
        p.dyno = dyno;
        p.hint = hint;
        p.fail = fail;
        p.failAt = failAt;
        p.startT = startT;
        p.dist = dist;
        p.result = result;
        p.previousBest = previousBest;
        p.record = record;
        p.gearSel = gearSel;
        System.arraycopy(cond, 0, p.cond, 0, cond.length);
        System.arraycopy(last, 0, p.last, 0, TESTS);
        System.arraycopy(best, 0, p.best, 0, TESTS);
        p.runs.clear();
        p.runs.addAll(runs);
    }

    // ------------------------------------------------------------- zapis

    String save() {
        StringBuilder s = new StringBuilder("2");
        for (int i = 0; i < TESTS; i++) s.append(';').append(best[i]);
        for (Run r : runs) {
            s.append('|').append(r.gear).append(';').append(r.mass);
            for (int i = 0; i < r.rpm.length; i++) {
                s.append(';').append(r.rpm[i]).append(';').append(r.nm[i]).append(';').append(r.kw[i]);
            }
        }
        return s.toString();
    }

    /** Uszkodzony zapis jest ignorowany w calosci. */
    void load(String s) {
        try {
            String[] part = s.split("\\|");
            String[] p = part[0].split(";");
            if (!p[0].equals("2") || p.length != 1 + TESTS) return;
            float[] b = new float[TESTS];
            for (int i = 0; i < TESTS; i++) b[i] = Float.parseFloat(p[1 + i]);
            List<Run> loaded = new ArrayList<Run>();
            for (int k = 1; k < part.length; k++) {
                p = part[k].split(";");
                int c = (p.length - 2) / 3;
                if (c < 2 || p.length != 2 + 3 * c) return;
                float[] rr = new float[c], nm = new float[c], kw = new float[c];
                for (int i = 0; i < c; i++) {
                    rr[i] = Float.parseFloat(p[2 + 3 * i]);
                    nm[i] = Float.parseFloat(p[3 + 3 * i]);
                    kw[i] = Float.parseFloat(p[4 + 3 * i]);
                }
                loaded.add(new Run(Integer.parseInt(p[0]), Integer.parseInt(p[1]), rr, nm, kw));
            }
            System.arraycopy(b, 0, best, 0, TESTS);
            runs.clear();
            for (Run r : loaded) add(r);
        } catch (NumberFormatException ignored) {
            // zostaje poprzedni stan
        }
    }
}
