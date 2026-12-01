package com.tufting.projectionstudio;

import android.content.Context;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import com.google.gson.Gson;
import java.lang.reflect.Method;

public final class HotspotManager {
    private static Object reservation;
    private static String status="idle", ssid="", password="", error="";
    private static final String PREFERRED_SSID="BeamArt";
    private static final String PREFERRED_PASSWORD="12345678";
    private HotspotManager() {}

    public static synchronized void start(Context context) {
        if(status.equals("starting")||status.equals("started"))return;
        status="starting";error="";
        WifiManager wifi=(WifiManager)context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if(wifi==null){fail("Wi-Fi service unavailable");return;}
        try {
            if(tryConfiguredHotspot(wifi))return;
            if(Build.VERSION.SDK_INT>=26) {
                Api26.start(wifi);
                new Handler(Looper.getMainLooper()).postDelayed(()->{synchronized(HotspotManager.class){if(status.equals("starting"))fail("Timed out after 20 seconds. Android did not start LocalOnlyHotspot.");}},20000);
            } else fail("This projector rejected the legacy hotspot API");
        } catch(SecurityException e){fail("Permission denied: "+e.getMessage());}
        catch(Throwable e){fail(e.getClass().getSimpleName()+": "+e.getMessage());}
    }

    public static synchronized void stop(Context context) {
        try { if(reservation!=null)reservation.getClass().getMethod("close").invoke(reservation); } catch(Throwable ignored) {}
        reservation=null;
        try {WifiManager wifi=(WifiManager)context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);if(wifi!=null){Method m;try{m=wifi.getClass().getMethod("setWifiApEnabled",WifiConfiguration.class,boolean.class);}catch(NoSuchMethodException e){m=wifi.getClass().getDeclaredMethod("setWifiApEnabled",WifiConfiguration.class,boolean.class);m.setAccessible(true);}m.invoke(wifi,null,false);}}catch(Throwable ignored){}
        status="lan";ssid="";password="";error="";
    }
    public static synchronized void markChecking(){status="checking";ssid="";password="";error="";}
    public static synchronized boolean isStarted(){return status.equals("started");}

    private static synchronized void fail(String message){status="failed";error=message==null?"Unknown error":message;}
    private static boolean tryConfiguredHotspot(WifiManager wifi) {
        try {
            WifiConfiguration config=new WifiConfiguration();config.SSID=PREFERRED_SSID;config.preSharedKey=PREFERRED_PASSWORD;config.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK);
            Method method;
            try { method=wifi.getClass().getMethod("setWifiApEnabled",WifiConfiguration.class,boolean.class); }
            catch(NoSuchMethodException missing){method=wifi.getClass().getDeclaredMethod("setWifiApEnabled",WifiConfiguration.class,boolean.class);method.setAccessible(true);}
            boolean ok=(Boolean)method.invoke(wifi,config,true);
            if(ok){ssid=PREFERRED_SSID;password=PREFERRED_PASSWORD;status="started";error="Configured hotspot started through projector system API";return true;}
        } catch(Throwable ignored) {}
        return false;
    }
    public static synchronized String json(){return new Gson().toJson(new Snapshot(status,ssid,password,error));}
    public static synchronized String wifiQrPayload(){
        if(!status.equals("started")||ssid==null||ssid.length()==0)return "";
        return "WIFI:T:WPA;S:"+escape(ssid)+";P:"+escape(password)+";H:false;;";
    }
    private static String escape(String value){return value==null?"":value.replace("\\","\\\\").replace(";","\\;").replace(",","\\,").replace(":","\\:").replace("\"","\\\"");}
    static class Snapshot {final String status,ssid,password,error;Snapshot(String a,String b,String c,String d){status=a;ssid=b;password=c;error=d;}}
    @android.annotation.TargetApi(26)
    static class Api26 {
        static void start(WifiManager wifi) {
            wifi.startLocalOnlyHotspot(new WifiManager.LocalOnlyHotspotCallback(){
                @Override public void onStarted(WifiManager.LocalOnlyHotspotReservation r){synchronized(HotspotManager.class){reservation=r;WifiConfiguration c=r.getWifiConfiguration();ssid=c==null?"":c.SSID;password=c==null?"":c.preSharedKey;status="started";error="";}}
                @Override public void onStopped(){synchronized(HotspotManager.class){reservation=null;status="stopped";error="Hotspot was stopped by Android";}}
                @Override public void onFailed(int reason){fail("LocalOnlyHotspot failed, reason="+reason);}
            },new Handler(Looper.getMainLooper()));
        }
    }
}
