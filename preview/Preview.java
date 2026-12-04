package pl.fifisensor.dash;

import android.graphics.Canvas;

import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Obrazki ekranu na PC (dane przykladowe). */
public class Preview {
    public static void main(String[] a) throws Exception {
        Renderer r = new Renderer(Simulator.font("dash"), Simulator.font("num"), Simulator.icons());
        new File("build/preview").mkdirs();
        for (String n : new String[] {"jazda", "podpowiedz", "zimny", "goracy", "brak", "ust_wyglad", "ust_temperatury", "ust_alarmy", "ust_hamownia", "ust_system", "czujniki", "ust_info", "wysoka", "trasa", "czasy_start", "czasy_zwolnij", "czasy_pomiar", "czasy_wynik", "hamownia_start", "hamownia_gotowe", "hamownia_wynik", "hamownia_srednia", "czerwony", "niebieski", "fioletowy", "zolty", "zielony", "niebieski_zimny"}) {
            VehicleData d = new VehicleData();
            Config c = new Config();
            Frame f = new Frame();
            long t = 1000;
            boolean cold = n.endsWith("zimny"), hot = n.equals("goracy");
            if (!n.equals("brak")) {
                float rpm = cold ? 3850 : hot ? 7620 : n.equals("jazda") ? 6650 : 5900, tq = cold ? 180 : hot ? 340 : 265;
                float[][] v = {{12, tq}, {13, rpm}, {32, tq * rpm}, {14, cold ? 48 : hot ? 104 : 91},
                    {15, cold ? 38 : hot ? 133 : n.equals("wysoka") ? 123 : 97}, {17, hot ? 138 : 92}, {18, 412}, {20, 0.42f},
                    {21, hot ? -0.2f : 0.18f}, {22, hot ? 18 : 19}, {23, hot ? 100 : 46}, {24, 0}, {25, -135},
                    {36, 33.25f}, {37, 33.5f}, {38, hot ? 27 : 32.75f}, {39, 33}};
                for (float[] e : v) {
                    d.setName((int) e[0], "VS_ID_SENSOR_" + (int) e[0]);
                    d.record((int) e[0], e[1], t);
                }
            }
            d.fill(f, c, t + 100);
            BufferedImage im = new BufferedImage(800, 480, BufferedImage.TYPE_INT_RGB);
            Canvas cv = new Canvas(im.createGraphics());
            c.theme = n.startsWith("niebieski") ? 1 : n.equals("fioletowy") ? 2 : n.equals("zolty") ? 3
                    : n.equals("zielony") ? 4 : 0;
            r.setStyle(c);
            for (int i = 0; i < 24; i++) {
                double w = Math.toRadians(i * 15);
                f.gEnv[i] = n.equals("brak") ? 0 : (float) (0.35 + 0.65 * Math.abs(Math.cos(w)) + 0.2 * Math.sin(w * 3));
            }
            for (int i = 0; i < 12 && f.trailN > 0; i++) {
                f.trailX[i] = -0.7f + i * 0.1f;
                f.trailY[i] = (float) Math.sin(i / 3.0) * 0.4f;
                f.trailN = i + 1;
            }
            boolean set = n.startsWith("ust_") || n.equals("czujniki");
            boolean perf = n.startsWith("czasy") || n.startsWith("hamownia") || n.equals("trasa");
            if (!set && !perf) r.drawStatic(cv, Renderer.S_DASH);
            if (set) {
                r.drawStatic(cv, Renderer.S_SET);
                Ui ui = new Ui(d, r, new Ui.Host() {
                    @Override
                    public void saveConfig(String s) { }

            @Override
            public void savePerf() { }

            @Override
            public void saveText(String k, String v) { }

            @Override
            public String loadText(String k) { return ""; }

                    @Override
                    public String[] systemInfo() { return new String[] {"FifiSensor 0.12, tylko odczyt", "Autostart: sygnałów startu systemu 4", "Android 2.3.7 / API 10"}; }

                    @Override
                    public void startProbe() { }

                    @Override
                    public String uninstall() { return ""; }
                }, "", "");
                ui.screen = Ui.SET;
                ui.tab = java.util.Arrays.asList("ust_wyglad", "ust_temperatury", "ust_alarmy", "ust_hamownia", "ust_system",
                        "czujniki", "ust_info").indexOf(n);
                ui.showInfo();
                ui.draw(cv, t + 100);
            } else if (perf) {
                perf(r, cv, d, n, t);
            } else {
                r.drawLive(cv, f, c, f.rpm, 0);
                if (n.equals("podpowiedz")) r.drawHint(cv);
            }
            ImageIO.write(im, "png", new File("build/preview/" + n + ".png"));
        }
    }

