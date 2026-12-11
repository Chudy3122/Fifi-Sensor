package pl.fifisensor.dash;

import android.graphics.Canvas;

/** Ekrany i dotyk, wspolne dla InTouch i symulatora na PC. */
final class Ui {
    /** Rzeczy zalezne od platformy. */
    interface Host {
        void saveConfig(String s);

        /** Wyniki zapisywane od razu, bo auto moze odciac zasilanie bez ostrzezenia. */
        void savePerf();

        /** Uruchamia test w tle; wyniki zbiera systemInfo(). */
        void startProbe();

        String[] systemInfo();

        /** Prosty zapis tekstu (nauczone biegi). */
        void saveText(String key, String value);

        String loadText(String key);

        /** Otwiera systemowe odinstalowanie; zwraca komunikat. */
        String uninstall();
    }

    static final int DASH = 0, TIMES = 1, SET = 2, DYNO = 3, TRIP = 4;
    static final long PERIOD_MS = 250L;
    private static final long CONFIRM_MS = 4000L;

    final VehicleData data;
    final Config config = new Config();
    final Frame frame = new Frame();
    final Perf perf = new Perf();
    final Renderer renderer;
    private final Host host;

    int screen = DASH, tab, sensorPage;
    /** Wybrany test czasu; pokazywany przejazd hamowni (-1 = srednia). */
    int test, runIndex;
    private int back = DASH, lastRuns;
    private Perf.Run average;
    private boolean doneSeen;
    /** Podpowiedz o innych ekranach: przy pierwszych 3 uruchomieniach. */
    boolean hint;
    private int lastState;
    private final Anim rpm = new Anim();
    private long lastPack;
    private int confirmId = -1;
    private long confirmAt;
    private String toast;
    private long toastAt;

    Ui(VehicleData data, Renderer renderer, Host host, String savedConfig, String savedPerf) {
        this.data = data;
        this.renderer = renderer;
        this.host = host;
        config.load(savedConfig);
        renderer.setStyle(config);
        data.setConfig(config);
        data.loadPerf(savedPerf);
        data.loadGears(host.loadText("gears"));
        int shown = 0;
        try {
            shown = Integer.parseInt(host.loadText("hints"));
        } catch (NumberFormatException ignored) {
            // pierwsze uruchomienie
        }
        hint = config.hints == 2 || config.hints == 1 && shown < 3;
        if (hint) host.saveText("hints", String.valueOf(shown + 1));
        data.copyPerf(perf);
        syncRuns();
    }

    /** Pelne odswiezenie danych (4x/s). */
    void refresh(long now) {
        data.fill(frame, config, now);
        poll(now);
        if (screen == SET && !parked()) {
            screen = DASH;
            say("Ustawienia tylko na postoju", now);
        }
        data.copyPerf(perf);
        syncRuns();
        if (perf.state == Perf.DONE && lastState != Perf.DONE) host.savePerf();
        if (data.gearsDirty()) host.saveText("gears", data.saveGears());
        config.gearsLearned = frame.gearsLearned;
        lastState = perf.state;
        if (confirmId >= 0 && now - confirmAt > CONFIRM_MS) confirmId = -1;
        if (toast != null && now - toastAt > 3500L) toast = null;
    }

    /** Wartosc posrednia miedzy dwiema liczbami w czasie. */
    static final class Anim {
        float from = Float.NaN, to = Float.NaN;
        long t0, dur;
        boolean linear;

        float at(long now) {
            if (!Frame.ok(to)) return Float.NaN;
            if (!Frame.ok(from) || dur <= 0) return to;
            float k = Math.max(0f, Math.min(1f, (now - t0) / (float) dur));
            if (!linear) k = 1 - (1 - k) * (1 - k);
            return from + (to - from) * k;
        }

        void go(float v, long now, long duration, boolean lin) {
            from = at(now);
            to = v;
            t0 = now;
            dur = duration;
            linear = lin;
        }
    }

    /** Wolane czesto: nowa paczka z auta uruchamia animacje do nowej wartosci. */
    void poll(long now) {
        long p = data.packetAt();
        if (p == lastPack) return;
        lastPack = p;
        data.fill(frame, config, now);
        long dur = config.smooth == 0 ? 0 : config.smooth == 1 ? 320 : data.period();
        rpm.go(Frame.ok(frame.rpm) ? frame.rpm : 0f, now, dur, config.smooth == 2);
    }

