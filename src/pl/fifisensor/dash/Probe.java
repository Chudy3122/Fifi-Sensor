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
    static final int WIDTH = 92;
    static final String VERSION = "0.15";

    private Probe() { }

    static String[] run(Context ctx) {
        List<String> out = new ArrayList<String>();
        out.add("--- Test radia (FifiSensor " + VERSION + ", tylko odczyt)");
        out.add("Android " + android.os.Build.VERSION.RELEASE + " / API " + android.os.Build.VERSION.SDK_INT
                + " / " + android.os.Build.CPU_ABI + " / " + android.os.Build.DISPLAY);
        Runtime r = Runtime.getRuntime();
        out.add("Pamięć aplikacji: " + (r.totalMemory() - r.freeMemory()) / 1024 + " z " + r.maxMemory() / 1024 + " kB");
        wrap(out, "Czujniki spoza listy 12-53: ", MainActivity.otherSensors, 4);
        system(ctx, out);
        sensors(ctx, out);
        out.add("Su: " + exists("/system/xbin/su") + exists("/system/bin/su") + " (tylko sprawdzenie, czy plik jest)");
        hal(out);
        power(ctx, out);
        location(ctx, out);
        running(ctx, out);
        out.add("--- Urządzenia wejścia (przyciski, dotyk)");
        grep("/proc/bus/input/devices", out, new String[] {"name="}, 12);
        out.add("--- Pamięć masowa i USB");
        out.add("  stan: " + android.os.Environment.getExternalStorageState() + ", katalog "
                + android.os.Environment.getExternalStorageDirectory());
        list("/mnt", out, null, 3);
        grep("/proc/mounts", out, new String[] {"vfat", "usb", "sd", "fuse"}, 6);
        props(out);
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

    /** Zegary, sprzet i ekran radia. */
    private static void system(Context ctx, List<String> out) {
        out.add("--- System radia");
        long up = android.os.SystemClock.uptimeMillis(), real = android.os.SystemClock.elapsedRealtime();
        out.add("  od startu radia " + real / 60000 + " min, w tym uśpienia " + (real - up) / 60000 + " min; zegar radia "
                + new java.util.Date().toLocaleString() + ", strefa " + java.util.TimeZone.getDefault().getID());
        wrap(out, "  sprzęt: ", android.os.Build.MANUFACTURER + " / " + android.os.Build.BRAND + " / " + android.os.Build.MODEL
                + " / " + android.os.Build.DEVICE + " / " + android.os.Build.PRODUCT + " / " + android.os.Build.HARDWARE
                + " / płyta " + android.os.Build.BOARD + " / " + android.os.Build.TYPE + " " + android.os.Build.TAGS, 2);
        wrap(out, "  build: ", android.os.Build.FINGERPRINT + "  inc " + android.os.Build.VERSION.INCREMENTAL, 2);
        wrap(out, "  jądro: ", first(new File("/proc/version")) + "", 2);
        StringBuilder cpu = new StringBuilder();
        int cores = 0;
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader("/proc/cpuinfo"));
            String s;
            while ((s = r.readLine()) != null) {
                if (s.startsWith("processor")) cores++;
                else if (cores == 1 && (s.startsWith("model name") || s.startsWith("cpu MHz"))) cpu.append(s.substring(s.indexOf(':') + 1).trim()).append(", ");
            }
        } catch (IOException e) {
            cpu.append("niedostępne ");
        } finally {
            close(r);
        }
        out.add("  procesor: " + cpu + "rdzeni " + cores + "; obciążenie " + first(new File("/proc/loadavg")));
        StringBuilder mem = new StringBuilder();
        try {
            r = new BufferedReader(new FileReader("/proc/meminfo"));
            String s;
            while ((s = r.readLine()) != null) {
                if (s.startsWith("MemTotal") || s.startsWith("MemFree") || s.startsWith("Cached") || s.startsWith("SwapTotal")) {
                    mem.append(s.replaceAll("\\s+", " ")).append("; ");
                }
            }
        } catch (IOException e) {
            mem.append("niedostępne");
        } finally {
            close(r);
        }
        out.add("  pamięć: " + mem);
        android.util.DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        out.add("  ekran: " + dm.widthPixels + "x" + dm.heightPixels + ", gęstość " + dm.density + ", dpi " + dm.densityDpi
                + "; język " + java.util.Locale.getDefault());
        try {
            PackageInfo me = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            out.add("  aplikacja: wersja " + me.versionName + " (" + me.versionCode + "), zainstalowana "
                    + new java.util.Date(me.lastUpdateTime).toLocaleString() + ", proces " + android.os.Process.myPid()
                    + ", wątków " + Thread.activeCount());
        } catch (Exception e) {
            out.add("  aplikacja: " + e.getClass().getSimpleName());
        }
    }

    /** Opis czujnikow z systemu: producent, wersja, zakres, rozdzielczosc (pomaga zgadnac jednostki). */
    private static void sensors(Context ctx, List<String> out) {
        out.add("--- Opis czujników (system)");
        try {
            android.hardware.SensorManager sm = (android.hardware.SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
            List<android.hardware.Sensor> all = sm.getSensorList(android.hardware.Sensor.TYPE_ALL);
            String vendor = null;
            for (android.hardware.Sensor s : all) {
                String v = s.getVendor() + " v" + s.getVersion();
                if (!v.equals(vendor)) {
                    out.add("  producent: " + v);
                    vendor = v;
                }
                String n = s.getName();
                if (n.startsWith("VS_ID_")) n = n.substring(6);
                if (n.length() > 26) n = n.substring(0, 26);
                out.add("  " + s.getType() + " " + n + "  zakres " + s.getMaximumRange() + "  rozdz. " + s.getResolution()
                        + "  pobór " + s.getPower() + " mA  min.odstęp " + s.getMinDelay() + " us");
            }
        } catch (RuntimeException e) {
            out.add("  niedostępne: " + e.getClass().getSimpleName());
        }
    }

    /** Dzialajace procesy i uslugi: przy braku danych widac, czy usluga pojazdu zyje. */
    private static void running(Context ctx, List<String> out) {
        out.add("--- Działające procesy");
        try {
            android.app.ActivityManager am = (android.app.ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            StringBuilder b = new StringBuilder();
            List<android.app.ActivityManager.RunningAppProcessInfo> ps = am.getRunningAppProcesses();
            if (ps != null) for (android.app.ActivityManager.RunningAppProcessInfo x : ps) b.append(x.processName).append("  ");
            wrap(out, "  ", b.toString(), 8);
            out.add("--- Działające usługi");
            b.setLength(0);
            List<android.app.ActivityManager.RunningServiceInfo> ss = am.getRunningServices(80);
            if (ss != null) {
                for (android.app.ActivityManager.RunningServiceInfo x : ss) {
                    b.append(x.service.getPackageName().replace("com.", "")).append('/').append(tail(x.service.getClassName()))
                            .append(x.started ? "" : "(pow.)").append("  ");
                }
            }
            wrap(out, "  ", b.toString(), 10);
            android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            out.add("  wolna pamięć systemu " + mi.availMem / 1048576 + " MB, mało pamięci: " + mi.lowMemory);
        } catch (RuntimeException e) {
            out.add("  niedostępne: " + e.getClass().getSimpleName());
        }
    }

    /** Ustawienia systemu z build.prop; bez numerow seryjnych i adresow. */
    private static void props(List<String> out) {
        out.add("--- Właściwości systemu (build.prop)");
        StringBuilder b = new StringBuilder();
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader("/system/build.prop"));
            String s;
            while ((s = r.readLine()) != null) {
                s = s.trim();
                String u = s.toLowerCase(Locale.US);
                if (s.length() == 0 || s.startsWith("#") || u.contains("serial") || u.contains("vin") || u.contains("imei")
                        || u.contains("addr") || u.contains("mac") || u.contains("key")) continue;
                if (u.startsWith("ro.build.") && !u.startsWith("ro.build.display") && !u.startsWith("ro.build.version.release")) continue;
                b.append(s).append("  ");
            }
        } catch (IOException e) {
            b.append("niedostępne: ").append(e.getClass().getSimpleName());
        } finally {
            close(r);
        }
        wrap(out, "  ", b.toString(), 16);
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
            if (lm != null) {
                for (String n : lm.getAllProviders()) {
                    StringBuilder b = new StringBuilder("    " + n + ": ");
                    try {
                        android.location.LocationProvider lp = lm.getProvider(n);
                        b.append("włączony ").append(lm.isProviderEnabled(n));
                        if (lp != null) {
                            b.append(", satelity ").append(lp.requiresSatellite()).append(", sieć ").append(lp.requiresNetwork())
                                    .append(", prędkość ").append(lp.supportsSpeed()).append(", wysokość ").append(lp.supportsAltitude())
                                    .append(", dokładność ").append(lp.getAccuracy());
                        }
                        android.location.Location l = lm.getLastKnownLocation(n);
                        b.append(l == null ? ", brak ostatniej pozycji" : ", ostatnia pozycja jest" + (l.hasSpeed() ? " z prędkością" : ""));
                    } catch (SecurityException e) {
                        b.append(" (bez uprawnienia do pozycji)");
                    } catch (RuntimeException e) {
                        b.append(" ").append(e.getClass().getSimpleName());
                    }
                    out.add(b.toString());
                }
            }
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

    static void wrap(List<String> out, String head, String s, int maxLines) {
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
