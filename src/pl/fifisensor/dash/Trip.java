package pl.fifisensor.dash;

/**
 * Trasa od odpalenia do zgaszenia: dystans, czas i paliwo. Nowa trasa zaczyna sie po przerwie w danych
 * dluzszej niz 2 minuty (zgaszone auto) albo po uruchomieniu aplikacji. Bez zaleznosci od Androida.
 *
 * Czujnik 19 FUEL_CONSUMPTION_FINE to przeplyw paliwa w ml/min (Q50 2014 3.7: postoj ok. 41,
 * pelny gaz ok. 1760, czyli 2,4 i 106 l/h; fizyka silnika daje ok. 99 l/h przy pelnej mocy).
 */
final class Trip {
    static final long NEW_TRIP_MS = 120000L;
    private static final long MAX_STEP_MS = 2000L;

    long start, last, movingMs;
    double meters, ml;
    float maxKmh, flow = Float.NaN, speed = Float.NaN;

    /** Jedna paczka z auta; flowMlMin juz z korekta uzytkownika. NaN = brak. */
    void onPacket(long now, float kmh, float flowMlMin) {
        if (last == 0 || now <= last || now - last > NEW_TRIP_MS) reset(now);
        long dt = now - last;
        if (dt > 0 && dt <= MAX_STEP_MS) {
            if (Frame.ok(kmh) && Frame.ok(speed)) meters += (speed + kmh) / 2 / 3.6 * dt / 1000.0;
            if (Frame.ok(flowMlMin) && Frame.ok(flow)) ml += (flow + flowMlMin) / 2 * dt / 60000.0;
            if (kmh > 2f) movingMs += dt;
        }
        if (kmh > maxKmh) maxKmh = kmh;
        speed = kmh;
        flow = flowMlMin;
        last = now;
    }

    void reset(long now) {
        start = last = now;
        movingMs = 0;
        meters = ml = 0;
        maxKmh = 0;
        flow = speed = Float.NaN;
    }

    /** l/h teraz. */
    float litersPerHour() { return flow >= 0 ? flow * 0.06f : Float.NaN; }

    /** l/100 km teraz; przy predkosci ponizej 5 km/h nie ma sensu. */
    float instant() { return speed >= 5f && flow >= 0 ? litersPerHour() / speed * 100f : Float.NaN; }

    /** Srednia od odpalenia, gdy przejechano co najmniej 300 m. */
    float average() { return meters >= 300 ? (float) (ml / 1000.0 / (meters / 100000.0)) : Float.NaN; }

    float km() { return (float) (meters / 1000.0); }

    float liters() { return (float) (ml / 1000.0); }

    /** Srednia predkosc w ruchu. */
    float avgKmh() { return movingMs >= 10000 ? (float) (meters / 1000.0 / (movingMs / 3600000.0)) : Float.NaN; }
}