    private static void perf(Renderer r, Canvas cv, VehicleData d, String n, long t) {
        Perf p = new Perf();
        p.best[0] = 5.7f;
        p.best[1] = 2.9f;
        p.last[1] = 3.1f;
        for (int k = 0; k < 3 && !n.equals("hamownia_start"); k++) {
            int c = 22;
            float[] rr = new float[c], nm = new float[c], kw = new float[c];
            for (int i = 0; i < c; i++) {
                rr[i] = 2650 + i * 222 + k * 40;
                float x = (rr[i] - 5200) / 5200f;
                nm[i] = (365 - k * 4) * (1 - 0.72f * x * x);
                kw[i] = i == 0 || i == c - 1 ? Float.NaN : nm[i] * rr[i] / 9549f * (0.85f + 0.012f * (float) Math.sin(i * 1.7 + k));
            }
            p.add(new Perf.Run(18, 1750, rr, nm, kw));
        }
        String saved = p.save();
        Ui ui = new Ui(d, r, new Ui.Host() {
            @Override
            public void saveConfig(String s) { }

            @Override
            public void savePerf() { }

            @Override
            public void saveText(String k, String v) { }

            @Override
            public String loadText(String k) { return ""; }

            @Override
            public String[] systemInfo() { return new String[] {"FifiSensor 0.12, tylko odczyt", "Autostart: sygnałów startu systemu 4", "Android 2.3.7 / API 10"}; }

                    @Override
                    public void startProbe() { }

                    @Override
                    public String uninstall() { return ""; }
        }, "theme=2;", saved);
        ui.screen = n.startsWith("czasy") ? Ui.TIMES : n.equals("trasa") ? Ui.TRIP : Ui.DYNO;
        if (n.equals("trasa")) {
            for (int i = 0; i < 2600; i++) {    // ok. 22 minuty jazdy
                long at = 2000 + i * 500L;
                double kmh = 55 + 45 * Math.sin(i / 90.0);
                float[][] ev = {{12, 120}, {13, 0}, {17, (float) kmh}, {18, 412}, {19, (float) (60 + kmh * 1.6)}, {22, i < 300 ? 18 : 4}, {23, 20},
                    {32, (float) (120 * kmh * 31)}};
                for (float[] e : ev) d.record((int) e[0], e[1], at);
            }
        }
        ui.test = 1;
        ui.runIndex = n.equals("hamownia_srednia") ? -1 : 2;
        d.fill(ui.frame, ui.config, n.equals("trasa") ? 2000 + 2600 * 500L + 10 : t + 100);
        System.arraycopy(p.last, 0, ui.perf.last, 0, Perf.TESTS);
        Perf q = ui.perf;
        q.test = 1;
        if (n.equals("czasy_zwolnij")) {
            q.state = Perf.WAIT;
            q.hint = "ZWOLNIJ PONIŻEJ 58";
        } else if (n.equals("czasy_pomiar")) {
            q.state = Perf.RUN;
            q.startT = t - 2300;
        } else if (n.equals("czasy_wynik")) {
            q.state = Perf.DONE;
            q.result = 2.7f;
            q.last[1] = 2.7f;
            q.best[1] = 2.7f;
            q.previousBest = 2.9f;
            q.record = true;
        } else if (n.equals("hamownia_gotowe")) {
            q.dyno = true;
            q.state = Perf.READY;
            q.hint = "GAZ DO OPORU";
            for (int i = 0; i < 4; i++) q.cond[i] = true;
        }
        r.drawStatic(cv, ui.staticKind());
        ui.draw(cv, t + 100);
    }
}
