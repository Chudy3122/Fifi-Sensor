package pl.fifisensor.dash;

/** Opis zakladki ustawien: dzialy, wiersze, wartosci i zmiany. */
final class Settings {
    static final String[] TABS = {"WYGLĄD", "TEMPERATURY", "JAZDA", "HAMOWNIA", "SYSTEM", "CZUJNIKI", "INFO"};
    static final int TAB_TEMP = 1, TAB_SENSORS = 5, TAB_INFO = 6;

    static final int THEME = 0, DIM = 1, TEMP = 2, SPEED = 3, POWER = 4, TORQUE = 5, PRESS = 6,
            OIL_COLD = 10, OIL_HOT = 11, COOL_HOT = 12, COLD_RPM = 13, REDLINE = 14, TYRE_LOW = 15, TYRE_HIGH = 16,
            BANNER = 17, OIL_WARN = 18, COOL_COLD = 19, COOL_WARN = 9, MASS = 20, AWD = 21, GEAR = 22, CRANK = 23, LOSS = 24, SPEED_CAL = 25,
            CLEAR_CURVE = 26, CLEAR_TIMES = 27, FLIP_LAT = 30, FLIP_LON = 31, FLIP_STEER = 32,
            CLEAR_PEAKS = 33, DEFAULTS = 34, AUTOSTART = 35, AUTO_DELAY = 36, UNINSTALL = 37, LIGHT = 38, FUEL_CAL = 39, GEAR_D = 40, CLEAR_GEARS = 41, SMOOTH = 42, HINTS = 43;

    static final int[][] ITEMS = {
        {THEME, DIM, LIGHT, SPEED, TEMP, POWER, TORQUE, PRESS},
        {OIL_COLD, OIL_WARN, OIL_HOT, COOL_COLD, COOL_WARN, COOL_HOT, COLD_RPM},
        {SMOOTH, GEAR_D, CLEAR_GEARS, FUEL_CAL, BANNER, REDLINE, TYRE_LOW, TYRE_HIGH},
        {MASS, AWD, GEAR, CRANK, LOSS, SPEED_CAL, CLEAR_CURVE, CLEAR_TIMES},
        {AUTOSTART, AUTO_DELAY, FLIP_LAT, FLIP_LON, FLIP_STEER, HINTS, DEFAULTS, UNINSTALL},
        {},
        {},
    };

    private Settings() { }

    static boolean isAction(int id) {
        return id == CLEAR_CURVE || id == CLEAR_TIMES || id == CLEAR_PEAKS || id == DEFAULTS
                || id == UNINSTALL || id == CLEAR_GEARS;
    }

    static String label(int id) {
        switch (id) {
            case THEME: return "Kolor";
            case DIM: return "Przyciemnienie ekranu";
            case TEMP: return "Temperatura";
            case SPEED: return "Prędkość";
            case POWER: return "Moc";
            case TORQUE: return "Moment";
            case PRESS: return "Ciśnienie opon";
            case OIL_COLD: return "Olej zimny poniżej";
            case OIL_WARN: return "Olej: wysoka od";
            case OIL_HOT: return "Olej: alarm od";
            case COOL_COLD: return "Płyn zimny poniżej";
            case COOL_WARN: return "Płyn: wysoka od";
            case COOL_HOT: return "Płyn: alarm od";
            case COLD_RPM: return "Limit obrotów na zimno";
            case REDLINE: return "Czerwone pole od";
            case TYRE_LOW: return "Opony: za mało poniżej";
            case TYRE_HIGH: return "Opony: za dużo powyżej";
            case BANNER: return "Baner ostrzeżeń";
            case MASS: return "Masa auta z kierowcą";
            case AWD: return "Napęd";
            case GEAR: return "Bieg pomiaru";
            case CRANK: return "Pokazuj moc";
            case LOSS: return "Straty napędu";
            case SPEED_CAL: return "Korekta prędkości";
            case CLEAR_CURVE: return "Wykres hamowni";
            case CLEAR_TIMES: return "Czasy i rekordy";
            case FLIP_LAT: return "G na boki";
            case FLIP_LON: return "G przód-tył";
            case FLIP_STEER: return "Skręt kierownicy";
            case CLEAR_PEAKS: return "Wartości maksymalne";
            case DEFAULTS: return "Wszystkie ustawienia";
            case LIGHT: return "Tryb lekki";
            case FUEL_CAL: return "Korekta spalania";
            case GEAR_D: return "Bieg w trybie D";
            case SMOOTH: return "Płynność obrotomierza";
            case HINTS: return "Podpowiedź przy starcie";
            case CLEAR_GEARS: return "Nauczone przełożenia";
            case AUTOSTART: return "Autostart";
            case AUTO_DELAY: return "Opóźnienie startu";
            case UNINSTALL: return "Aplikacja FifiSensor";
            default: return "";
        }
    }

