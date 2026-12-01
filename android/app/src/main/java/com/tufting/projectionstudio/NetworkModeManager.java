package com.tufting.projectionstudio;

import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkInfo;
import android.net.wifi.SupplicantState;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.content.SharedPreferences;
import com.google.gson.Gson;

public final class NetworkModeManager {
    private static Context context;
    private static final Handler handler=new Handler(Looper.getMainLooper());
    private static Runnable fallback;
    private NetworkModeManager(){}
    public static synchronized void init(Context c){context=c.getApplicationContext();SharedPreferences p=context.getSharedPreferences("network_mode",0);if(!p.getBoolean("smart_v2",false))p.edit().putString("mode","auto").putBoolean("smart_v2",true).apply();}
    public static String mode(){return context.getSharedPreferences("network_mode",0).getString("mode","auto");}
    public static boolean connected(){try{ConnectivityManager cm=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);if(cm!=null){NetworkInfo active=cm.getActiveNetworkInfo();if(active!=null&&active.isConnected())return true;for(Network n:cm.getAllNetworks()){NetworkInfo info=cm.getNetworkInfo(n);if(info!=null&&info.isConnected())return true;}}WifiManager wm=(WifiManager)context.getSystemService(Context.WIFI_SERVICE);WifiInfo wi=wm==null?null:wm.getConnectionInfo();return wi!=null&&wi.getNetworkId()!=-1&&wi.getSupplicantState()==SupplicantState.COMPLETED;}catch(Throwable e){return false;}}
    private static void cancelFallback(){if(fallback!=null){handler.removeCallbacks(fallback);fallback=null;}}
    public static synchronized void apply(Context c){init(c);String m=mode();if("hotspot".equals(m)){cancelFallback();HotspotManager.start(context);return;}if("lan".equals(m)){cancelFallback();HotspotManager.stop(context);return;}if(connected()){cancelFallback();HotspotManager.stop(context);return;}if(fallback!=null)return;HotspotManager.stop(context);HotspotManager.markChecking();fallback=()->{synchronized(NetworkModeManager.class){fallback=null;if(!"auto".equals(mode()))return;if(connected())HotspotManager.stop(context);else HotspotManager.start(context);}};handler.postDelayed(fallback,15000);}
    public static synchronized void setMode(String next){if(!"auto".equals(next)&&!"lan".equals(next)&&!"hotspot".equals(next))throw new IllegalArgumentException("Invalid network mode");context.getSharedPreferences("network_mode",0).edit().putString("mode",next).apply();apply(context);if("lan".equals(next)){try{context.startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}catch(Throwable ignored){}}}
    public static String json(){return new Gson().toJson(new Snapshot(mode(),connected()));}
    static class Snapshot {final String mode;final boolean connected;Snapshot(String m,boolean c){mode=m;connected=c;}}
}
