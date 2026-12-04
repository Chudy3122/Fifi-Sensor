package pl.fifisensor.dash;

/** Wszystkie ustawienia uzytkownika. Bez zaleznosci od Androida. */
final class Config {
    static final int THEMES = 5;

    // wyglad
    int theme;                // kolor akcentu
    int dim;                  // przyciemnienie ekranu, %
    int tempUnit;             // 0 C, 1 F
    int speedUnit;            // 0 km/h, 1 mph
    int powerUnit;            // 0 KM, 1 kW, 2 hp
    int torqueUnit;           // 0 Nm, 1 lb-ft
    int pressUnit;            // 0 bar, 1 psi
    // ostrzezenia
    int oilCold = 70;         // ponizej: silnik zimny
    int oilWarn = 120;        // od tej wartosci: wysoka
    int oilHot = 130;         // od tej wartosci: alarm
    int coolantCold = 70, coolantWarn = 105, coolantHot = 110;
    int coldRpm = 3000;       // limit obrotow na zimno
    int redline = 7500;
    int tyreLow = 20;         // dziesiate bara
    int tyreHigh = 29;
    int banner = 1;
    // hamownia
    int mass = 1800;          // kg z kierowca i paliwem
    int awd = 1;              // 0 RWD, 1 AWD: opory z testow EPA
    int dynoGear;             // 0 M3, 1 M4, 2 oba
    int crank;                // 0 moc na kolach, 1 przeliczona na silnik
    int loss = 18;            // straty napedu, %
    int speedCal;             // korekta predkosci, dziesiate procenta
    // system
    int flipLat, flipLon, flipSteer;
    int autostart;            // wlaczany recznie, gdy wszystko dziala
    int autoDelay = 30;       // sekundy po starcie systemu
    int light;                // tryb lekki: mniej efektow
    int fuelCal;              // korekta spalania, %
    int gearD = 1;            // prawdziwy bieg w D
    int smooth = 1;           // animacja obrotomierza: 0 wyl, 1 plynna, 2 maks
    int hints = 1;            // podpowiedz przy starcie: 0 nigdy, 1 trzy razy, 2 zawsze
    /** Nie zapisywane: ile biegow juz nauczono. */
    int gearsLearned;

    private static final String[] KEYS = {"theme", "dim", "tempUnit", "speedUnit", "powerUnit", "torqueUnit",
        "pressUnit", "oilCold", "oilHot", "coolantHot", "coldRpm", "redline", "tyreLow", "tyreHigh", "banner",
        "mass", "awd", "dynoGear", "crank", "loss", "speedCal", "flipLat", "flipLon", "flipSteer",
        "oilWarn", "coolantCold", "coolantWarn", "autostart", "autoDelay", "light", "fuelCal", "gearD", "smooth", "hints"};

    private int[] values() {
        return new int[] {theme, dim, tempUnit, speedUnit, powerUnit, torqueUnit, pressUnit, oilCold, oilHot,
            coolantHot, coldRpm, redline, tyreLow, tyreHigh, banner, mass, awd, dynoGear, crank, loss, speedCal,
            flipLat, flipLon, flipSteer, oilWarn, coolantCold, coolantWarn, autostart, autoDelay, light, fuelCal, gearD, smooth, hints};
    }

    private void set(int[] v) {
        int i = 0;
        theme = range(v[i++], 0, THEMES - 1);
        dim = range(v[i++], 0, 60);
        tempUnit = range(v[i++], 0, 1);
        speedUnit = range(v[i++], 0, 1);
        powerUnit = range(v[i++], 0, 2);
        torqueUnit = range(v[i++], 0, 1);
        pressUnit = range(v[i++], 0, 1);
        oilCold = range(v[i++], 40, 95);
        oilHot = range(v[i++], 110, 150);
        coolantHot = range(v[i++], 100, 125);
        coldRpm = range(v[i++], 2000, 5000);
        redline = range(v[i++], 6000, 8000);
        tyreLow = range(v[i++], 15, 25);
        tyreHigh = range(v[i++], 26, 40);
        banner = range(v[i++], 0, 1);
        mass = range(v[i++], 1500, 2300);
        awd = range(v[i++], 0, 1);
        dynoGear = range(v[i++], 0, 2);
        crank = range(v[i++], 0, 1);
        loss = range(v[i++], 8, 25);
        speedCal = range(v[i++], -80, 80);
        flipLat = range(v[i++], 0, 1);
        flipLon = range(v[i++], 0, 1);
        flipSteer = range(v[i++], 0, 1);
        oilWarn = range(v[i++], 100, 145);
        coolantCold = range(v[i++], 50, 85);
        coolantWarn = range(v[i++], 95, 120);
        autostart = range(v[i++], 0, 1);
        autoDelay = range(v[i++], 10, 120);
        light = range(v[i++], 0, 1);
        fuelCal = range(v[i++], -30, 30);
        gearD = range(v[i++], 0, 1);
        smooth = range(v[i++], 0, 2);
        hints = range(v[i], 0, 2);
    }

    void reset() { set(new Config().values()); }

    String save() {
        int[] v = values();
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < KEYS.length; i++) s.append(KEYS[i]).append('=').append(v[i]).append(';');
        return s.toString();
    }

    /** Nieznane i uszkodzone wpisy sa pomijane, wartosci spoza zakresu obcinane. */
    void load(String s) {
        int[] v = values();
        for (String part : s.split(";")) {
            int eq = part.indexOf('=');
            if (eq < 0) continue;
            for (int i = 0; i < KEYS.length; i++) {
                if (!KEYS[i].equals(part.substring(0, eq))) continue;
                try {
                    v[i] = Integer.parseInt(part.substring(eq + 1));
                } catch (NumberFormatException ignored) {
                    // zostaje poprzednia wartosc
                }
            }
        }
        set(v);
    }

    /** Pilnuje zakresow po zmianie pola. */
    void clampAll() { set(values()); }

    private static int range(int v, int lo, int hi) { return v < lo ? lo : v > hi ? hi : v; }

    // ------------------------------------------------------------- jednostki

    float temp(float c) { return tempUnit == 0 ? c : c * 1.8f + 32f; }

    String tempName() { return tempUnit == 0 ? "°C" : "°F"; }

    float speed(float kmh) { return speedUnit == 0 ? kmh : kmh * 0.621371f; }

    String speedName() { return speedUnit == 0 ? "km/h" : "mph"; }

    float power(float kw) { return powerUnit == 0 ? kw * 1.35962f : powerUnit == 1 ? kw : kw * 1.34102f; }

    String powerName() { return powerUnit == 0 ? "KM" : powerUnit == 1 ? "kW" : "hp"; }

    float torque(float nm) { return torqueUnit == 0 ? nm : nm * 0.737562f; }

    String torqueName() { return torqueUnit == 0 ? "Nm" : "lb-ft"; }

    float press(float bar) { return pressUnit == 0 ? bar : bar * 14.5038f; }

    String pressName() { return pressUnit == 0 ? "bar" : "psi"; }

    String pressText(float bar) {
        return pressUnit == 0 ? Renderer.one(bar) : String.valueOf(Math.round(press(bar)));
    }
}