    static String value(int id, Config c) {
        switch (id) {
            case THEME: return Renderer.THEME[c.theme];
            case DIM: return c.dim == 0 ? "WYŁ." : c.dim + " %";
            case TEMP: return c.tempName();
            case SPEED: return c.speedName();
            case POWER: return c.powerName();
            case TORQUE: return c.torqueName();
            case PRESS: return c.pressName();
            case OIL_COLD: return deg(c, c.oilCold);
            case OIL_WARN: return deg(c, c.oilWarn);
            case OIL_HOT: return deg(c, c.oilHot);
            case COOL_COLD: return deg(c, c.coolantCold);
            case COOL_WARN: return deg(c, c.coolantWarn);
            case COOL_HOT: return deg(c, c.coolantHot);
            case COLD_RPM: return String.valueOf(c.coldRpm);
            case REDLINE: return String.valueOf(c.redline);
            case TYRE_LOW: return c.pressText(c.tyreLow / 10f) + " " + c.pressName();
            case TYRE_HIGH: return c.pressText(c.tyreHigh / 10f) + " " + c.pressName();
            case BANNER: return c.banner == 1 ? "WŁ." : "WYŁ.";
            case MASS: return c.mass + " kg";
            case AWD: return c.awd == 1 ? "AWD" : "RWD";
            case GEAR: return c.dynoGear == 0 ? "M3" : c.dynoGear == 1 ? "M4" : "M3 i M4";
            case CRANK: return c.crank == 1 ? "SILNIK" : "KOŁA";
            case LOSS: return c.loss + " %";
            case SPEED_CAL: return (c.speedCal > 0 ? "+" : c.speedCal < 0 ? "-" : "")
                    + Renderer.one(c.speedCal / 10f) + " %";
            case FLIP_LAT: return flip(c.flipLat);
            case FLIP_LON: return flip(c.flipLon);
            case FLIP_STEER: return flip(c.flipSteer);
            case DEFAULTS: return "PRZYWRÓĆ DOMYŚLNE";
            case LIGHT: return c.light == 1 ? "WŁ." : "WYŁ.";
            case FUEL_CAL: return (c.fuelCal > 0 ? "+" : "") + c.fuelCal + " %";
            case GEAR_D: return c.gearD == 1 ? "D1-D7" : "D";
            case HINTS: return c.hints == 0 ? "WYŁ." : c.hints == 1 ? "3 RAZY" : "ZAWSZE";
            case SMOOTH: return c.smooth == 0 ? "WYŁ." : c.smooth == 1 ? "PŁYNNA" : "MAKS.";
            case CLEAR_GEARS: return "KASUJ (" + c.gearsLearned + " z 7)";
            case AUTOSTART: return c.autostart == 1 ? "WŁ." : "WYŁ.";
            case AUTO_DELAY: return c.autoDelay + " s";
            case UNINSTALL: return "ODINSTALUJ";
            default: return "KASUJ";
        }
    }

