package pl.fifisensor.dash;

public class TripTest {
    static int n;

    static void check(boolean ok, String what) {
        n++;
        if (!ok) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        // 100 km/h przy 10 l/h (166,7 ml/min) = 10 l/100 km
        Trip t = new Trip();
        long now = 1000;
        for (int i = 0; i <= 7200; i++, now += 500) t.onPacket(now, 100, 166.67f);
        check(Math.abs(t.km() - 100) < 0.1, "dystans " + t.km());
        check(Math.abs(t.average() - 10) < 0.05 && Math.abs(t.instant() - 10) < 0.05, "spalanie " + t.average());
        check(Math.abs(t.liters() - 10) < 0.05 && Math.abs(t.avgKmh() - 100) < 0.5, "litry, srednia");
        // postoj: l/h, bez l/100 km
        t.onPacket(now, 0, 40.63f);
        check(!Frame.ok(t.instant()) && Math.abs(t.litersPerHour() - 2.44f) < 0.01, "postoj");
        // luka powyzej 2 s nie jest liczona, ponad 2 min = nowa trasa
        float km = t.km();
        t.onPacket(now + 30000, 100, 100);
        check(t.km() == km, "luka bez doliczania");
        t.onPacket(now + 30000 + Trip.NEW_TRIP_MS + 1, 50, 100);
        check(t.km() == 0 && t.maxKmh == 50, "nowa trasa po zgaszeniu");
        check(!Frame.ok(t.average()), "za krotko na srednia");

        // biegi: uczy sie w M3, w D rozpoznaje wszystkie
        Gears g = new Gears();
        float s = 30f;                         // obr. na km/h w 1:1
        check(g.match(2000, 60) == 0, "bez nauki nic");
        for (int i = 0; i < 6; i++) g.learn(18, s * Gears.RATIO[2] * 50, 50, 20);
        check(g.learned() == 1 && g.dirty, "M3 nauczony");
        for (int b = 0; b < 7; b++) check(g.match(s * Gears.RATIO[b] * 40, 40) == b + 1, "D" + (b + 1));
        check(g.match(s * (float) Math.sqrt(Gears.RATIO[3] * Gears.RATIO[4]) * 40, 40) == 0, "miedzy biegami = samo D");
        check(g.match(s * Gears.RATIO[0] * 1.12f * 20, 20) == 1, "D1 mimo poslizgu konwertera");
        check(g.match(s * Gears.RATIO[2] * 1.10f * 40, 40) == 3, "D3 mimo poslizgu konwertera");
        check(g.match(s * Gears.RATIO[6] * 1.07f * 90, 90) == 0, "7 i 6 blisko: bez zgadywania");
        g.learn(18, 9000, 50, 20);
        check(Math.abs(g.k[2] - s * Gears.RATIO[2]) < 0.01, "odstajaca probka pominieta");
        g.learn(18, 3000, 50, 100);
        g.learn(30, 3000, 50, 10);
        check(g.n[2] == 6, "pelny gaz i zly bieg pominiete");
        g.learn(16, s * Gears.RATIO[1] * 30, 30, 20);
        check(g.n[0] == 0, "M1 z przelozeniem M2 (zmiana biegu) pominiete");
        g.learn(16, s * Gears.RATIO[0] * 30 * 1.05f, 30, 20);
        check(g.n[0] == 1, "M1 zgodny z M3 przyjety");
        Gears h = new Gears();
        h.load(g.save());
        check(h.learned() == 1 && Math.abs(h.k[2] - g.k[2]) < 0.001, "zapis");
        h.load("smieci");
        h.load("1,2;3");
        check(h.learned() == 1, "zly zapis");
        h.clear();
        check(h.learned() == 0, "kasowanie");

        // przez VehicleData: paczka w M3 uczy, w D pokazuje D3
        VehicleData d = new VehicleData();
        Config c = new Config();
        Frame f = new Frame();
        long at = 1000;
        for (int i = 0; i < 10; i++, at += 500) pack(d, at, 18, 2500, 50, 150);   // pierwsze 1,5 s po zmianie biegu bez nauki
        pack(d, at, 4, 2500, 50, 150);
        d.fill(f, c, at + 10);
        check(f.gear.equals("D3"), "D3: " + f.gear);
        check(Math.abs(f.lph - 6.0f) < 0.01 && Math.abs(f.instL100 - 12f) < 0.05, "spalanie z auta (skala 2/3) " + f.lph);
        check(f.tripKm > 0.05 && f.gearsLearned == 1, "trasa");
        c.gearD = 0;
        d.fill(f, c, at + 20);
        check(f.gear.equals("D"), "wylaczone");
        c.gearD = 1;
        c.fuelCal = 10;
        d.setConfig(c);
        pack(d, at + 500, 4, 2500, 50, 150);
        d.fill(f, c, at + 510);
        check(Math.abs(f.lph - 6.6f) < 0.01, "korekta spalania");
        // animacja obrotow
        Ui.Anim an = new Ui.Anim();
        check(!Frame.ok(an.at(0)), "pusta");
        an.go(1000, 0, 0, false);
        check(an.at(0) == 1000, "pierwsza wartosc od razu");
        an.go(3000, 100, 600, true);
        check(Math.abs(an.at(400) - 2000) < 1 && an.at(800) == 3000, "liniowo do nowej wartosci");
        an.go(1000, 400, 300, false);
        check(an.at(400) == 2000 && an.at(550) < 1500 && an.at(550) > 1000 && an.at(700) == 1000, "zmiana w trakcie bez skoku");
        // laczenie z czujnikami
        VehicleData lk = new VehicleData();
        Frame lf = new Frame();
        Config lc = new Config();
        check(lk.lastEvent() == 0, "jeszcze nic");
        lk.linked(39, 39, 1000, false, true);
        lk.fill(lf, lc, 5000);
        check(!lf.anyData && lf.linking, "laczenie, nie awaria");
        lk.fill(lf, lc, 22000);
        check(!lf.linking, "po 20 s bez danych: brak danych");
        lk.linked(39, 39, 22000, true, false);
        lk.fill(lf, lc, 23000);
        check(!lf.linking && lk.link(23000).contains("ponownych podłączeń 1"), "kolejna proba tej samej serii");
        lk.linked(39, 39, 23000, true, true);
        lk.fill(lf, lc, 23100);
        check(lf.linking, "nowa seria prob");
        lk.record(17, 50, 23500);
        lk.fill(lf, lc, 23600);
        check(lf.anyData && !lf.linking && lk.lastEvent() == 23500, "dane plyna");
        lk.record(17, Float.NaN, 30000);
        lk.record(32, Float.NaN, 30010);
        lk.fill(lf, lc, 30100);
        check(lk.lastEvent() == 23500 && !lf.anyData, "puste odczyty to nie dane: straznik ma podlaczyc od nowa");
        check(lk.link(30100).contains("puste odczyty 2"), "puste odczyty widac w INFO");
        check(lk.coreAt() == 23500, "straznik patrzy na predkosc i moc");
        lk.setName(17, "VS_ID_VEHICLE_SPEED");
        lk.raw(17, new float[] {50, 0, 0}, 3, 1000000000L, 23500);
        lk.raw(17, new float[] {51, 0, 0}, 3, 1606000000L, 24100);
        java.util.List<String> tab = new java.util.ArrayList<String>();
        lk.table(tab, 24200);
        String sp = null;
        for (String row : tab) if (row.contains("VEHICLE_SPEED")) sp = row;
        check(sp != null && sp.contains("[51 0 0] a3 606ms") && sp.length() < 92, "tabela czujnikow: " + sp);
        check(lk.fuelInfo(24200).startsWith("Spalanie: surowe 19=-") && lk.gearInfo().contains("1:-/0"), "spalanie i biegi w INFO");
        lk.record(37, 33, 30200);
        check(lk.coreAt() == 23500, "same opony to nie polaczenie z autem");
        check(lk.sensor(1, 30300)[6].startsWith("puste"), "w czujnikach widac puste odczyty: " + lk.sensor(1, 30300)[6]);
        System.out.println("OK: " + n + " sprawdzen");
    }

    /** Paczka jak z InTouch: moment, obroty (0 jak w Q50 2014), predkosc, paliwo, bieg, gaz, moc. */
    static void pack(VehicleData d, long t, int gear, float rpm, float kmh, float flow) {
        float tq = 100;
        float[][] ev = {{12, tq}, {13, 0}, {17, kmh}, {19, flow}, {22, gear}, {23, 20}, {32, tq * rpm}};
        for (float[] e : ev) d.record((int) e[0], e[1], t);
    }
}
