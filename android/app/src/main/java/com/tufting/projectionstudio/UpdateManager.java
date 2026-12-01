package com.tufting.projectionstudio;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.security.MessageDigest;

public final class UpdateManager {
    public interface CheckCallback { void onComplete(boolean updateAvailable, int versionCode, String versionName, String releaseNotes); }
    private static final Gson gson=new Gson();
    private static Context context;
    private static volatile String phase="idle",message="",availableVersion="",apkUrl="",expectedSha="";
    private static volatile int availableCode=0,progress=0;
    private static File apkFile;
    private UpdateManager(){}

    public static synchronized void init(Context c){context=c.getApplicationContext();apkFile=new File(context.getCacheDir(),"rugbeam-update.apk");}
    public static String getUrl(){String saved=context.getSharedPreferences("ota",0).getString("manifestUrl","");if(saved.length()==0||saved.equals("https://visworkai.com/rugbeam/android/stable.json")||saved.equals("https://update.rugbeam.com/android/stable.json"))return "https://update.visworkai.com/rugbeam/android/stable.json";return saved;}
    public static void setUrl(String url){context.getSharedPreferences("ota",0).edit().putString("manifestUrl",url.trim()).apply();phase="idle";message="";}
    public static String status(){JsonObject o=new JsonObject();o.addProperty("phase",phase);o.addProperty("message",message);o.addProperty("progress",progress);o.addProperty("versionCode",availableCode);o.addProperty("versionName",availableVersion);o.addProperty("manifestUrl",getUrl());o.addProperty("currentVersion",currentName());o.addProperty("currentVersionCode",currentCode());return gson.toJson(o);}
    public static boolean isOnlineUpdatePhase(String value){return phase.equals(value);}
    public static int progress(){return progress;}
    public static boolean isSkipped(int code){return code>0&&context.getSharedPreferences("ota",0).getInt("skippedVersionCode",0)==code;}
    public static void skipVersion(int code){if(code>0)context.getSharedPreferences("ota",0).edit().putInt("skippedVersionCode",code).apply();}
    public static synchronized void checkForStartup(CheckCallback callback){
        if(phase.equals("checking")||phase.equals("downloading"))return;
        phase="checking";message="";
        new Thread(()->{
            boolean available=false;int code=0;String name="",notes="";
            try{
                JsonObject m=gson.fromJson(readText(getUrl()),JsonObject.class);
                code=m.get("versionCode").getAsInt();
                if(code<=currentCode()){phase="latest";message="Already up to date";}
                else{
                    availableCode=code;availableVersion=m.get("versionName").getAsString();
                    apkUrl=m.get("apkUrl").getAsString();expectedSha=m.get("sha256").getAsString().replace(":","").toLowerCase();
                    notes=m.has("releaseNotes")?releaseNotes(m.get("releaseNotes")):"";
                    phase="available";message=notes;available=true;name=availableVersion;
                }
            }catch(Exception e){fail(e);}
            if(callback!=null)callback.onComplete(available,code,name,notes);
        },"RugBeam-startup-update-check").start();
    }
    public static synchronized void check(){if(phase.equals("checking")||phase.equals("downloading"))return;phase="checking";message="";new Thread(()->{try{JsonObject m=gson.fromJson(readText(getUrl()),JsonObject.class);int code=m.get("versionCode").getAsInt();if(code<=currentCode()){phase="latest";message="Already up to date";return;}availableCode=code;availableVersion=m.get("versionName").getAsString();apkUrl=m.get("apkUrl").getAsString();expectedSha=m.get("sha256").getAsString().replace(":","").toLowerCase();phase="available";message=m.has("releaseNotes")?m.get("releaseNotes").toString():"";}catch(Exception e){fail(e);}},"RugBeam-update-check").start();}
    public static synchronized void download(){if(!phase.equals("available")&&!phase.equals("failed"))return;phase="downloading";progress=0;new Thread(()->{try{HttpURLConnection c=open(apkUrl);long total=c.getContentLengthLong(),done=0;File tmp=new File(context.getCacheDir(),"rugbeam-update.tmp");try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(tmp)){byte[]b=new byte[32768];int n;while((n=in.read(b))>0){out.write(b,0,n);done+=n;if(total>0)progress=(int)Math.min(99,done*100/total);}}String actual=sha256(tmp);if(!actual.equalsIgnoreCase(expectedSha))throw new SecurityException("SHA-256 mismatch");verifyApk(tmp);if(apkFile.exists())apkFile.delete();if(!tmp.renameTo(apkFile))throw new IOException("Could not store update");progress=100;phase="ready";message="Update verified";}catch(Exception e){fail(e);}},"RugBeam-update-download").start();}
    public static synchronized void install(){try{if(!phase.equals("ready")||!apkFile.exists())throw new IOException("No verified update package");Uri uri=Uri.parse("content://"+context.getPackageName()+".updates/rugbeam-update.apk");Intent i=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_GRANT_READ_URI_PERMISSION);context.startActivity(i);phase="installing";}catch(Exception e){fail(e);}}
    private static void verifyApk(File f)throws Exception{PackageManager pm=context.getPackageManager();PackageInfo next=pm.getPackageArchiveInfo(f.getAbsolutePath(),PackageManager.GET_SIGNATURES);PackageInfo current=pm.getPackageInfo(context.getPackageName(),PackageManager.GET_SIGNATURES);if(next==null||!context.getPackageName().equals(next.packageName))throw new SecurityException("Package name mismatch");long nextCode=Build.VERSION.SDK_INT>=28?next.getLongVersionCode():next.versionCode;if(nextCode<=currentCode())throw new SecurityException("Update version is not newer");if(next.signatures==null||current.signatures==null||next.signatures.length==0||current.signatures.length==0||!sha256(next.signatures[0].toByteArray()).equals(sha256(current.signatures[0].toByteArray())))throw new SecurityException("Signing certificate mismatch");}
    private static HttpURLConnection open(String address)throws Exception{String clean=address==null?"":address.trim();if(clean.length()==0)throw new MalformedURLException("Update URL is empty");URL u=new URL(clean);if(!"https".equalsIgnoreCase(u.getProtocol()))throw new SecurityException("HTTPS is required");HttpURLConnection c=(HttpURLConnection)u.openConnection();c.setConnectTimeout(12000);c.setReadTimeout(30000);c.setInstanceFollowRedirects(true);c.setRequestProperty("User-Agent","BeamArt/"+currentName());int status=c.getResponseCode();if(!"https".equalsIgnoreCase(c.getURL().getProtocol()))throw new SecurityException("Insecure redirect rejected");if(status<200||status>=300)throw new IOException("HTTP "+status);return c;}
    private static String readText(String address)throws Exception{HttpURLConnection c=open(address);try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[]b=new byte[8192];int n;while((n=in.read(b))>0)out.write(b,0,n);return out.toString("UTF-8");}}
    private static String sha256(File f)throws Exception{try(InputStream in=new FileInputStream(f)){MessageDigest d=MessageDigest.getInstance("SHA-256");byte[]b=new byte[32768];int n;while((n=in.read(b))>0)d.update(b,0,n);return hex(d.digest());}}
    private static String sha256(byte[] data)throws Exception{return hex(MessageDigest.getInstance("SHA-256").digest(data));}
    private static String hex(byte[]b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format("%02x",v));return s.toString();}
    private static PackageInfo currentInfo()throws Exception{return context.getPackageManager().getPackageInfo(context.getPackageName(),0);}
    private static long currentCode(){try{PackageInfo p=currentInfo();return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;}catch(Exception e){return 0;}}
    private static String currentName(){try{return currentInfo().versionName;}catch(Exception e){return "unknown";}}
    private static String releaseNotes(com.google.gson.JsonElement value){
        if(value==null||value.isJsonNull())return "";
        if(value.isJsonPrimitive())return value.getAsString();
        if(value.isJsonArray()){StringBuilder out=new StringBuilder();for(com.google.gson.JsonElement item:value.getAsJsonArray()){if(out.length()>0)out.append("\n");out.append("• ").append(item.getAsString());}return out.toString();}
        return value.toString();
    }
    private static void fail(Exception e){phase="failed";message=e.getClass().getSimpleName()+": "+String.valueOf(e.getMessage());progress=0;}
}