    static void change(int id, int d, Config c) {
        switch (id) {
            case THEME: c.theme = wrap(c.theme + d, Config.THEMES); break;
            case DIM: c.dim += 10 * d; break;
            case TEMP: c.tempUnit = wrap(c.tempUnit + d, 2); break;
            case SPEED: c.speedUnit = wrap(c.speedUnit + d, 2); break;
            case POWER: c.powerUnit = wrap(c.powerUnit + d, 3); break;
            case TORQUE: c.torqueUnit = wrap(c.torqueUnit + d, 2); break;
            case PRESS: c.pressUnit = wrap(c.pressUnit + d, 2); break;
            case OIL_COLD: c.oilCold += 5 * d; break;
            case OIL_WARN: c.oilWarn += 5 * d; break;
            case OIL_HOT: c.oilHot += 5 * d; break;
            case COOL_COLD: c.coolantCold += 5 * d; break;
            case COOL_WARN: c.coolantWarn += d; break;
            case COOL_HOT: c.coolantHot += d; break;
            case COLD_RPM: c.coldRpm += 250 * d; break;
            case REDLINE: c.redline += 100 * d; break;
            case TYRE_LOW: c.tyreLow += d; break;
            case TYRE_HIGH: c.tyreHigh += d; break;
            case BANNER: c.banner = wrap(c.banner + d, 2); break;
            case MASS: c.mass += 25 * d; break;
            case AWD: c.awd = wrap(c.awd + d, 2); break;
            case GEAR: c.dynoGear = wrap(c.dynoGear + d, 3); break;
            case CRANK: c.crank = wrap(c.crank + d, 2); break;
            case LOSS: c.loss += d; break;
            case SPEED_CAL: c.speedCal += 5 * d; break;
            case LIGHT: c.light = wrap(c.light + d, 2); break;
            case FUEL_CAL: c.fuelCal += d; break;
            case GEAR_D: c.gearD = wrap(c.gearD + d, 2); break;
            case SMOOTH: c.smooth = wrap(c.smooth + d, 3); break;
            case HINTS: c.hints = wrap(c.hints + d, 3); break;
            case AUTOSTART: c.autostart = wrap(c.autostart + d, 2); break;
            case AUTO_DELAY: c.autoDelay += 5 * d; break;
            case FLIP_LAT: c.flipLat = wrap(c.flipLat + d, 2); break;
            case FLIP_LON: c.flipLon = wrap(c.flipLon + d, 2); break;
            case FLIP_STEER: c.flipSteer = wrap(c.flipSteer + d, 2); break;
            default: break;
        }
        c.clampAll();
    }

    private static String deg(Config c, int v) { return Math.round(c.temp(v)) + " " + c.tempName(); }

    private static String flip(int v) { return v == 1 ? "ODWRÓĆ" : "NORMALNIE"; }

    /** Opcje do wyboru wprost; null = wartosc liczbowa z minusem i plusem. */
    static String[] options(int id) {
        switch (id) {
            case THEME: return Renderer.THEME;
            case SPEED: return new String[] {"km/h", "mph"};
            case TEMP: return new String[] {"°C", "°F"};
            case POWER: return new String[] {"KM", "kW", "hp"};
            case TORQUE: return new String[] {"Nm", "lb-ft"};
            case PRESS: return new String[] {"bar", "psi"};
            case GEAR_D: return new String[] {"D", "D1-D7"};
            case SMOOTH: return new String[] {"WYŁ.", "PŁYNNA", "MAKS."};
            case HINTS: return new String[] {"WYŁ.", "3 RAZY", "ZAWSZE"};
            case BANNER:
            case LIGHT:
            case AUTOSTART: return new String[] {"WYŁ.", "WŁ."};
            case AWD: return new String[] {"RWD", "AWD"};
            case GEAR: return new String[] {"M3", "M4", "M3 i M4"};
            case CRANK: return new String[] {"KOŁA", "SILNIK"};
            case FLIP_LAT:
            case FLIP_LON:
            case FLIP_STEER: return new String[] {"NORMALNIE", "ODWRÓĆ"};
            default: return null;
        }
    }

