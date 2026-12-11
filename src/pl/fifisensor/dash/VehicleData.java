package pl.fifisensor.dash;

/**
 * Zbiera zdarzenia z czujnikow InTouch (typy 12-53) i przelicza je na wartosci dla VQ37VHR.
 * Bez zaleznosci od Androida, zeby dalo sie to testowac na PC.
 *
 * Odtwarzanie RPM z mocy/momentu: pomysl z Q50-Telemetry (MIT, rayrmzz).
 * Typ 13 (RPM) potrafi w V37 pokazywac 0, a typ 32 (moc) = RPM x typ 12 (moment).
 */
final class VehicleData {
    static final int FIRST = 12, LAST = 53;
    static final long STALE_MS = 3000L;       // starsze = "--"
    static final long PEAK_FRESH_MS = 1500L;  // tylko swieze wartosci podbijaja maksima
    static final long PAIR_MS = 50L;
    static final float MAX_RPM = 8192f;
    static final float PSI_TO_BAR = 0.0689476f;
    /**
     * Czujnik 19 na ml/min. Pierwsze zalozenie (1:1) dawalo w aucie ok. 1,5 raza wiecej niz komputer
     * pokladowy, wiec skala 2/3; reszte koryguje uzytkownik w ustawieniach.
     */
    static final float FLOW_SCALE = 2f / 3f;
    static final long SETTLE_MS = 1500L;
    private int gearCode = -1;
    private long gearAt;

    private final float[] value = new float[LAST + 1];
    private final long[] at = new long[LAST + 1];
    private final int[] count = new int[LAST + 1];
    private final String[] name = new String[LAST + 1];
    private final int[] emptyN = new int[LAST + 1];
    // surowe zdarzenia do INFO: wszystkie liczby, dokladnosc, znacznik czasu radia
    private final float[][] rawV = new float[LAST + 1][];
    private final int[] rawLen = new int[LAST + 1], rawAcc = new int[LAST + 1];
    private final long[] rawTs = new long[LAST + 1], rawDts = new long[LAST + 1];
    private final long[] firstAt = new long[LAST + 1], arriveAt = new long[LAST + 1];

    private float pairTorque;
    private long pairAt;
    private int pairStep;                     // 0 nic, 1 byl moment, 2 byl moment i RPM
    private float estRpm = Float.NaN;
    private long estAt;
    private final int[] width = new int[LAST + 1];
    private final float[] min = new float[LAST + 1], max = new float[LAST + 1];
    private final float[] extra = new float[LAST + 1];   // druga liczba czujnika
    private float speedK = 1f;
    private final Perf perf = new Perf();
    private final Trip trip = new Trip();
    final Gears gears = new Gears();
    private float fuelK = 1f;
    private int massKg = 1800;
    private final float[] gEnv = new float[Frame.SECT];
    private final float[] trX = new float[Frame.TRAIL], trY = new float[Frame.TRAIL];
    private int trN;
    private long packAt, gapSum, gapMax;
    private int gapN;
    private long trAt;
    private float rpmPeak, powerPeak, torquePeak, gPeak;

    synchronized void setName(int type, String n) { if (valid(type)) name[type] = n; }

