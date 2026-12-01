package com.tufting.projectionstudio;

import android.app.*;
import android.content.Context;
import android.content.Intent;
import android.content.BroadcastReceiver;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.os.Build;
import android.os.IBinder;

public class RugBeamService extends Service {
    private static final String CHANNEL = "rugbeam_local_server";
    private final BroadcastReceiver networkReceiver=new BroadcastReceiver(){@Override public void onReceive(Context context,Intent intent){NetworkModeManager.apply(context);}};

    public static void start(Context context) {
        Intent intent = new Intent(context, RugBeamService.class);
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent); else context.startService(intent);
    }

    @Override public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager manager = (NotificationManager)getSystemService(NOTIFICATION_SERVICE);
            manager.createNotificationChannel(new NotificationChannel(CHANNEL, "BeamArt local connection", NotificationManager.IMPORTANCE_LOW));
            Intent open = new Intent(this, MainActivity.class);
            PendingIntent pending = PendingIntent.getActivity(this, 0, open, Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT : PendingIntent.FLAG_UPDATE_CURRENT);
            Notification notification = new Notification.Builder(this, CHANNEL).setSmallIcon(com.tufting.projectionstudio.R.mipmap.ic_launcher).setContentTitle("BeamArt").setContentText("Local projection service is running").setOngoing(true).setContentIntent(pending).build();
            startForeground(3108, notification);
        }
        ServerManager.ensureStarted(this);
        NetworkModeManager.apply(this);
        try { registerReceiver(networkReceiver,new IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION)); } catch(Throwable ignored) {}
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) { ServerManager.ensureStarted(this); NetworkModeManager.apply(this); return START_STICKY; }
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public void onDestroy() { try{unregisterReceiver(networkReceiver);}catch(Throwable ignored){} ServerManager.stop(); super.onDestroy(); }
}
