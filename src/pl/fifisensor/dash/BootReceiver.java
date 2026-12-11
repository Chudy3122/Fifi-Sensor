package pl.fifisensor.dash;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;

/**
 * Autostart po uruchomieniu radia. Zabezpieczenie: po 3 startach z rzedu, ktore nie dotrwaly 15 s,
 * autostart sam sie wylacza, zeby wadliwa wersja nie meczyla radia przy kazdym uruchomieniu auta.
 */
public class BootReceiver extends BroadcastReceiver {
    static final String LAUNCH = "pl.fifisensor.dash.LAUNCH";
    /** Ponowne uruchomienie po zerwanym polaczeniu z autem (zleca je sama aplikacja). */
    static final String RESTART = "pl.fifisensor.dash.RESTART";
    static final int MAX_BAD = 3;

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        SharedPreferences p = ctx.getSharedPreferences("config", Context.MODE_PRIVATE);
        Config c = new Config();
        c.load(p.getString("cfg", ""));
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)) {
            p.edit().putInt("boots", p.getInt("boots", 0) + 1).putLong("bootAt", System.currentTimeMillis()).commit();
            if (c.autostart == 0) return;
            if (p.getInt("bad", 0) >= MAX_BAD) {
                c.autostart = 0;
                p.edit().putString("cfg", c.save()).putInt("bad", 0).putBoolean("autoOff", true).commit();
                return;
            }
            Intent i = new Intent(ctx, BootReceiver.class);
            i.setAction(LAUNCH);
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + c.autoDelay * 1000L,
                    PendingIntent.getBroadcast(ctx, 0, i, 0));
        } else if (RESTART.equals(action)) {
            if (MainActivity.opened) return;
            Intent i = new Intent(ctx, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } else if (LAUNCH.equals(action)) {
            // ktos juz otworzyl aplikacje recznie albo wylaczyl autostart w miedzyczasie
            if (c.autostart == 0 || MainActivity.opened) return;
            p.edit().putInt("bad", p.getInt("bad", 0) + 1).commit();
            Intent i = new Intent(ctx, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        }
    }
}