    synchronized void record(int type, float v, long now) {
        if (!valid(type)) return;
        count[type]++;
        if (Float.isNaN(v) || Float.isInfinite(v)) {
            // radio potrafi slac puste odczyty, gdy jego polaczenie z autem stoi: to nie sa dane
            empty++;
            emptyN[type]++;
            lastEmpty = now;
            if (type == 12) pairStep = 0;
            return;
        }
        lastEvent = now;
        if (type == 17) v *= speedK;          // korekta predkosci z ustawien
        if (at[type] == 0 || v < min[type]) min[type] = v;
        if (at[type] == 0 || v > max[type]) max[type] = v;
        value[type] = v;
        at[type] = now;
        if (type == 12) {
            pairTorque = v;
            pairAt = now;
            pairStep = 1;
        } else if (type == 13) {
            pairStep = pairStep == 1 ? 2 : 0;
        } else if (type == 32) {
            if (packAt > 0 && now > packAt && now - packAt < 10000L) {
                gapSum += now - packAt;
                gapN++;
                gapMax = Math.max(gapMax, now - packAt);
            }
            packAt = now;
            float r13 = now - at[13] <= PAIR_MS && value[13] > 0f ? value[13] : Float.NaN;
            float pr = Float.NaN;
            if (pairStep == 2 && now - pairAt <= PAIR_MS && Math.abs(pairTorque) >= 1f) {
                float r = v / pairTorque;
                if (r >= 0f && r <= MAX_RPM) {
                    estRpm = r;
                    pr = r;
                    estAt = now;
                }
            }
            pairStep = 0;
            if (!Frame.ok(pr)) pr = r13;
            // koniec paczki z auta: wszystkie wartosci pochodza z jednej chwili
            float kmh = now - at[17] <= 100L ? value[17] : Float.NaN;
            trip.onPacket(now, kmh, now - at[19] <= 100L ? value[19] * FLOW_SCALE * fuelK : Float.NaN);
            int code = Math.round(get(22, now));
            if (code != gearCode) {
                gearCode = code;
                gearAt = now;
            }
            // po zmianie biegu skrzynia jeszcze przelacza: takie probki psuja nauke
            if (Frame.ok(pr) && now - gearAt >= SETTLE_MS) gears.learn(code, pr, kmh, get(23, now));
            if (now - at[17] <= 100L) {
                perf.onSample(now, value[17], get(23, now), pr, now - at[12] <= PAIR_MS ? value[12] : Float.NaN,
                        Math.round(get(22, now)), get(15, now), get(20, now), massKg);
            }
        }
    }

    synchronized void setConfig(Config c) {
        massKg = c.mass;
        speedK = 1f + c.speedCal / 1000f;
        perf.awd = c.awd == 1;
        perf.gearSel = c.dynoGear;
        perf.redline = c.redline;
        fuelK = 1f + c.fuelCal / 100f;
    }

    synchronized void resetTrip(long now) { trip.reset(now); }

    synchronized String saveGears() {
        gears.dirty = false;
        return gears.save();
    }

    synchronized boolean gearsDirty() { return gears.dirty; }

    synchronized void loadGears(String s) { gears.load(s); }

    synchronized void clearGears() { gears.clear(); }

    synchronized void armTest(int test, long now) { perf.armTest(test, now); }

    synchronized void armDyno(long now) { perf.armDyno(now); }

    synchronized void disarm() { perf.disarm(); }

    synchronized void copyPerf(Perf p) { perf.copyTo(p); }

    synchronized String savePerf() { return perf.save(); }

    synchronized void loadPerf(String s) { perf.load(s); }

    synchronized void clearCurve() { perf.clearCurve(); }

    synchronized void clearTimes() { perf.clearTimes(); }

    /** Surowe zdarzenie tylko do podgladu w INFO. */
    synchronized void raw(int type, float[] v, int acc, long ts, long now) {
        if (!valid(type) || v == null) return;
        if (rawV[type] == null) rawV[type] = new float[3];
        for (int i = 0; i < 3; i++) rawV[type][i] = i < v.length ? v[i] : 0f;
        rawLen[type] = v.length;
        rawAcc[type] = acc;
        if (rawTs[type] != 0 && ts != 0) rawDts[type] = ts - rawTs[type];
        rawTs[type] = ts;
        if (firstAt[type] == 0) firstAt[type] = now;
        arriveAt[type] = now;
    }

    /** Czujniki na zywo: dobre/puste, tempo, wiek, surowe liczby, dokladnosc, odstep wg zegara radia. */
    synchronized void table(java.util.List<String> out, long now) {
        out.add("  nr nazwa  dobre/puste  zdarzeń/s  ostatnie  [surowe] dokł. odstęp radia");
        for (int t = FIRST; t <= LAST; t++) {
            if (!exists(t)) continue;
            String n = name[t] == null ? "?" : name[t];
            if (n.startsWith("VS_ID_")) n = n.substring(6);
            if (n.length() > 22) n = n.substring(0, 22);
            StringBuilder b = new StringBuilder("  ").append(t).append(' ').append(n).append("  ")
                    .append(count[t] - emptyN[t]).append('/').append(emptyN[t]);
            long span = arriveAt[t] - firstAt[t];
            b.append("  ").append(span > 0 ? Math.round(count[t] * 10000.0 / span) / 10.0 + "/s" : "-")
                    .append("  ").append(arriveAt[t] == 0 ? "nigdy" : (now - arriveAt[t]) / 1000 + "s");
            if (rawV[t] != null) {
                b.append("  [");
                for (int i = 0; i < Math.min(3, rawLen[t]); i++) b.append(i > 0 ? " " : "").append(raw(rawV[t][i]));
                b.append("] a").append(rawAcc[t]).append(' ').append(rawDts[t] / 1000000).append("ms");
            }
            out.add(b.toString());
        }
    }