    float shown(long now) {
        if (config.smooth == 0) return Frame.ok(frame.rpm) ? frame.rpm : 0f;
        float v = rpm.at(now);
        return Frame.ok(v) ? v : 0f;
    }

    /** Animacja trwa: warto przerysowac obrotomierz. */
    boolean animating(long now) { return config.smooth > 0 && now - rpm.t0 < rpm.dur + 60; }

    /** Postoj albo w ogole brak danych z auta. */
    boolean parked() { return Frame.ok(frame.speed) ? frame.speed < 3f : !frame.anyData; }

    int staticKind() {
        return screen == TIMES ? Renderer.S_TIMES : screen == DYNO ? Renderer.S_DYNO : screen == TRIP ? Renderer.S_TRIP
                : screen == SET ? Renderer.S_SET : Renderer.S_DASH;
    }

    /** Nowy przejazd pokazuje sie od razu. */
    private void syncRuns() {
        int n = perf.runs.size();
        if (n != lastRuns || perf.state == Perf.DONE && perf.dyno && !doneSeen) runIndex = n - 1;
        doneSeen = perf.dyno && perf.state == Perf.DONE;
        if (n != lastRuns || doneSeen) average = perf.average();
        lastRuns = n;
        if (runIndex >= n) runIndex = n - 1;
        if (n == 0) runIndex = 0;
    }

    Perf.Run shownRun() {
        if (perf.runs.isEmpty()) return null;
        return runIndex < 0 ? average : perf.runs.get(runIndex);
    }

    /** Poprzedni przejazd do porownania. */
    Perf.Run referenceRun() { return runIndex > 0 && runIndex < perf.runs.size() ? perf.runs.get(runIndex - 1) : null; }

    void draw(Canvas c, long now) { draw(c, now, false); }

    /** bladeOnly: rysowany jest tylko pasek obrotow. */
    void draw(Canvas c, long now, boolean bladeOnly) {
        if (screen == SET) renderer.drawSettings(c, this, now);
        else if (screen == TIMES) renderer.perfView.drawTimes(c, this, now);
        else if (screen == DYNO) renderer.perfView.drawDyno(c, this, now);
        else if (screen == TRIP) renderer.perfView.drawTrip(c, this, now);
        else renderer.drawLive(c, frame, config, shown(now), now, bladeOnly);
        if (hint && screen == DASH && !bladeOnly) renderer.drawHint(c);
        if (toast != null) renderer.drawToast(c, toast);
        renderer.drawDim(c, config.dim);
    }

    String[] info() { return host.systemInfo(); }

    void showInfo() { host.startProbe(); }

    boolean confirming(int id) { return confirmId == id; }

    /** dx: o ile palec przesunal sie w poziomie; held: przytrzymanie. Zwraca true, gdy tlo sie zmienilo. */
    boolean touch(float x, float y, float dx, boolean held, long now) {
        boolean restyle = false;
        if (screen == SET) {
            restyle = touchSettings(x, y, now);
        } else if (hint) {
            hint = false;                      // pierwsze dotkniecie zamyka podpowiedz
        } else if (Math.abs(dx) > 70f) {
            int[] order = {DASH, TRIP, TIMES, DYNO};
            int i = screen == DASH ? 0 : screen == TRIP ? 1 : screen == TIMES ? 2 : 3;
            go(order[(i + (dx < 0 ? 1 : 3)) % 4]);
        } else if (Renderer.hitGear(x, y)) {
            openSettings(0, now);
        } else if (screen == TIMES || screen == DYNO || screen == TRIP) {
            touchPerf(x, y, now, held);
        } else if (screen == DASH) {
            int h = Renderer.hit(x, y);
            if (h == Renderer.HIT_RING && held) {
                data.resetPeaks();
                say("Maksima skasowane", now);
            } else if (h == Renderer.HIT_OIL) {
                openSettings(Settings.TAB_TEMP, now);
            } else if (h == Renderer.HIT_STATUS) {
                openSettings(Settings.TAB_SENSORS, now);
            } else if (h == Renderer.HIT_TRIP) {
                go(TRIP);
            } else if (h == Renderer.HIT_TIMES) {
                go(TIMES);
            } else if (h == Renderer.HIT_DYNO) {
                go(DYNO);
            }
        }
        refresh(now);
        return restyle;
    }

    /** Zmiana ekranu; niedokonczone czekanie na pomiar jest wylaczane, trwajacy pomiar biegnie dalej. */
    private void go(int s) {
        if (s != screen) leave();
        screen = s;
    }

    private void leave() {
        if (perf.state == Perf.WAIT || perf.state == Perf.READY) data.disarm();
    }

