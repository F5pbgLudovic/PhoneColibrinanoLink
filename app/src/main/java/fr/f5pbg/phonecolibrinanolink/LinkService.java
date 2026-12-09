package fr.f5pbg.phonecolibrinanolink;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/**
 * Service au premier plan : garde la liaison et le son quand l'écran s'éteint ou que l'appli passe en arrière-plan
 * (notification permanente avec un bouton Arrêter). La liaison (Net) est unique et vit en dehors de l'activité.
 */
public class LinkService extends Service {
    static final String ACTION_STOP = "fr.f5pbg.phonecolibrinanolink.STOP";
    static final String CHANNEL = "link";
    static final Net net = new Net();
    static volatile Runnable onStopped;   // l'activité se ferme quand on arrête depuis la notification

    PowerManager.WakeLock wake;
    WifiManager.WifiLock wifi;

    static void begin(Context c) {
        Intent i = new Intent(c, LinkService.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }

    static void end(Context c) { net.stop(); c.stopService(new Intent(c, LinkService.class)); }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            net.stop(); stopForeground(true); stopSelf();
            Runnable r = onStopped; if (r != null) r.run();
            return START_NOT_STICKY;
        }
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel(CHANNEL, Lang.T("Liaison ColibrinanoLink", "ColibrinanoLink link"), NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, LinkService.class).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("PhoneColibrinanoLink")
                .setContentText(Lang.T("Écoute de ColibrinanoLink en cours", "Listening to ColibrinanoLink"))
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, Lang.T("Arrêter", "Stop"), stop).build())
                .build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(1, n);
        if (wake == null) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "phonecolibrinanolink:link");
            wake.acquire();
        }
        if (wifi == null) {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
            wifi = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "phonecolibrinanolink:wifi");
            wifi.acquire();
        }
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        try { if (wake != null && wake.isHeld()) wake.release(); } catch (Exception e) { }
        try { if (wifi != null && wifi.isHeld()) wifi.release(); } catch (Exception e) { }
        wake = null; wifi = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
