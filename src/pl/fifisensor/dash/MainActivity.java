package pl.fifisensor.dash;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;
import android.view.WindowManager;

import java.util.List;

/** Tylko odczyt: subskrybuje czujniki auta udostepniane przez InTouch i pokazuje je na ekranie. */
public class MainActivity extends Activity implements SensorEventListener {
    static final long REFRESH_MS = Ui.PERIOD_MS;      // tempo sprawdzone przez innych na InTouch
    static final long FRAME_MS = 50L;       // animacja do 20 klatek/s
    private static final int SENSOR_US = 200000;

    private final VehicleData data = new VehicleData();
    private final Handler ui = new Handler();
    private HandlerThread thread;
    private Handler sensorHandler;
    private SensorManager sm;
    private DashView view;
    private int step;
    static String otherSensors = "";
    /** Aplikacja byla juz otwarta od startu procesu. */
    static boolean opened;

    private final Runnable startedWell = new Runnable() {
        @Override
        public void run() { view.clearBadStarts(); }
    };

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            view.tick();
            ui.postDelayed(this, FRAME_MS);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        opened = true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        view = new DashView(this, data);
        setContentView(view);
        thread = new HandlerThread("FifiSensors");
        thread.start();
        sensorHandler = new Handler(thread.getLooper());
        sm = (SensorManager) getSystemService(SENSOR_SERVICE);
        LinkLog.init(getSharedPreferences("config", MODE_PRIVATE));
        LinkLog.add(processFresh ? "start aplikacji (nowy proces)" : "start aplikacji (ten sam proces)");
        processFresh = false;
    }

    private static boolean processFresh = true;
    /** Stan danych widziany przez straznika: 0 jeszcze nie bylo, 1 sa, 2 zniknely. */
    private int linkState;
    private long lostAt;

    /** Po tylu ms bez danych aplikacja podlacza czujniki od nowa. */
    static final long WATCHDOG_MS = 4000L;
    /** Gdy ponowne podlaczenia nie pomagaja, aplikacja uruchamia sie od nowa (nowe polaczenie z systemem czujnikow). */
    static final int RESTART_AFTER = 4;
    static final long RESTART_GAP_MS = 10 * 60000L;

    private boolean restartAllowed(long now) {
        long at = getSharedPreferences("config", MODE_PRIVATE).getLong("restartAt", 0);
        return at == 0 || at > now || now - at > RESTART_GAP_MS;   // at > now: radio uruchomione od nowa
    }

    /** Zamyka proces i za 1,5 s otwiera aplikacje ponownie; najwyzej raz na 10 minut. */
    private void restart(long now) {
        SharedPreferences p = getSharedPreferences("config", MODE_PRIVATE);
        p.edit().putLong("restartAt", now).putInt("restarts", p.getInt("restarts", 0) + 1).commit();
        LinkLog.add("RESTART aplikacji: " + (fails - 1) + " ponownych podłączeń nie pomogło");
        Intent i = new Intent(this, BootReceiver.class);
        i.setAction(BootReceiver.RESTART);
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        am.set(AlarmManager.ELAPSED_REALTIME, now + 1500L, PendingIntent.getBroadcast(this, 1, i, 0));
        view.savePerf();
        view.clearBadStarts();
        if (sm != null) sm.unregisterListener(this);
        finish();
        android.os.Process.killProcess(android.os.Process.myPid());
    }

    /** Od trzeciej nieudanej proby czujniki zostaja odlaczone dluzej, zeby radio je naprawde zamknelo. */
    static final long LONG_PAUSE_MS = 3000L;
    /** Krotka pauza (np. InTouch na chwile zabiera ekran) nie odlacza czujnikow. */
    static final long STOP_DELAY_MS = 5000L;

    private volatile boolean registered;
    private boolean resumed;
    private long linkedAt;
    /** Nieudane proby z rzedu; po 5 proby co 15 s zamiast co 4 s. */
    private int fails;

    private final Runnable stop = new Runnable() {
        @Override
        public void run() {
            if (sm != null) sm.unregisterListener(MainActivity.this);
            registered = false;
        }
    };

    private final Runnable watchdog = new Runnable() {
        @Override
        public void run() {
            if (!resumed) return;
            long now = SystemClock.elapsedRealtime(), last = data.coreAt();
            boolean silent = last == 0 || now - last > WATCHDOG_MS;
            note(silent, now);
            if (!silent) fails = 0;
            else if (now - linkedAt > (fails < 5 ? WATCHDOG_MS : 15000L)) {
                fails++;
                if (fails == RESTART_AFTER && restartAllowed(now)) {
                    restart(now);
                    return;
                }
                link(true);
            }
            ui.postDelayed(this, 1000L);
        }
    };

    /** Do dziennika tylko zmiany stanu, nie kazda sekunde. */
    private void note(boolean silent, long now) {
        if (!silent && linkState != 1) {
            LinkLog.add(linkState == 0 ? "pierwsze dane z auta po " + Math.max(0, now - linkedAt) / 1000 + " s od podłączenia"
                    : "dane wróciły po " + (now - lostAt) / 1000 + " s, prób " + fails);
            linkState = 1;
        } else if (silent && linkState == 1) {
            LinkLog.add("dane zniknęły; " + data.link(now).replace("Czujniki: ", ""));
            linkState = 2;
            lostAt = now;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        LinkLog.add("na ekranie" + (registered ? ", czujniki nadal podłączone" : ""));
        sensorHandler.removeCallbacks(stop);
        if (!registered) link(false);
        ui.removeCallbacks(tick);
        step = 0;
        ui.post(tick);
        ui.removeCallbacks(watchdog);
        ui.postDelayed(watchdog, 1000L);
        ui.postDelayed(startedWell, 15000L);
    }

    @Override
    protected void onPause() {
        resumed = false;
        LinkLog.add("aplikacja w tle (czujniki odłączą się za " + STOP_DELAY_MS / 1000 + " s)");
        ui.removeCallbacks(tick);
        ui.removeCallbacks(watchdog);
        sensorHandler.postDelayed(stop, STOP_DELAY_MS);
        ui.removeCallbacks(startedWell);
        view.clearBadStarts();        // zwykle wyjscie to nie awaria
        view.savePerf();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        sensorHandler.removeCallbacks(stop);
        if (sm != null) sm.unregisterListener(this);
        thread.quit();
        super.onDestroy();
    }

    /** Podlaczenie czujnikow w ich wlasnym watku; ponowna proba z krotka przerwa po odlaczeniu. */
    private void link(final boolean again) {
        final long pause = !again ? 0L : fails >= 2 ? LONG_PAUSE_MS : 400L;
        if (again) LinkLog.add("ponowne podłączenie nr " + fails + ", przerwa " + pause + " ms");
        linkedAt = SystemClock.elapsedRealtime() + pause;   // czas na dane liczy sie od podlaczenia
        sensorHandler.removeCallbacks(stop);
        if (again) {
            sensorHandler.post(new Runnable() {
                @Override
                public void run() {
                    if (sm != null) sm.unregisterListener(MainActivity.this);
                }
            });
        }
        sensorHandler.postDelayed(new Runnable() {
            @Override
            public void run() { register(again, fails <= 1); }
        }, pause);
    }

    private void register(boolean again, boolean newSeries) {
        if (sm == null) {
            data.linkNote("brak menedżera czujników");
            return;
        }
        data.resetPairing();
        List<Sensor> all = sm.getSensorList(Sensor.TYPE_ALL);
        if (all == null || all.isEmpty()) {
            data.linked(0, 0, SystemClock.elapsedRealtime(), again, newSeries);
            data.linkNote("system nie podał listy czujników");
            LinkLog.add("system nie podał listy czujników");
            return;
        }
        boolean[] seen = new boolean[VehicleData.LAST + 1];
        StringBuilder other = new StringBuilder();
        int ok = 0, n = 0;
        for (Sensor s : all) {
            int type = s.getType();
            if (type < VehicleData.FIRST || type > VehicleData.LAST || seen[type]) {
                other.append(type).append('=').append(s.getName()).append(' ');
                continue;
            }
            seen[type] = true;
            n++;
            data.setName(type, s.getName());
            try {
                if (sm.registerListener(this, s, SENSOR_US, sensorHandler)) ok++;
            } catch (RuntimeException e) {
                Log.w("FifiSensor", "czujnik " + type, e);
            }
        }
        otherSensors = other.toString();
        registered = ok > 0;
        data.linked(ok, n, SystemClock.elapsedRealtime(), again, newSeries);
        data.linkNote("");
        LinkLog.add("czujniki podłączone " + ok + " z " + n + (other.length() > 0 ? ", inne: " + other.toString().trim() : ""));
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        if (e != null && e.sensor != null && e.values != null && e.values.length > 0) {
            data.setExtra(e.sensor.getType(), e.values.length, e.values.length > 1 ? e.values[1] : 0f);
            data.raw(e.sensor.getType(), e.values, e.accuracy, e.timestamp, SystemClock.elapsedRealtime());
            data.record(e.sensor.getType(), e.values[0], SystemClock.elapsedRealtime());
        }
    }

    @Override
    public void onAccuracyChanged(Sensor s, int accuracy) { }
}
