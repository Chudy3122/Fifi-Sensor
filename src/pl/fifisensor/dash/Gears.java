package pl.fifisensor.dash;

/**
 * Prawdziwy bieg w D. Aplikacja uczy sie stosunku obrotow do predkosci w trybie M (bieg znany),
 * a w D dopasowuje do najblizszego. Jeden nauczony bieg wystarcza, reszta wynika z przelozen
 * skrzyni 7AT; kazdy kolejny poprawia dokladnosc. Przy poslizgu konwertera pokazuje samo D.
 */
final class Gears {
    /** Przelozenia skrzyni RE7R01A (ksztalt; skala zalezy od mostu i opon). */
    static final float[] RATIO = {4.783f, 3.102f, 1.984f, 1.371f, 1f, 0.870f, 0.775f};
    private static final int NEED = 6;        // probek, zeby bieg uznac za nauczony
    private static final float MATCH = 0.045f;

    /** Obroty na km/h dla kazdego biegu (0 = nie nauczony) i liczba probek. */
    final float[] k = new float[7];
    final int[] n = new int[7];
    boolean dirty;

    /** Probka z jazdy w M1-M7: tylko rowna jazda z dobrymi danymi. */
    void learn(int gearCode, float rpm, float kmh, float throttle) {
        int g = gearCode - 16;
        if (g < 0 || g > 6 || !(kmh > 15f) || !(rpm > 1000f) || !(throttle < 70f)) return;
        float r = rpm / kmh;
        if (n[g] >= NEED && Math.abs(r / k[g] - 1) > 0.08f) return;   // poslizg lub zmiana biegu
        k[g] = n[g] == 0 ? r : k[g] + (r - k[g]) / Math.min(n[g] + 1, 30);
        n[g]++;
        if (n[g] == NEED || n[g] % 30 == 0) dirty = true;
    }

    int learned() {
        int c = 0;
        for (int i = 0; i < 7; i++) if (n[i] >= NEED) c++;
        return c;
    }

    /** Oczekiwany stosunek dla biegu; NaN, gdy nic nie nauczono. */
    float expected(int g) {
        if (n[g] >= NEED) return k[g];
        double s = 0;
        int c = 0;
        for (int i = 0; i < 7; i++) {
            if (n[i] >= NEED) {
                s += k[i] / RATIO[i];
                c++;
            }
        }
        return c == 0 ? Float.NaN : (float) (s / c * RATIO[g]);
    }

    /** Bieg 1-7 dla jazdy w D albo 0, gdy nie wiadomo. */
    int match(float rpm, float kmh) {
        if (!(kmh > 8f) || !(rpm > 600f)) return 0;
        float r = rpm / kmh;
        int best = 0;
        float bestErr = 1;
        for (int g = 0; g < 7; g++) {
            float e = expected(g);
            if (!Frame.ok(e)) return 0;
            float err = Math.abs((float) Math.log(r / e));
            if (err < bestErr) {
                bestErr = err;
                best = g + 1;
            }
        }
        return bestErr < MATCH ? best : 0;
    }

    void clear() {
        for (int i = 0; i < 7; i++) {
            k[i] = 0;
            n[i] = 0;
        }
        dirty = true;
    }

    String save() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 7; i++) b.append(k[i]).append(',').append(n[i]).append(';');
        return b.toString();
    }

    void load(String s) {
        try {
            String[] p = s.split(";");
            if (p.length != 7) return;
            for (int i = 0; i < 7; i++) {
                String[] q = p[i].split(",");
                float kv = Float.parseFloat(q[0]);
                int nv = Integer.parseInt(q[1]);
                if (kv < 0 || kv > 1000 || nv < 0) return;
                k[i] = kv;
                n[i] = nv;
            }
        } catch (RuntimeException ignored) {
            // zly zapis: zostaje to, co bylo
        }
    }
}
