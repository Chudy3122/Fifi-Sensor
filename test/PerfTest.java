package pl.fifisensor.dash;

import java.util.Random;

public class PerfTest {
    static int n;

    static void check(boolean ok, String what) {
        n++;
        if (!ok) throw new AssertionError(what);
    }

    /** Predkosc [km/h] po czasie s od startu: 0-100 w 4,2 s, potem dalej. */
    static double speed(double s) { return s <= 0 ? 0 : 300 * (1 - Math.exp(-s / 10.358)); }

    static void sp(Perf p, long t, double v, float thr) { p.onSample(t, (float) v, thr, 3000, 200, 18, 95, 0, 1750); }

    static final double K = 150 / 3.6 / 7500;  // m/s na obr.

    static double truePower(double rpm) { return 205000 * (1 - Math.pow((rpm - 7000) / 7000, 2)); }

    static double accel(double v) {
        return (truePower(v / K) / v - (145 + 3.25 * v + 0.2655 * v * v)) / (1750 * 1.11);
    }

    static long en(Perf p, long t, double rpm, double kmh, float thr, int gear, float oil, float lat) {
        p.onSample(t, (float) kmh, thr, (float) rpm, (float) (truePower(rpm) / 0.85 / (rpm * Math.PI / 30)), gear, oil, lat, 1750);
        return t + 500;
    }

    /** Pelny przejazd: spokojnie 2600 obr., potem gaz do konca. */
    static void pull(Perf p, int phase, Random rnd, double slip, int gear) {
        long t = 1000;
        p.armDyno(t);
        double v = 2600 * K;
        for (int i = 0; i < 4; i++) t = en(p, t, 2600, v * 3.6, 25, gear, 95, 0);
        for (int i = 0; i < phase; i++) v += accel(v) * 0.001;
        int i = 0;
        while (v / K < 7480 && p.state != Perf.DONE) {
            double rpm = v / K + rnd.nextGaussian() * 10, shown = Math.round(v * 3.6);
            if (slip != 1 && i++ % 3 == 0) shown /= slip;
            t = en(p, t, rpm, shown, 100, gear, 95, 0);
            for (int k = 0; k < 500; k++) v += accel(v) * 0.001;
        }
        if (p.state == Perf.RUN) en(p, t, 7300, 146, 0, gear, 95, 0);
    }

