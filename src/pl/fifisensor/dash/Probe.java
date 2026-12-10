package pl.fifisensor.dash;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;
import android.content.pm.ProviderInfo;
import android.content.pm.ServiceInfo;
import android.content.Intent;
import android.content.IntentFilter;
import android.location.LocationManager;
import android.os.BatteryManager;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Test radia, wylacznie odczyt: zadnych polaczen, zapisow, uruchamiania programow ani wysylania na CAN.
 * Szuka, czy system ma zrodlo danych, ktorego nie widac w SensorManager (np. temperature skrzyni).
 */
final class Probe {
    private static final int WIDTH = 92;

    private Probe() { }

    static String[] run(Context ctx) {
        List<String> out = new ArrayList<String>();
        out.add("FifiSensor 0.13, tylko odczyt");
        out.add("Android " + android.os.Build.VERSION.RELEASE + " / API " + android.os.Build.VERSION.SDK_INT
                + " / " + android.os.Build.CPU_ABI + " / " + android.os.Build.DISPLAY);
        Runtime r = Runtime.getRuntime();
        out.add("Pamięć aplikacji: " + (r.totalMemory() - r.freeMemory()) / 1024 + " z " + r.maxMemory() / 1024 + " kB");
        wrap(out, "Czujniki spoza listy 12-53: ", MainActivity.otherSensors, 4);
        out.add("Su: " + exists("/system/xbin/su") + exists("/system/bin/su") + " (tylko sprawdzenie, czy plik jest)");
        hal(out);
        power(ctx, out);
        location(ctx, out);
        out.add("--- Sieć");
        lines("/proc/net/dev", out, 6, 2, null);
        out.add("--- /dev");
        list("/dev", out, new String[] {"tty", "rfcomm", "hidraw", "can", "mem", "ashmem", "shm"}, 4);
        out.add("--- /dev/socket");
        list("/dev/socket", out, null, 4);
        out.add("--- /dev/shm");
        list("/dev/shm", out, null, 3);
        out.add("--- Gniazda systemowe");
        grep("/proc/net/unix", out, new String[] {"can", "vsi", "navi", "vehicle", "ivi", "sensor"}, 14);
        out.add("--- Dyski");
        grep("/proc/mounts", out, new String[] {"vfat", "/system", "/data ", "navi", "shm"}, 8);
        services(out);
        packages(ctx, out);
        out.add("--- Koniec testu");
        return out.toArray(new String[out.size()]);
    }

    /** Nazwy w bibliotece czujnikow: to ona zamienia ramki CAN na czujniki. */
    private static void hal(List<String> out) {
        out.add("--- Biblioteka czujników");
        int found = 0;
        for (String dir : new String[] {"/system/lib/hw", "/vendor/lib/hw"}) {
            File[] f = new File(dir).listFiles();
            if (f == null) continue;
            for (File x : f) {
                if (!x.getName().startsWith("sensors")) continue;
                found++;
                out.add("  " + x.getPath() + "  " + x.length() + " B  odczyt=" + x.canRead());
                if (x.canRead() && x.length() < 4000000L) strings(x, out);
            }
        }
        if (found == 0) out.add("  brak");
    }

    private static void strings(File f, List<String> out) {
        String[] want = {"ATF", "CVT", "TRANS", "GEAR", "FLUID", "TEMP", "VS_ID", "CAN"};
        StringBuilder hit = new StringBuilder(), cur = new StringBuilder();
        InputStream in = null;
        int n = 0;
        try {
            in = new BufferedInputStream(new FileInputStream(f), 16384);
            int b;
            do {
                b = in.read();
                if (b >= 32 && b < 127) {
                    if (cur.length() < 80) cur.append((char) b);
                    continue;
                }
                if (cur.length() >= 4) {
                    String s = cur.toString(), u = s.toUpperCase(Locale.US);
                    for (String w : want) {
                        if (u.contains(w) && n < 120) {
                            hit.append(s.startsWith("VS_ID_") ? s.substring(6) : s).append("  ");
                            n++;
                            break;
                        }
                    }
                }
                cur.setLength(0);
            } while (b >= 0);
            wrap(out, "  nazwy: ", hit.toString(), 40);
        } catch (IOException e) {
            out.add("  błąd odczytu");
        } finally {
            close(in);
        }
    }

