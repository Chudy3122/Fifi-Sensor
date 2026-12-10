package pl.fifisensor.dash;

import android.app.Activity;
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
    }

    /** Po tylu ms bez danych aplikacja podlacza czujniki od nowa. */
    static final long WATCHDOG_MS = 4000L;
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
            long now = SystemClock.elapsedRealtime(), last = data.lastEvent();
            boolean silent = last == 0 || now - last > WATCHDOG_MS;
            if (!silent) fails = 0;
            else if (now - linkedAt > (fails < 5 ? WATCHDOG_MS : 15000L)) {
                fails++;
                link(true);
            }
            ui.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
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
        linkedAt = SystemClock.elapsedRealtime();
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
        }, !again ? 0L : fails >= 3 ? LONG_PAUSE_MS : 400L);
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
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        if (e != null && e.sensor != null && e.values != null && e.values.length > 0) {
            data.setExtra(e.sensor.getType(), e.values.length, e.values.length > 1 ? e.values[1] : 0f);
            data.record(e.sensor.getType(), e.values[0], SystemClock.elapsedRealtime());
        }
    }

    @Override
    public void onAccuracyChanged(Sensor s, int accuracy) { }
}
