package io.github.tinoknopprgb.meinekihelfer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;

/** Hält den Helfer-Webserver im Vordergrund-Dienst am Leben (auch wenn die App zu ist). */
public class HelferService extends Service {
    public static final int PORT = 8790;
    private static final String KANAL = "helfer";
    private HelferServer server;

    public static void starten(Context c) {
        Intent i = new Intent(c, HelferService.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    @Override public void onCreate() {
        super.onCreate();
        try { PDFBoxResourceLoader.init(getApplicationContext()); } catch (Exception ignored) {}
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel k = new NotificationChannel(KANAL, "Helfer läuft", NotificationManager.IMPORTANCE_LOW);
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.createNotificationChannel(k);
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, KANAL) : new Notification.Builder(this);
        Notification n = b.setContentTitle("Meine-KI-Helfer")
            .setContentText("Bereit auf Port " + PORT)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(1, n);
        }
        server = new HelferServer(this, PORT);
        server.start();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override public void onDestroy() {
        if (server != null) server.stop();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