    /** Spalanie: surowe czujniki auta obok wyliczen aplikacji (do kalibracji). */
    synchronized String fuelInfo(long now) {
        return "Spalanie: surowe 19=" + rawOf(19, now) + " 29=" + rawOf(29, now) + " 30=" + rawOf(30, now)
                + " 31=" + rawOf(31, now) + "; trasa " + Math.round(trip.km() * 10) / 10f + " km, "
                + Math.round(trip.liters() * 100) / 100f + " l, średnio "
                + (Frame.ok(trip.average()) ? Math.round(trip.average() * 10) / 10f + "" : "-") + " l/100; skala "
                + Math.round(FLOW_SCALE * fuelK * 1000) / 1000f + " (2/3 x korekta)";
    }

    /** Nauczone biegi: obr./km/h i liczba probek. */
    synchronized String gearInfo() {
        StringBuilder b = new StringBuilder("Biegi (obr. na km/h / próbek): ");
        for (int g = 0; g < 7; g++) {
            b.append(g + 1).append(':').append(gears.n[g] == 0 ? "-" : String.valueOf(Math.round(gears.k[g] * 10) / 10f))
                    .append('/').append(gears.n[g]).append("  ");
        }
        float e = gears.expected(4);
        return b.append("skala 1:1 ").append(Frame.ok(e) ? String.valueOf(Math.round(e * 10) / 10f) : "-").toString();
    }

    private String rawOf(int t, long now) { return at[t] == 0 ? "-" : raw(value[t]) + (now - at[t] > STALE_MS ? "(stare)" : ""); }

    /** Ile liczb niesie czujnik; wiecej niz 1 moze kryc dodatkowe dane. */
    synchronized void setExtra(int type, int w, float second) {
        if (!valid(type)) return;
        width[type] = w;
        extra[type] = second;
    }

    synchronized void resetMinMax() {
        for (int t = FIRST; t <= LAST; t++) min[t] = max[t] = value[t];
    }

    synchronized long packetAt() { return packAt; }

    /** Sredni odstep paczek, ms. */
    synchronized long period() { return gapN == 0 ? 600 : Math.max(200, Math.min(1200, gapSum / gapN)); }

    /** Jak czesto auto naprawde podaje dane. */
    private long lastEvent, linkSince, lastEmpty;
    private int reconnects, sensorsOk, sensorsAll, empty;
    private String linkNote = "";

    /** Kiedy przyszla prawdziwa wartosc z auta (0 = jeszcze nigdy); puste odczyty sie nie licza. */
    synchronized long lastEvent() { return lastEvent; }

    /**
     * Kiedy przyszla prawdziwa predkosc albo moc (0 = nigdy). Po tym straznik poznaje, ze polaczenie z autem dziala:
     * pojedyncze czujniki (np. opony) potrafia dzialac, gdy reszta stoi.
     */
    synchronized long coreAt() { return Math.max(at[17], at[32]); }

    /** Wynik podlaczenia czujnikow. */
    synchronized void linked(int ok, int all, long now, boolean again, boolean newSeries) {
        sensorsOk = ok;
        sensorsAll = all;
        if (again) reconnects++;
        if (linkSince == 0 || newSeries) linkSince = now;  // seria prob liczy sie od pierwszej
    }

    synchronized void linkNote(String s) { linkNote = s; }

    synchronized String link(long now) {
        return "Czujniki: podłączono " + sensorsOk + " z " + sensorsAll + ", ponownych podłączeń " + reconnects
                + ", ostatnie dane " + (lastEvent == 0 ? "nigdy" : (now - lastEvent) / 1000 + " s temu")
                + ", prędkość " + ago(at[17], now) + ", moc " + ago(at[32], now)
                + (empty > 0 ? ", puste odczyty " + empty + " (ostatni " + (now - lastEmpty) / 1000 + " s temu)" : "")
                + (linkNote.length() > 0 ? ", " + linkNote : "");
    }