    /**
     * Zasilanie: stan "baterii" Androida (radio baterii nie ma, wiec moze byc pusty lub zmyslony),
     * czujniki zasilania i temperatury w /sys. Tylko odczyt.
     */
    private static void power(Context ctx, List<String> out) {
        out.add("--- Zasilanie i temperatury radia");
        try {
            Intent b = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (b == null) {
                out.add("  bateria Androida: brak informacji");
            } else {
                out.add("  bateria Androida: napięcie " + b.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) + " mV, poziom "
                        + b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) + "/" + b.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                        + ", zasilanie " + b.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) + ", obecna "
                        + b.getBooleanExtra(BatteryManager.EXTRA_PRESENT, false) + ", temp. "
                        + b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) / 10f + " C");
            }
        } catch (RuntimeException e) {
            out.add("  bateria Androida: niedostępne (" + e.getClass().getSimpleName() + ")");
        }
        StringBuilder s = new StringBuilder();
        File[] ps = new File("/sys/class/power_supply").listFiles();
        if (ps != null) {
            for (File d : ps) {
                s.append(d.getName()).append(": ");
                for (String f : new String[] {"type", "online", "voltage_now", "capacity"}) {
                    String v = first(new File(d, f));
                    if (v != null) s.append(f).append('=').append(v).append(' ');
                }
                s.append(" ");
            }
        }
        wrap(out, "  zasilacze w /sys: ", s.toString(), 3);
        s.setLength(0);
        File[] tz = new File("/sys/class/thermal").listFiles();
        if (tz != null) {
            for (File d : tz) {
                String v = first(new File(d, "temp"));
                if (v != null) s.append(d.getName()).append('=').append(v).append(' ');
            }
        }
        wrap(out, "  czujniki temperatury: ", s.toString(), 2);
    }

    /** Czy Android widzi jakiekolwiek zrodlo polozenia (bez prosby o uprawnienia). */
    private static void location(Context ctx, List<String> out) {
        try {
            LocationManager lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
            out.add("  położenie: " + (lm == null ? "brak usługi" : "dostawcy " + lm.getAllProviders()));
        } catch (RuntimeException e) {
            out.add("  położenie: niedostępne (" + e.getClass().getSimpleName() + ")");
        }
    }

    /** Pierwsza linia pliku albo null. */
    private static String first(File f) {
        if (!f.canRead()) return null;
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(f));
            String s = r.readLine();
            return s == null ? null : s.trim();
        } catch (IOException e) {
            return null;
        } finally {
            close(r);
        }
    }

    /** Same nazwy uslug, bez laczenia sie z nimi. */
    private static void services(List<String> out) {
        out.add("--- Usługi systemu");
        try {
            String[] s = (String[]) Class.forName("android.os.ServiceManager").getMethod("listServices").invoke(null);
            StringBuilder b = new StringBuilder();
            for (String x : s) b.append(x).append("  ");
            wrap(out, "  ", b.toString(), 14);
        } catch (Exception e) {
            out.add("  niedostępne: " + e.getClass().getSimpleName());
        }
    }

    private static void packages(Context ctx, List<String> out) {
        out.add("--- Pakiety producenta");
        PackageManager pm = ctx.getPackageManager();
        List<PackageInfo> all = pm.getInstalledPackages(0);
        for (PackageInfo p : all) {
            String n = p.packageName;
            if (!(n.contains("ygomi") || n.contains("connexis") || n.contains("airbiquity") || n.contains("infiniti")
                    || n.contains("nissan") || n.contains("denso") || n.contains(".ivi"))) continue;
            StringBuilder b = new StringBuilder();
            try {
                PackageInfo i = pm.getPackageInfo(n, PackageManager.GET_PERMISSIONS | PackageManager.GET_SERVICES
                        | PackageManager.GET_PROVIDERS);
                if (i.permissions != null) for (PermissionInfo x : i.permissions) b.append("U:").append(tail(x.name)).append(' ');
                if (i.services != null) for (ServiceInfo x : i.services) if (x.exported) b.append("S:").append(tail(x.name)).append(' ');
                if (i.providers != null) for (ProviderInfo x : i.providers) if (x.exported) b.append("P:").append(x.authority).append(' ');
            } catch (Exception e) {
                b.append('?');
            }
            wrap(out, "  " + n + " ", b.toString(), 4);
        }
    }

    // ------------------------------------------------------------- pomocnicze

    private static String tail(String s) {
        int i = s.lastIndexOf('.');
        return i < 0 ? s : s.substring(i + 1);
    }

    private static String exists(String path) { return new File(path).exists() ? path + " jest " : path + " brak "; }

    private static void wrap(List<String> out, String head, String s, int maxLines) {
        s = head + (s.trim().length() == 0 ? "brak" : s.trim());
        for (int n = 0; s.length() > 0 && n < maxLines; n++) {
            int cut = Math.min(s.length(), WIDTH);
            if (cut < s.length()) {
                int sp = s.lastIndexOf(' ', cut);
                if (sp > WIDTH / 2) cut = sp;
            }
            out.add(s.substring(0, cut));
            s = s.substring(cut).trim();
            if (s.length() > 0) s = "    " + s;
        }
    }

    private static void list(String dir, List<String> out, String[] prefixes, int maxLines) {
        File[] f = new File(dir).listFiles();
        if (f == null) {
            out.add("  niedostępne");
            return;
        }
        StringBuilder b = new StringBuilder();
        int ttys = 0;
        for (File x : f) {
            String n = x.getName();
            boolean ok = prefixes == null;
            for (int i = 0; !ok && i < prefixes.length; i++) ok = n.startsWith(prefixes[i]);
            if (!ok || n.matches("tty\\d*") && ttys++ > 2) continue;   // zwykle konsole niewazne
            b.append(n).append(x.canRead() ? "[r" : "[-").append(x.canWrite() ? "w]  " : "-]  ");
        }
        wrap(out, "  ", b.toString(), maxLines);
    }

    private static void lines(String path, List<String> out, int max, int skip, String must) {
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(path));
            String s;
            int i = 0, n = 0;
            while ((s = r.readLine()) != null && n < max) {
                if (i++ < skip || must != null && s.indexOf(must) < 0) continue;
                s = s.trim();
                out.add("  " + (s.length() > WIDTH ? s.substring(0, WIDTH) : s));
                n++;
            }
            if (n == 0) out.add("  brak");
        } catch (IOException e) {
            out.add("  niedostępne: " + e.getClass().getSimpleName());
        } finally {
            close(r);
        }
    }

    private static void grep(String path, List<String> out, String[] words, int max) {
        BufferedReader r = null;
        int n = 0;
        try {
            r = new BufferedReader(new FileReader(path));
            String s;
            while ((s = r.readLine()) != null && n < max) {
                String u = s.toLowerCase(Locale.US);
                for (String w : words) {
                    if (!u.contains(w)) continue;
                    s = s.trim();
                    out.add("  " + (s.length() > WIDTH ? s.substring(s.length() - WIDTH) : s));
                    n++;
                    break;
                }
            }
            if (n == 0) out.add("  nic pasującego");
        } catch (IOException e) {
            out.add("  niedostępne: " + e.getClass().getSimpleName());
        } finally {
            close(r);
        }
    }

    private static void close(java.io.Closeable c) {
        if (c != null) {
            try {
                c.close();
            } catch (IOException ignored) {
                // tylko odczyt
            }
        }
    }
}
