package pl.fifisensor.dash;

public class VehicleDataTest {
    static int n;

    static void check(boolean ok, String what) {
        n++;
        if (!ok) throw new AssertionError(what);
    }

    static void near(float a, float b, float eps, String what) {
        check(Math.abs(a - b) <= eps, what + ": " + a + " != " + b);
    }

    public static void main(String[] x) {
        Config c = new Config();
        Frame f = new Frame();
        VehicleData d = new VehicleData();
        d.fill(f, c, 1000);
        check(!f.anyData && !Frame.ok(f.rpm) && f.gear.equals("--"), "start bez danych");

        // zwykly odczyt, 300 Nm przy 5000 obr. = 157.08 kW
        d.record(12, 300, 1000);
        d.record(13, 5000, 1001);
        d.record(32, 1500000, 1002);
        d.record(15, 95, 1000);
        d.record(37, 33, 1000);
        d.record(36, 0, 1000);
        d.record(22, 18, 1000);
        d.fill(f, c, 1100);
        near(f.rpm, 5000, 0, "rpm");
        near(f.powerKw, 157.08f, 0.1f, "moc");
        check(!f.rpmEstimated, "nie szacowane");
        near(f.tyre[0], 2.275f, 0.01f, "opona");
        check(!Frame.ok(f.tyre[1]), "opona 0 = brak");
        check(f.gear.equals("M3"), "bieg");
        check(!f.oilIsCold && !f.coldOverRev, "cieply olej");
        near(f.rpmPeak, 5000, 0, "peak");

        // RPM = 0 w czasie jazdy -> szacowanie
        d.record(17, 80, 2000);
        d.record(12, 200, 2000);
        d.record(13, 0, 2001);
        d.record(32, 600000, 2002);
        d.fill(f, c, 2100);
        check(f.rpmEstimated, "szacowane");
        near(f.rpm, 3000, 1, "szac. rpm");
        // hamowanie silnikiem: obie wartosci ujemne
        d.record(12, -40, 2200);
        d.record(13, 0, 2201);
        d.record(32, -80000, 2202);
        d.fill(f, c, 2300);
        near(f.rpm, 2000, 1, "hamowanie silnikiem");
        // pomieszana kolejnosc / stary moment nie tworza pary
        d.record(32, 999999, 2400);
        d.record(12, 100, 2500);
        d.record(13, 0, 2501);
        d.record(32, 700000, 2700);
        d.fill(f, c, 2800);
        near(f.rpm, 2000, 1, "odrzucona para");

        // przeterminowanie
        d.fill(f, c, 20000);
        check(!f.anyData && !Frame.ok(f.speed) && !Frame.ok(f.rpm), "stare = brak");

        // zgaszony silnik
        VehicleData e = new VehicleData();
        e.record(13, 0, 1000);
        e.record(32, 0, 1000);
        e.record(17, 0, 1000);
        e.fill(f, c, 1100);
        near(f.rpm, 0, 0, "silnik zgaszony");
        // jazda, RPM 0, brak szacunku -> brak danych, nie 0
        e.record(17, 50, 1200);
        e.fill(f, c, 1300);
        check(!Frame.ok(f.rpm), "nie udawaj zera");

        // olej i plyn
        VehicleData o = new VehicleData();
        o.record(15, 40, 1000);
        o.record(13, 3000, 1000);
        o.fill(f, c, 1100);
        check(f.oilIsCold && !f.coldOverRev, "na limicie bez alarmu");
        o.record(13, 3100, 1200);
        o.fill(f, c, 1300);
        check(f.coldOverRev, "alarm");
        o.record(15, -50, 1400);
        o.fill(f, c, 1500);
        check(!Frame.ok(f.oil) && !f.coldOverRev, "-50 = brak czujnika");
        o.record(15, 131, 1600);
        o.record(14, 112, 1600);
        o.fill(f, c, 1700);
        check(f.oilIsHot && f.coolantIsHot, "goraco");
        o.record(15, 122, 1710);
        o.record(14, 106, 1710);
        o.fill(f, c, 1720);
        check(f.oilIsWarm && !f.oilIsHot && f.coolantIsWarm && !f.coolantIsHot, "wysoka bez alarmu");
        o.record(14, 69, 1730);
        o.fill(f, c, 1740);
        check(f.coolantIsCold, "plyn zimny");
        o.record(13, Float.NaN, 1800);        // bez wyjatku
        o.record(99, 1, 1800);
        o.record(-1, 1, 1800);

        VehicleData gd = new VehicleData();
        gd.record(20, 0.8f, 1000);
        gd.record(21, 0f, 1000);
        gd.record(25, -120f, 1000);
        gd.fill(f, c, 1050);
        gd.fill(f, c, 1100);
        near(f.gEnv[0], 0.8f, 0.001f, "obwiednia G");
        check(f.trailN == 1, "slad tylko z nowych probek");
        near(f.steer, -120, 0, "skret");
        for (int i = 0; i < 40; i++) {
            gd.record(20, -0.5f, 2000 + i);
            gd.record(21, 0f, 2000 + i);
            gd.fill(f, c, 2000 + i);
        }
        check(f.trailN == Frame.TRAIL, "slad ma staly rozmiar");
        near(f.gEnv[12], 0.5f, 0.001f, "obwiednia w lewo");
        gd.resetPeaks();
        gd.fill(f, c, 2040);
        near(f.gEnv[0], 0, 0, "kasowanie obwiedni");

        Settings.change(Settings.THEME, -1, c);
        check(c.theme == 4 && Renderer.THEME.length == Config.THEMES, "motyw");
        for (int i = 0; i < 50; i++) Settings.change(Settings.OIL_COLD, -1, c);
        check(c.oilCold == 40, "zakres progu");
        // kazdy wiersz: opis, wartosc, zmiana w obie strony i zapis
        for (int[] tab : Settings.ITEMS) {
            for (int id : tab) {
                check(Settings.label(id).length() > 0 && Settings.value(id, c).length() > 0, "wiersz " + id);
                if (Settings.isAction(id)) continue;
                Config q = new Config();
                String before = q.save();
                Settings.change(id, 1, q);
                boolean up = !q.save().equals(before);
                Config w = new Config();
                Settings.change(id, -1, w);
                check(up || !w.save().equals(before), "zmiana " + id);
                String[] op = Settings.options(id);
                for (int i = 0; op != null && i < op.length; i++) {
                    Settings.choose(id, i, w);
                    check(Settings.value(id, w).equals(op[i]), "opcja " + id);
                }
                check(op != null || Settings.fraction(id, new Config()) >= 0 && Settings.fraction(id, new Config()) <= 1, "zakres " + id);
                Config l = new Config();
                l.load(q.save());
                check(l.save().equals(q.save()), "zapis " + id);
            }
        }
        Config bad = new Config();
        bad.load("mass=99999;oilHot=x;smieci;theme=77;=;");
        check(new Config().mass == 1800 && new Config().awd == 1 && new Config().autoDelay == 30 && new Config().autostart == 0, "domyslne auto");
        check(bad.mass == 2300 && bad.oilHot == 130 && bad.theme == 4, "uszkodzony zapis");
        bad.reset();
        check(bad.save().equals(new Config().save()), "domyslne");
        near(bad.temp(100), 100, 0, "C");
        bad.tempUnit = 1;
        near(bad.temp(100), 212, 0.01f, "F");

        VehicleData rt = new VehicleData();
        check(rt.rate().endsWith("brak paczek"), "brak paczek");
        for (int i = 0; i < 5; i++) rt.record(32, 1, 1000 + i * 500 + (i == 4 ? 300 : 0));
        check(rt.rate().contains("co 575 ms, najdłużej 800 ms, paczek 4"), rt.rate());

        // odwrocenie osi i korekta predkosci
        Config fc = new Config();
        fc.flipLat = 1;
        fc.speedCal = -20;
        VehicleData fd = new VehicleData();
        fd.setConfig(fc);
        fd.record(17, 100, 1000);
        fd.record(20, 0.5f, 1000);
        fd.record(17, 50, 1100);
        fd.fill(f, fc, 1150);
        near(f.speed, 49, 0.01f, "korekta predkosci");
        near(f.gLat, -0.5f, 0.001f, "odwrocone G");
        fd.setExtra(17, 2, 7f);
        String[] row = fd.sensor(0, 1150);
        check(fd.sensorCount() == 2 && row[0].equals("17") && row[2].equals("49") && row[4].equals("98")
                && row[6].equals("x2: 7"), "wiersz czujnika");
        check(fd.sensor(2, 1150) == null, "koniec listy");
        fd.resetMinMax();
        check(fd.sensor(0, 1150)[4].equals("49"), "kasowanie min/maks");

        // nawigacja: w ruchu ustawienia zablokowane, na postoju otwarte, akcja wymaga potwierdzenia
        final int[] saves = {0, 0, 0, 0};
        VehicleData ud = new VehicleData();
        Ui ui = new Ui(ud, new Renderer(null, null, new android.graphics.Bitmap[3]), new Ui.Host() {
            @Override
            public void saveConfig(String s) { saves[0]++; }

            @Override
            public void savePerf() { saves[3]++; }

            @Override
            public void saveText(String k, String v) { }

            @Override
            public String loadText(String k) { return ""; }

            @Override
            public String[] systemInfo() { return new String[0]; }

            @Override
            public void startProbe() { saves[2]++; }

            @Override
            public String uninstall() {
                saves[1]++;
                return "ok";
            }
        }, "theme=2;", "");
        check(ui.config.theme == 2, "wczytany motyw");
        int idle = ui.renderer.rpmColor(800), mid = ui.renderer.rpmColor(0.42f * 7500), top = ui.renderer.rpmColor(7500);
        check(idle == 0xFFFFFFFF && mid == 0xFF2EE86B && top == 0xFFFF2233, "skala obrotow");
        check(ui.hint, "podpowiedz na start");
        ui.touch(400, 400, 0, false, 900);
        check(!ui.hint && ui.screen == Ui.DASH, "dotkniecie zamyka podpowiedz");
        ud.record(17, 60, 1000);
        ui.refresh(1000);
        ui.touch(756, 452, 0, false, 1010);
        check(ui.screen == Ui.DASH, "w ruchu zablokowane");
        ud.record(17, 0, 2000);
        ui.refresh(2000);
        ui.touch(756, 452, 0, false, 2010);
        check(ui.screen == Ui.SET && ui.tab == 0 && saves[2] == 1, "zebatka otwiera i uruchamia test");
        check(Renderer.infoPages(5) == 1 && Renderer.infoPages(14) == 1 && Renderer.infoPages(15) == 2 && Renderer.infoPages(34) == 2
                && Renderer.infoPages(35) == 3, "strony info");
        check(ui.touch(680, 60, 0, false, 2020) && ui.config.theme == 3 && saves[0] == 1, "wybor koloru wprost");
        check(!ui.touch(550, 60 + 53 * 5, 0, false, 2022) && ui.config.powerUnit == 0, "KM");
        ui.touch(620, 60 + 53 * 5, 0, false, 2024);
        check(ui.config.powerUnit == 1, "kW wybrane wprost");
        ui.touch(740, 60 + 53, 0, false, 2026);
        check(ui.config.dim == 10, "plus");
        ui.touch(500, 60 + 53, 0, false, 2028);
        check(ui.config.dim == 0, "minus");
        ui.touch(90, 18 + 4 * 55 + 20, 0, false, 2030);
        check(ui.tab == 4, "dzial SYSTEM");
        ui.touch(640, 46 + 7 * 53 + 20, 0, false, 2032);
        check(saves[1] == 0, "odinstalowanie pyta");
        ui.touch(640, 46 + 7 * 53 + 20, 0, false, 2034);
        check(saves[1] == 1, "odinstalowanie po potwierdzeniu");
        ui.touch(640, 46 + 6 * 53 + 20, 0, false, 2040);
        check(ui.config.theme == 3 && ui.confirming(Settings.DEFAULTS), "pyta o potwierdzenie");
        ui.touch(640, 46 + 6 * 53 + 20, 0, false, 2050);
        check(ui.config.theme == 0, "przywrocone");
        ui.touch(640, 46 + 5 * 53 + 20, 0, false, 2060);
        ui.refresh(9000);
        check(!ui.confirming(Settings.CLEAR_PEAKS), "potwierdzenie wygasa");
        ui.touch(90, 430, 0, false, 9010);
        check(ui.screen == Ui.DASH, "powrot");
        ui.touch(300, 300, -300, false, 9020);
        check(ui.screen == Ui.TRIP, "przesuniecie");
        ui.touch(546, 20, 0, false, 9025);
        check(ui.screen == Ui.TIMES, "zakladka CZASY");
        ui.touch(100, 52 + 84 + 10, 0, false, 9030);
        check(ui.test == 1 && ui.perf.state == Perf.IDLE, "wybor 60-100 niczego nie uruchamia");
        ui.touch(640, 430, 0, false, 9040);
        check(ui.perf.state == Perf.WAIT && ui.perf.test == 1, "START uzbraja");
        ui.touch(640, 430, 0, false, 9050);
        check(ui.perf.state == Perf.IDLE, "STOP");
        ui.touch(640, 430, 0, false, 9060);
        ui.touch(100, 60, 0, false, 9070);
        check(ui.test == 0 && ui.perf.state == Perf.IDLE, "zmiana testu wylacza");
        ui.touch(640, 430, 0, false, 9080);
        ui.touch(670, 20, 0, false, 9090);
        check(ui.screen == Ui.DYNO && ui.perf.state == Perf.IDLE, "wyjscie wylacza czekanie");
        ui.touch(640, 440, 0, false, 9100);
        check(ui.perf.dyno && ui.perf.state == Perf.WAIT, "START hamowni");
        ui.touch(780, 370, 0, false, 9110);
        ui.touch(300, 20, 0, false, 9120);
        check(ui.screen == Ui.DASH && ui.perf.state == Perf.IDLE, "zakladka ZEGARY");
        ui.touch(700, 400, 0, false, 9121);
        check(ui.screen == Ui.TRIP, "SPALANIE otwiera TRASA");
        ui.touch(298, 20, 0, false, 9122);
        ui.touch(400, 250, 0, false, 9123);
        check(ui.screen == Ui.TIMES, "predkosc otwiera CZASY");
        ui.touch(298, 20, 0, false, 9124);
        ui.touch(100, 420, 0, false, 9125);
        check(ui.screen == Ui.DYNO, "MOC otwiera HAMOWNIA");
        ui.touch(298, 20, 0, false, 9126);
        ui.touch(300, 300, -80, false, 9127);
        check(ui.screen == Ui.TRIP, "krotszy ruch palca wystarcza");
        ui.touch(298, 20, 0, false, 9128);
        ui.touch(300, 300, 300, false, 9130);
        check(ui.screen == Ui.DYNO, "przesuniecie wstecz");
        ui.touch(546, 20, 0, false, 9140);
        ui.touch(100, 52 + 84 + 10, 0, false, 9150);
        ui.touch(640, 430, 0, false, 9160);
        for (int i = 0; i < 14; i++) {
            long at = 10000 + i * 500;
            ud.record(17, 50 + i * 4, at);
            ud.record(23, 100, at);
            ud.record(32, 1, at);
            ui.refresh(at + 10);
        }
        check(ui.perf.state == Perf.DONE && saves[3] == 1, "wynik zapisany od razu i tylko raz");
        Perf back = new Perf();
        back.load(ud.savePerf());
        check(back.best[1] > 0, "rekord w zapisie");

        check(VehicleData.gear(1).equals("P") && VehicleData.gear(4).equals("D")
                && VehicleData.gear(22).equals("M7"), "biegi");
        System.out.println("OK: " + n + " sprawdzen");
    }
}