    private void touchPerf(float x, float y, long now, boolean held) {
        int t = PerfView.hitTab(x, y);
        if (t >= 0) {
            go(t == 0 ? DASH : t == 1 ? TRIP : t == 2 ? TIMES : DYNO);
            return;
        }
        if (screen == TRIP) {
            if (held) {
                data.resetTrip(now);
                say("Nowa trasa", now);
            }
            return;
        }
        int h = screen == TIMES ? PerfView.hitTimes(x, y) : PerfView.hitDyno(x, y);
        if (h == PerfView.START) {
            boolean mine = perf.dyno == (screen == DYNO) && (perf.dyno || perf.test == test);
            if (mine && perf.active()) data.disarm();
            else if (screen == DYNO) data.armDyno(now);
            else data.armTest(test, now);
        } else if (screen == TIMES && h >= 0) {
            if (h != test) leave();            // zmiana testu wylacza czekanie na poprzedni
            test = h;
        } else if (screen == DYNO && (h == PerfView.PREV || h == PerfView.NEXT)) {
            int n = perf.runs.size(), lo = n >= 2 ? -1 : 0;
            if (n > 0) {
                runIndex += h == PerfView.NEXT ? 1 : -1;
                if (runIndex >= n) runIndex = lo;
                else if (runIndex < lo) runIndex = n - 1;
            }
        }
    }

    private void openSettings(int t, long now) {
        if (!parked()) {
            say("Ustawienia tylko na postoju", now);
            return;
        }
        if (screen != SET) back = screen;
        leave();
        screen = SET;
        tab = t;
        sensorPage = 0;
        confirmId = -1;
        showInfo();
    }

    private boolean touchSettings(float x, float y, long now) {
        if (x < 190) {
            int t = Renderer.hitTab(y);
            if (t == Settings.TABS.length) screen = back;
            else if (t >= 0) {
                tab = t;
                sensorPage = 0;
            }
            confirmId = -1;
            return false;
        }
        if (tab == Settings.TAB_SENSORS) {
            int b = Renderer.hitSensorButton(x, y);
            int pages = Math.max(1, (data.sensorCount() + Renderer.SENSOR_ROWS - 1) / Renderer.SENSOR_ROWS);
            if (b == 0) sensorPage = Math.max(0, sensorPage - 1);
            else if (b == 1) sensorPage = Math.min(pages - 1, sensorPage + 1);
            else if (b == 2) data.resetMinMax();
            return false;
        }
        if (tab == Settings.TAB_INFO) {
            int b = Renderer.hitSensorButton(x, y), pages = Renderer.infoPages(info().length);
            if (b == 0) sensorPage = Math.max(0, sensorPage - 1);
            else if (b == 1) sensorPage = Math.min(pages - 1, sensorPage + 1);
            else if (b == 2) sensorPage = Renderer.nextSection(info(), sensorPage);
            return false;
        }
        int row = Renderer.hitRow(y), side = Renderer.hitSide(x);
        int[] items = Settings.ITEMS[tab];
        if (row < 0 || row >= items.length || side == 0) return false;
        int id = items[row];
        String[] options = Settings.options(id);
        if (Settings.isAction(id)) {
            if (confirmId != id) {             // drugie dotkniecie potwierdza
                confirmId = id;
                confirmAt = now;
                return false;
            }
            confirmId = -1;
            if (id == Settings.CLEAR_CURVE) data.clearCurve();
            else if (id == Settings.CLEAR_TIMES) data.clearTimes();
            else if (id == Settings.CLEAR_PEAKS) data.resetPeaks();
            else if (id == Settings.DEFAULTS) config.reset();
            if (id == Settings.CLEAR_CURVE || id == Settings.CLEAR_TIMES) host.savePerf();
            if (id == Settings.CLEAR_GEARS) data.clearGears();
            say(id == Settings.UNINSTALL ? host.uninstall() : "Gotowe", now);
            if (id != Settings.DEFAULTS) return false;
        } else {
            confirmId = -1;
            if (options != null) {
                int i = Renderer.hitOption(x, options.length);
                if (i < 0) return false;
                Settings.choose(id, i, config);
            } else {
                if (side == 2) return false;   // miedzy przyciskami
                Settings.change(id, side, config);
            }
        }
        data.setConfig(config);
        host.saveConfig(config.save());
        return renderer.setStyle(config);
    }

    private void say(String s, long now) {
        toast = s;
        toastAt = now;
    }
}
