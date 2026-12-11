package pl.fifisensor.dash;

import android.content.SharedPreferences;
import android.os.SystemClock;

import java.util.LinkedList;

/**
 * Dziennik polaczenia z autem: start, podlaczenia, utrata i powrot danych, restarty. Zapisywany od razu,
 * wiec przetrwa restart aplikacji; w INFO widac, co sie dzialo, zanim dane zniknely.
 */
final class LinkLog {
    static final int MAX = 40;
    private static final String KEY = "linklog";
    private static final LinkedList<String> LINES = new LinkedList<String>();
    private static SharedPreferences prefs;

    private LinkLog() { }

    /** Wczytuje zapis z poprzednich uruchomien (raz na proces). */
    static synchronized void init(SharedPreferences p) {
        if (prefs != null) return;
        prefs = p;
        String s = p.getString(KEY, "");
        if (s.length() > 0) for (String x : s.split("\n")) if (LINES.size() < MAX) LINES.add(x);
    }

    /** Wpis z numerem uruchomienia radia i czasem od jego startu. */
    static synchronized void add(String text) {
        long t = SystemClock.elapsedRealtime() / 1000;
        int boot = prefs == null ? 0 : prefs.getInt("boots", 0);
        String line = "r" + boot + " " + t / 3600 + ":" + two(t / 60 % 60) + ":" + two(t % 60) + "  " + text;
        LINES.addFirst(line);
        while (LINES.size() > MAX) LINES.removeLast();
        if (prefs != null) {
            StringBuilder b = new StringBuilder();
            for (String x : LINES) b.append(x).append('\n');
            prefs.edit().putString(KEY, b.toString()).commit();
        }
    }

    /** Najnowsze na gorze. */
    static synchronized String[] lines() { return LINES.toArray(new String[LINES.size()]); }

    private static String two(long v) { return v < 10 ? "0" + v : String.valueOf(v); }
}