    private static String ago(long t, long now) { return t == 0 ? "nigdy" : (now - t) / 1000 + " s temu"; }

    synchronized String rate() {
        return gapN == 0 ? "Dane z auta: brak paczek" : "Dane z auta: średnio co " + gapSum / gapN + " ms, najdłużej " + gapMax
                + " ms, paczek " + gapN;
    }

    synchronized int sensorCount() {
        int n = 0;
        for (int t = FIRST; t <= LAST; t++) if (exists(t)) n++;
        return n;
    }

    private boolean exists(int t) { return name[t] != null || count[t] > 0; }

    synchronized void resetPeaks() {
        rpmPeak = powerPeak = torquePeak = gPeak = 0f;
        for (int i = 0; i < gEnv.length; i++) gEnv[i] = 0f;
    }

    /** Zapomina pare moment/moc, np. po pauzie aplikacji. */
    synchronized void resetPairing() {
        pairStep = 0;
        packAt = 0;
        perf.disarm();
    }

    synchronized void fill(Frame f, Config c, long now) {
        f.speed = get(17, now);
        f.torque = get(12, now);
        float rawPower = get(32, now);
        f.powerKw = rawPower * 1.0472e-4f;    // Nm*obr/min -> kW (2*pi/60/1000)
        f.coolant = temp(get(14, now));
        f.oil = temp(get(15, now));
        f.gLat = get(20, now) * (c.flipLat == 1 ? -1f : 1f);
        f.gLon = get(21, now) * (c.flipLon == 1 ? -1f : 1f);
        f.throttle = pct(get(23, now));
        f.brake = pct(get(24, now));
        f.steer = get(25, now) * (c.flipSteer == 1 ? -1f : 1f);            // stopnie, prawo = plus
        float range = get(18, now);
        f.range = range >= 1f && range <= 1500f ? range : Float.NaN;
        int[] order = {37, 36, 39, 38};       // FL FR RL RR
        for (int i = 0; i < 4; i++) {
            float psi = get(order[i], now);
            f.tyre[i] = psi >= 1f ? psi * PSI_TO_BAR : Float.NaN;  // 0 = czujnik jeszcze nie nadal
        }
        f.gear = gear(get(22, now));

        float raw = get(13, now);
        boolean estLive = estAt > 0 && now - estAt <= STALE_MS;
        boolean moving = f.speed > 2f || (Frame.ok(rawPower) && rawPower != 0f);
        f.rpmEstimated = false;
        if (raw > 0f && raw <= MAX_RPM) {
            f.rpm = raw;
        } else if (estLive && moving) {
            f.rpm = estRpm;
            f.rpmEstimated = true;
        } else if (raw == 0f && !moving) {
            f.rpm = 0f;
        } else {
            f.rpm = Float.NaN;                // jedziemy, a RPM nieznane: nie udawaj zera
        }

        long rpmTime = f.rpmEstimated ? estAt : at[13];
        if (c.gearD == 1 && f.gear.equals("D")) {
            int g = gears.match(f.rpm, f.speed);
            if (g > 0) f.gear = "D" + g;
        }
        f.gearsLearned = gears.learned();
        boolean live = trip.last > 0 && now - trip.last <= STALE_MS;
        f.lph = live ? trip.litersPerHour() : Float.NaN;
        f.instL100 = live ? trip.instant() : Float.NaN;
        f.avgL100 = trip.average();
        f.avgKmh = trip.avgKmh();
        f.tripKm = trip.km();
        f.tripL = trip.liters();
        f.maxKmh = trip.maxKmh;
        f.tripMs = trip.last - trip.start;
        if (f.rpm > rpmPeak && now - rpmTime <= PEAK_FRESH_MS) rpmPeak = f.rpm;
        if (f.powerKw > powerPeak && fresh(32, now)) powerPeak = f.powerKw;
        if (f.torque > torquePeak && fresh(12, now)) torquePeak = f.torque;
        float g = (float) Math.sqrt(f.gLat * f.gLat + f.gLon * f.gLon);
        if (g > gPeak && fresh(20, now) && fresh(21, now)) gPeak = g;
        trackG(f, g, now);
        f.rpmPeak = rpmPeak;
        f.powerPeak = powerPeak;
        f.torquePeak = torquePeak;
        f.gPeak = gPeak;

        f.oilIsCold = f.oil < c.oilCold;      // NaN -> false
        f.oilIsHot = f.oil >= c.oilHot;
        f.oilIsWarm = !f.oilIsHot && f.oil >= c.oilWarn;
        f.coolantIsCold = f.coolant < c.coolantCold;
        f.coolantIsHot = f.coolant >= c.coolantHot;
        f.coolantIsWarm = !f.coolantIsHot && f.coolant >= c.coolantWarn;
        f.coldOverRev = f.oilIsCold && f.rpm > c.coldRpm;
        f.anyData = false;
        // przez pierwsze 20 s od podlaczenia brak danych to jeszcze laczenie, nie awaria
        f.linking = lastEvent == 0 || now - lastEvent > STALE_MS ? linkSince > 0 && now - linkSince < 20000L : false;
        for (int t = FIRST; t <= LAST; t++) {
            if (at[t] > 0 && now - at[t] <= STALE_MS) f.anyData = true;
        }
    }

