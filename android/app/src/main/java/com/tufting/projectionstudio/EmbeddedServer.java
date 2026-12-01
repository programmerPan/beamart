package com.tufting.projectionstudio;

import android.content.Context;
import android.content.res.AssetManager;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import fi.iki.elonen.NanoHTTPD;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class EmbeddedServer extends NanoHTTPD {
    private final Context context; private final AssetManager assets; private final Gson gson = new Gson(); private final int localPort;
    private final File imageFile; private String imageMime = "image/png";
    private JsonObject state; private final long startedAt=System.currentTimeMillis(); private long requestCount=0;

    public EmbeddedServer(Context context, int port) {
        super("0.0.0.0", port); this.localPort=port; this.context=context.getApplicationContext(); assets=context.getAssets(); imageFile=new File(context.getFilesDir(), "source-image");UpdateManager.init(this.context);NetworkModeManager.init(this.context);
            state=gson.fromJson("{\"language\":\"en\",\"mode\":\"original\",\"colors\":6,\"brightness\":100,\"contrast\":100,\"lineWidth\":2,\"flipX\":false,\"flipY\":false,\"rotation\":0,\"scale\":0.75,\"x\":0,\"y\":0,\"widthCm\":21,\"heightCm\":29.7,\"paperPreset\":\"A4\",\"pxPerCm\":10,\"lockRatio\":true,\"grid\":false,\"gridSizeCm\":10,\"corners\":[{\"x\":0,\"y\":0},{\"x\":1,\"y\":0},{\"x\":1,\"y\":1},{\"x\":0,\"y\":1}],\"revision\":0,\"imageRevision\":0}",JsonObject.class);
    }

    public synchronized void clearImageSession() {
        if (imageFile.exists()) imageFile.delete();
        state.addProperty("imageRevision", state.get("imageRevision").getAsInt() + 1);
        state.addProperty("revision", state.get("revision").getAsInt() + 1);
        state.addProperty("x", 0); state.addProperty("y", 0);
        state.addProperty("scale", 0.75); state.addProperty("rotation", 0);
        state.addProperty("flipX", false); state.addProperty("flipY", false);
        state.add("corners", gson.fromJson("[{\"x\":0,\"y\":0},{\"x\":1,\"y\":0},{\"x\":1,\"y\":1},{\"x\":0,\"y\":1}]", com.google.gson.JsonArray.class));
    }

    @Override public Response serve(IHTTPSession session) {
        try {
            requestCount++;
            String uri=session.getUri(); Method method=session.getMethod();
            if(uri.equals("/health")) return json("{\"ok\":true,\"port\":"+localPort+",\"uptimeMs\":"+(System.currentTimeMillis()-startedAt)+",\"requestCount\":"+requestCount+",\"url\":"+gson.toJson(deviceUrl())+",\"urls\":"+gson.toJson(deviceUrls())+"}");
            if(uri.equals("/api/info")) return json("{\"name\":\"BeamArt\",\"platform\":\"android\",\"url\":"+gson.toJson(deviceUrl())+",\"urls\":"+gson.toJson(deviceUrls())+"}");
            if(uri.equals("/api/state") && method==Method.GET) return json(gson.toJson(state));
            if(uri.equals("/api/state") && method==Method.POST) { Map<String,String> files=new HashMap<>();session.parseBody(files);JsonObject patch=gson.fromJson(files.getOrDefault("postData","{}"),JsonObject.class);synchronized(this){for(String k:patch.keySet())state.add(k,patch.get(k));state.addProperty("revision",state.get("revision").getAsInt()+1);}return json(gson.toJson(state)); }
            if(uri.equals("/api/events")) { Response r=newFixedLengthResponse(Response.Status.OK,"text/event-stream","data: "+gson.toJson(state)+"\n\n");r.addHeader("Cache-Control","no-cache");return r; }
            if(uri.equals("/api/image") && method==Method.PUT) { String type=session.getHeaders().getOrDefault("content-type","");if(!type.matches("image/(png|jpeg|webp).*"))return jsonError(Response.Status.UNSUPPORTED_MEDIA_TYPE,"Only JPG, PNG and WebP are supported");Map<String,String> files=new HashMap<>();session.parseBody(files);String src=files.get("content");if(src==null)return jsonError(Response.Status.BAD_REQUEST,"Missing image");copy(new FileInputStream(src),new FileOutputStream(imageFile));imageMime=type.split(";")[0];synchronized(this){state.addProperty("imageRevision",state.get("imageRevision").getAsInt()+1);state.addProperty("revision",state.get("revision").getAsInt()+1);}return json("{\"ok\":true,\"imageRevision\":"+state.get("imageRevision")+"}"); }
            if(uri.equals("/api/image") && method==Method.GET) { if(!imageFile.exists())return jsonError(Response.Status.NOT_FOUND,"No image uploaded");return newChunkedResponse(Response.Status.OK,imageMime,new FileInputStream(imageFile)); }
            if(uri.equals("/api/qr")) return newFixedLengthResponse(Response.Status.OK,"image/svg+xml",qrSvg(deviceUrl()));
            if(uri.equals("/api/wifi-qr")) {String payload=HotspotManager.wifiQrPayload();if(payload.length()==0)return jsonError(Response.Status.NOT_FOUND,"Hotspot credentials are not ready");return newFixedLengthResponse(Response.Status.OK,"image/svg+xml",qrSvg(payload));}
            if(uri.equals("/api/hotspot") && method==Method.GET) return json(HotspotManager.json());
            if(uri.equals("/api/hotspot") && method==Method.POST) {HotspotManager.start(context);return json(HotspotManager.json());}
            if(uri.equals("/api/network") && method==Method.GET) return json(NetworkModeManager.json());
            if(uri.equals("/api/network/mode") && method==Method.POST) {Map<String,String> files=new HashMap<>();session.parseBody(files);JsonObject body=gson.fromJson(files.getOrDefault("postData","{}"),JsonObject.class);try{NetworkModeManager.setMode(body.get("mode").getAsString());return json(NetworkModeManager.json());}catch(Exception e){return jsonError(Response.Status.BAD_REQUEST,e.getMessage());}}
            if(uri.equals("/api/update") && method==Method.GET) return json(UpdateManager.status());
            if(uri.equals("/api/update/config") && method==Method.POST) {Map<String,String> files=new HashMap<>();session.parseBody(files);JsonObject body=gson.fromJson(files.getOrDefault("postData","{}"),JsonObject.class);String url=body.has("manifestUrl")?body.get("manifestUrl").getAsString():"";if(!url.startsWith("https://"))return jsonError(Response.Status.BAD_REQUEST,"HTTPS update URL required");UpdateManager.setUrl(url);return json(UpdateManager.status());}
            if(uri.equals("/api/update/check") && method==Method.POST) {UpdateManager.check();return json(UpdateManager.status());}
            if(uri.equals("/api/update/download") && method==Method.POST) {UpdateManager.download();return json(UpdateManager.status());}
            if(uri.equals("/api/update/install") && method==Method.POST) {UpdateManager.install();return json(UpdateManager.status());}
            if(isCaptivePortalProbe(uri)) return redirectToStudio();
            return asset(uri.equals("/")?"index.html":uri.substring(1));
        } catch(Exception e) { return jsonError(Response.Status.INTERNAL_ERROR,e.getMessage()); }
    }

    private Response asset(String path) throws IOException { if(path.contains(".."))return jsonError(Response.Status.FORBIDDEN,"Forbidden");InputStream in=assets.open(path);String mime=path.endsWith(".html")?"text/html":path.endsWith(".js")?"text/javascript":path.endsWith(".css")?"text/css":"application/octet-stream";Response r=newChunkedResponse(Response.Status.OK,mime+"; charset=utf-8",in);r.addHeader("Cache-Control","no-store, no-cache, must-revalidate");r.addHeader("Pragma","no-cache");return r; }
    private Response json(String s){Response r=newFixedLengthResponse(Response.Status.OK,"application/json; charset=utf-8",s);r.addHeader("Cache-Control","no-store");return r;}
    private Response jsonError(Response.Status status,String message){return newFixedLengthResponse(status,"application/json; charset=utf-8","{\"error\":"+gson.toJson(message)+"}");}
    private void copy(InputStream in,OutputStream out)throws IOException{try(in;out){byte[]b=new byte[8192];int n;while((n=in.read(b))>0)out.write(b,0,n);}}
    private static class AddressCandidate { String ip; int score; AddressCandidate(String ip,int score){this.ip=ip;this.score=score;} }
    private String activeNetworkIpv4(){
        try {
            ConnectivityManager cm=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network active=cm==null?null:cm.getActiveNetwork();
            LinkProperties links=active==null?null:cm.getLinkProperties(active);
            if(links!=null)for(LinkAddress link:links.getLinkAddresses()){
                InetAddress address=link.getAddress();
                if(address instanceof Inet4Address&&!address.isLoopbackAddress())return address.getHostAddress();
            }
        } catch(Throwable ignored) {}
        try {
            WifiManager wm=(WifiManager)context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            WifiInfo info=wm==null?null:wm.getConnectionInfo();
            int value=info==null?0:info.getIpAddress();
            if(value!=0)return (value&255)+"."+((value>>8)&255)+"."+((value>>16)&255)+"."+((value>>24)&255);
        } catch(Throwable ignored) {}
        return "";
    }
    private List<String> deviceUrls(){
        List<AddressCandidate> found=new ArrayList<>();
        String active=HotspotManager.isStarted()?"":activeNetworkIpv4();
        if(active.length()>0)found.add(new AddressCandidate(active,1000));
        try {
            for(NetworkInterface ni:Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if(!ni.isUp()||ni.isLoopback())continue;
                String name=ni.getName().toLowerCase(Locale.US);
                for(InetAddress a:Collections.list(ni.getInetAddresses())) {
                    if(a.isLoopbackAddress()||!(a instanceof Inet4Address))continue;
                    String ip=a.getHostAddress(); int score=0;
                    if(a.isSiteLocalAddress())score+=20;
                    boolean hotspotInterface=name.contains("ap")||name.contains("softap")||name.contains("swlan")||name.equals("wlan1");
                    if(HotspotManager.isStarted()){
                        if(ip.endsWith(".1"))score+=120;
                        if(ip.startsWith("192.168.43.")||ip.startsWith("192.168.4.")||ip.startsWith("192.168.137."))score+=80;
                        if(hotspotInterface)score+=100;
                    } else if(hotspotInterface)score-=200;
                    if(name.equals("wlan0"))score+=40;
                    if(name.contains("eth"))score+=10;
                    found.add(new AddressCandidate(ip,score));
                }
            }
        } catch(Exception ignored) {}
        Collections.sort(found,(a,b)->Integer.compare(b.score,a.score));
        LinkedHashSet<String> unique=new LinkedHashSet<>();for(AddressCandidate c:found)unique.add("http://"+c.ip+":"+localPort);
        List<String> urls=new ArrayList<>(unique);
        if(urls.isEmpty())urls.add("http://192.168.43.1:"+localPort);
        return urls;
    }
    private String deviceUrl(){return deviceUrls().get(0);}
    private boolean isCaptivePortalProbe(String uri){return uri.equals("/generate_204")||uri.equals("/gen_204")||uri.equals("/hotspot-detect.html")||uri.equals("/library/test/success.html")||uri.equals("/connecttest.txt")||uri.equals("/ncsi.txt");}
    private Response redirectToStudio(){Response r=newFixedLengthResponse(Response.Status.REDIRECT,"text/html","<html><body>Open RugBeam Studio</body></html>");r.addHeader("Location",deviceUrl()+"/");r.addHeader("Cache-Control","no-store");return r;}
    private String qrSvg(String text)throws Exception{BitMatrix m=new QRCodeWriter().encode(text,BarcodeFormat.QR_CODE,0,0);StringBuilder d=new StringBuilder();for(int y=0;y<m.getHeight();y++)for(int x=0;x<m.getWidth();x++)if(m.get(x,y))d.append("M").append(x).append(" ").append(y).append("h1v1h-1z");return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 "+m.getWidth()+" "+m.getHeight()+"\"><rect width=\"100%\" height=\"100%\" fill=\"white\"/><path d=\""+d+"\" fill=\"#111\"/></svg>";}
}