    static void choose(int id, int index, Config c) {
        String[] o = options(id);
        for (int i = 0; i < o.length && !value(id, c).equals(o[index]); i++) change(id, 1, c);
    }

    /** Krotkie wyjasnienie pod nazwa. */
    static String hint(int id) {
        switch (id) {
            case OIL_COLD: return "instrukcja Q50: rozgrzany powyżej 70 °C";
            case OIL_WARN: return "pomarańczowy kafelek, bez alarmu";
            case OIL_HOT: return "ECU ogranicza moc ok. 138 °C (wg forów)";
            case COOL_COLD: return "termostat otwiera się przy 82 °C";
            case COOL_WARN: return "norma do ok. 105 °C";
            case COOL_HOT: return "czerwony alarm";
            case COLD_RPM: return "ostrzeżenie, gdy olej zimny";
            case REDLINE: return "początek czerwonego pola";
            case TYRE_LOW: return "norma 2.4 bar, fabryczny alarm 1.9";
            case TYRE_HIGH: return "ciepłe opony mają o ok. 0.3 więcej";
            case BANNER: return "duży napis i ramka na ekranie";
            case MASS: return "auto + kierowca + pasażer + bagaż";
            case AWD: return "opory toczenia z testów EPA";
            case GEAR: return "na nim robisz przejazd";
            case CRANK: return "koła: zmierzone, silnik: przeliczone";
            case LOSS: return "ile mocy ginie między silnikiem a kołami";
            case SPEED_CAL: return "GPS 100, ekran 102: ustaw -2 %";
            case AUTOSTART: return "po uruchomieniu radia w aucie";
            case AUTO_DELAY: return "od startu systemu";
            case UNINSTALL: return "albo: App Garage Settings > All Apps";
            case DIM: return "na noc";
            case LIGHT: return "mniej efektów, gdy ekran przycina";
            case GEAR_D: return "uczy się, gdy jedziesz w trybie M";
            case HINTS: return "okienko o innych ekranach";
            case SMOOTH: return "auto daje dane co ok. 0,6 s; MAKS. opóźnia";
            case CLEAR_GEARS: return "wystarczy chwila jazdy na M3 lub M4";
            case FUEL_CAL: return "komputer auta 10.0, ekran 9.5: ustaw +5 %";
            default: return "";
        }
    }

    /** Polozenie w zakresie 0..1 dla wartosci liczbowych. */
    static float fraction(int id, Config c) {
        switch (id) {
            case DIM: return c.dim / 60f;
            case OIL_COLD: return (c.oilCold - 40) / 55f;
            case OIL_WARN: return (c.oilWarn - 100) / 45f;
            case OIL_HOT: return (c.oilHot - 110) / 40f;
            case COOL_COLD: return (c.coolantCold - 50) / 35f;
            case COOL_WARN: return (c.coolantWarn - 95) / 25f;
            case COOL_HOT: return (c.coolantHot - 100) / 25f;
            case COLD_RPM: return (c.coldRpm - 2000) / 3000f;
            case REDLINE: return (c.redline - 6000) / 2000f;
            case TYRE_LOW: return (c.tyreLow - 15) / 10f;
            case TYRE_HIGH: return (c.tyreHigh - 26) / 14f;
            case MASS: return (c.mass - 1500) / 800f;
            case LOSS: return (c.loss - 8) / 17f;
            case SPEED_CAL: return (c.speedCal + 80) / 160f;
            case AUTO_DELAY: return (c.autoDelay - 10) / 110f;
            case FUEL_CAL: return (c.fuelCal + 30) / 60f;
            default: return 0f;
        }
    }

    private static int wrap(int v, int n) { return (v % n + n) % n; }
}