    /** Obwiednia i slad przeciazen; tylko z nowych probek. */
    private void trackG(Frame f, float g, long now) {
        if (g == g && fresh(20, now) && fresh(21, now) && at[21] != trAt) {
            trAt = at[21];
            int s = (int) Math.round(Math.atan2(f.gLon, f.gLat) / (2 * Math.PI) * Frame.SECT);
            s = ((s % Frame.SECT) + Frame.SECT) % Frame.SECT;
            if (g > gEnv[s]) gEnv[s] = g;
            if (trN == Frame.TRAIL) {
                System.arraycopy(trX, 1, trX, 0, trN - 1);
                System.arraycopy(trY, 1, trY, 0, trN - 1);
                trN--;
            }
            trX[trN] = f.gLat;
            trY[trN++] = f.gLon;
        }
        if (!(g == g)) trN = 0;
        System.arraycopy(gEnv, 0, f.gEnv, 0, gEnv.length);
        System.arraycopy(trX, 0, f.trailX, 0, trN);
        System.arraycopy(trY, 0, f.trailY, 0, trN);
        f.trailN = trN;
    }

    /** Kolumny i-tego dostepnego czujnika: nr, nazwa, wartosc, min, maks, liczba probek, uwagi. */
    synchronized String[] sensor(int index, long now) {
        for (int t = FIRST; t <= LAST; t++) {
            if (!exists(t) || index-- > 0) continue;
            String n = name[t] == null ? "?" : name[t];
            if (n.startsWith("VS_ID_")) n = n.substring(6);
            if (n.length() > 25) n = n.substring(0, 25);
            boolean has = at[t] > 0;
            String note = !has ? (emptyN[t] > 0 ? "puste " + emptyN[t] : "brak danych") : now - at[t] > STALE_MS ? "stare"
                    : width[t] > 1 ? "x" + width[t] + ": " + raw(extra[t]) : "";
            return new String[] {String.valueOf(t), n, has ? raw(value[t]) : "-", has ? raw(min[t]) : "-",
                has ? raw(max[t]) : "-", String.valueOf(count[t]), note};
        }
        return null;
    }

    private static String raw(float v) {
        if (Math.abs(v) >= 100000f) return String.valueOf(Math.round(v));
        float r = Math.round(v * 100f) / 100f;
        return r == Math.round(r) ? String.valueOf(Math.round(r)) : String.valueOf(r);
    }

    private boolean fresh(int t, long now) { return at[t] > 0 && now - at[t] <= PEAK_FRESH_MS; }

    private float get(int t, long now) {
        return at[t] > 0 && now - at[t] <= STALE_MS ? value[t] : Float.NaN;
    }

    private static boolean valid(int t) { return t >= FIRST && t <= LAST; }

    private static float temp(float v) { return v > -45f && v < 200f ? v : Float.NaN; }

    private static float pct(float v) { return v < 0f ? 0f : v > 100f ? 100f : v; }

    static String gear(float v) {
        if (Float.isNaN(v)) return "--";
        int g = Math.round(v);
        if (g >= 1 && g <= 4) return "PRND".substring(g - 1, g);
        if (g >= 16 && g <= 22) return "M" + (g - 15);
        return "?" + g;
    }
}