    public static void main(String[] a) {
        // nic nie liczy sie w tle
        Perf bg = new Perf();
        for (int i = 0; i < 90; i++) sp(bg, 1000 + i * 500, speed((i * 500 - 2000) / 1000.0), 100);
        check(bg.state == Perf.IDLE && bg.best[0] == 0 && bg.last[1] == 0 && bg.runs.isEmpty(), "brak pomiaru w tle");

        // 0-100, 100-200 i 1/4 mili przy 2 Hz i roznym przesunieciu
        double w0 = 0, w3 = 0;
        for (int ph = 0; ph < 500; ph += 25) {
            for (int test : new int[] {0, 3, 4}) {
                Perf p = new Perf();
                p.armTest(test, 9000);
                for (int i = 0; i < 90 && p.state != Perf.DONE; i++) sp(p, 10000 + i * 500, speed((i * 500 + ph - 2000) / 1000.0), 100);
                check(p.state == Perf.DONE && p.record, "koniec testu " + test + " " + p.fail);
                double t12 = -10.358 * Math.log(1 - 200 / 300.0) + 10.358 * Math.log(1 - 100 / 300.0);
                if (test == 0) w0 = Math.max(w0, Math.abs(p.result - 4.2));
                else if (test == 3) w3 = Math.max(w3, Math.abs(p.result - t12));
                else check(p.result > 10 && p.result < 16, "1/4 mili " + p.result);
            }
        }
        check(w0 < 0.3 && w3 < 0.1, "czasy " + w0 + " " + w3);

        // przypadek uzytkownika: 60-100 uzbrojone przy 65 km/h
        Perf u = new Perf();
        long t = 1000;
        u.armTest(1, t);
        for (int i = 0; i < 6; i++) sp(u, t += 500, 65, 20);
        check(u.state == Perf.WAIT && u.hint.equals("ZWOLNIJ PONIŻEJ 58"), "kaze zwolnic");
        for (int v = 65; v <= 120; v += 5) sp(u, t += 500, v, 100);
        check(u.state == Perf.WAIT && u.last[1] == 0, "od 65 nie mierzy");
        for (int v = 115; v >= 55; v -= 5) sp(u, t += 500, v, 0);
        check(u.state == Perf.READY && u.hint.startsWith("GAZ"), "gotowe po zwolnieniu");
        for (int v = 57; v <= 64; v += 2) sp(u, t += 500, v, 30);
        check(u.state == Perf.WAIT && u.showsFail(t) && u.fail.startsWith("Za mało gazu"), "lekki gaz nie startuje");
        for (int v = 60; v >= 54; v -= 2) sp(u, t += 500, v, 0);
        for (int v = 55; v <= 101; v += 5) sp(u, t += 500, v, 100);
        check(u.state == Perf.DONE && Math.abs(u.result - 4.0) < 0.05, "60-100 = 4,0: " + u.result);
        // po wyniku nic nie liczy dalej
        for (int v = 100; v >= 50; v -= 5) sp(u, t += 500, v, 0);
        for (int v = 55; v <= 101; v += 10) sp(u, t += 500, v, 100);
        check(u.state == Perf.DONE && Math.abs(u.result - 4.0) < 0.05, "wynik zostaje");
        u.armTest(1, t);
        for (int v = 50; v <= 110; v += 4) sp(u, t += 500, v, 100);
        check(u.state == Perf.DONE && !u.record && u.best[1] < u.last[1], "gorszy wynik nie jest rekordem");

        // przerwania: dalej uzbrojony
        Perf l = new Perf();
        t = 1000;
        l.armTest(1, t);
        for (double v : new double[] {50, 55, 62, 70, 78}) sp(l, t += 500, v, 100);
        check(l.state == Perf.RUN, "trwa");
        sp(l, t += 500, 79, 10);
        check(l.state == Perf.WAIT && l.fail.equals("Puszczony gaz") && l.last[1] == 0, "puszczony gaz");
        Perf g = new Perf();
        t = 1000;
        g.armTest(0, t);
        for (double v : new double[] {0, 0, 5, 15, 25}) sp(g, t += 500, v, 100);
        sp(g, t += 1500, 60, 100);
        check(g.state == Perf.WAIT && g.fail.startsWith("Zgubione"), "luka w danych");
        g.disarm();
        check(g.state == Perf.IDLE, "STOP");

        // --- hamownia
        Random rnd = new Random(1);
        double sum = 0, worst = 0;
        int runs = 60;
        for (int r = 0; r < runs; r++) {
            Perf p = new Perf();
            pull(p, rnd.nextInt(500), rnd, 1, 18);
            check(p.runs.size() == 1 && p.state == Perf.DONE, "przejazd zaliczony: " + p.fail);
            Perf.Run q = p.runs.get(0);
            double err = q.y(2, q.peak(2)) * 1000 / truePower(7000) - 1;
            sum += err;
            worst = Math.max(worst, Math.abs(err));
            check(q.rpm[0] < 3800 && q.rpm[q.rpm.length - 1] > 6900, "zakres");
        }
        System.out.println("hamownia 2 Hz: sredni blad szczytu " + Math.round(sum / runs * 1000) / 10.0 + "%, najgorszy "
                + Math.round(worst * 1000) / 10.0 + "%; 0-100 najgorszy " + Math.round(w0 * 100) / 100.0 + " s");
        check(Math.abs(sum / runs) < 0.04 && worst < 0.10, "dokladnosc " + sum / runs + " " + worst);

        Perf s = new Perf();
        pull(s, 0, rnd, 1.35, 18);
        check(s.runs.isEmpty() && s.fail.startsWith("Poślizg"), "poslizg odrzucony: " + s.fail);

        // warunki i komunikaty
        Perf w = new Perf();
        t = 1000;
        w.armDyno(t);
        t = en(w, t, 2600, 60, 20, 4, 95, 0);
        check(w.hint.equals("WŁĄCZ M3") && !w.cond[0], "bieg");
        t = en(w, t, 2600, 60, 20, 18, 60, 0);
        check(w.hint.startsWith("ROZGRZEJ"), "olej");
        t = en(w, t, 5000, 100, 20, 18, 95, 0);
        check(w.hint.startsWith("ZWOLNIJ"), "obroty");
        t = en(w, t, 2600, 52, 20, 18, 95, 0.4f);
        check(w.hint.startsWith("JEDŹ"), "prosto");
        t = en(w, t, 2600, 52, 100, 18, 95, 0);
        check(w.state == Perf.WAIT, "gaz juz wcisniety");
        t = en(w, t, 2600, 52, 20, 18, 95, 0);
        check(w.state == Perf.READY, "gotowe");
        t = en(w, t, 2800, 56, 100, 18, 95, 0);
        check(w.state == Perf.RUN, "rusza");
        t = en(w, t, 3400, 68, 0, 18, 95, 0);
        check(w.state == Perf.WAIT && w.fail.startsWith("Za krótko") && w.runs.isEmpty(), "za krotko");

        Perf m4 = new Perf();
        m4.gearSel = 1;
        pull(m4, 0, rnd, 1, 18);
        check(m4.runs.isEmpty(), "M3 odrzucony, gdy wybrano M4");
        Perf rw = new Perf(), aw = new Perf();
        aw.awd = true;
        pull(rw, 0, new Random(5), 1, 18);
        pull(aw, 0, new Random(5), 1, 18);
        check(aw.runs.get(0).kw[8] > rw.runs.get(0).kw[8], "AWD ma wieksze opory");

        // kilka przejazdow, srednia, zapis
        Perf z = new Perf(), y = new Perf();
        check(z.average() == null, "srednia z niczego");
        for (int i = 0; i < 7; i++) pull(z, i * 60, rnd, 1, 18);
        check(z.runs.size() == Perf.MAX_RUNS, "limit przejazdow");
        Perf.Run av = z.average();
        check(av != null && Math.abs(av.y(2, av.peak(2)) * 1000 / truePower(7000) - 1) < 0.05, "srednia");
        z.best[0] = 5.5f;
        y.load(z.save());
        check(y.runs.size() == 5 && y.best[0] == 5.5f && Math.abs(y.runs.get(2).nm[5] - z.runs.get(2).nm[5]) < 0.01
                && Float.isNaN(y.runs.get(0).kw[0]), "zapis");
        y.load("smieci");
        y.load("");
        y.load("2;x;1;1;1;1");
        y.load("1;0;0");
        check(y.runs.size() == 5 && y.best[0] == 5.5f, "bledny zapis zignorowany");
        y.clearCurve();
        y.clearTimes();
        check(y.runs.isEmpty() && y.best[0] == 0, "kasowanie");

        // calosc przez VehicleData, w kolejnosci slotow HAL i z RPM = 0
        VehicleData d = new VehicleData();
        double v = 2600 * K;
        t = 5000;
        d.armDyno(t);
        for (int i = 0; i < 4; i++) t = feed(d, t, 2600, v * 3.6, 25);
        while (v / K < 7480) {
            t = feed(d, t, v / K, v * 3.6, 100);
            for (int k = 0; k < 500; k++) v += accel(v) * 0.001;
        }
        feed(d, t, 7000, 140, 0);
        Perf out = new Perf();
        d.copyPerf(out);
        check(out.runs.size() == 1, "VehicleData -> Perf: " + out.fail + " " + out.hint);
        System.out.println("OK: " + n + " sprawdzen");
    }

    static long feed(VehicleData d, long t, double rpm, double kmh, double thr) {
        float q = (float) (truePower(rpm) / 0.85 / (rpm * Math.PI / 30));
        float[][] ev = {{12, q}, {13, 0}, {15, 95}, {17, (float) kmh}, {20, 0}, {22, 18}, {23, (float) thr}, {32, (float) (q * rpm)}};
        for (float[] e : ev) d.record((int) e[0], e[1], t);
        return t + 500;
    }
}
