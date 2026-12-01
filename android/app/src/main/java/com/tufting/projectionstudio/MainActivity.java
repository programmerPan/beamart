package com.tufting.projectionstudio;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.graphics.Color;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.TextView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;
import java.util.Locale;

public class MainActivity extends Activity {
    private WebView webView;
    private long lastBackPress = 0;
    private boolean startupUpdateChecked = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        immersive();
        if (android.os.Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 501);
        try { RugBeamService.start(this); } catch (Throwable ignored) {}
        int port = ServerManager.ensureStarted(this);
        if (port < 0) { showError("Local service could not start.\n本地服务无法启动，请重启投影仪。\n\n" + ServerManager.getError()); return; }
        ServerManager.clearImageSession();
        try {
            webView = new WebView(this);
            WebSettings s = webView.getSettings();
            s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setAllowFileAccess(false);
            s.setMediaPlaybackRequiresUserGesture(false); s.setCacheMode(WebSettings.LOAD_NO_CACHE);
            webView.setWebChromeClient(new WebChromeClient());
            webView.setWebViewClient(new WebViewClient() {
                @Override public void onReceivedError(WebView view, int code, String description, String failingUrl) {
                    if(failingUrl != null && failingUrl.contains("127.0.0.1")) showError("Projection page failed to load.\n投影页面加载失败。\n\n" + code + " · " + description + "\n" + failingUrl);
                }
            });
            webView.setFocusable(true); webView.setFocusableInTouchMode(true); webView.requestFocus();
            setContentView(webView);
            webView.loadUrl("http://127.0.0.1:" + port + "/projector.html");
            checkForUpdateOnLaunch();
        } catch (Throwable error) {
            showError("Android WebView is unavailable or outdated.\nPlease update Android System WebView.\n\nAndroid 网页组件不可用或版本过旧，请升级系统 WebView。\n\n" + error.getClass().getSimpleName());
        }
    }

    private void checkForUpdateOnLaunch() {
        if(startupUpdateChecked || !hasInternetConnection()) return;
        startupUpdateChecked = true;
        UpdateManager.checkForStartup((available, code, name, notes) -> runOnUiThread(() -> {
            if(available && !UpdateManager.isSkipped(code) && !isFinishing()) showUpdateDialog(code, name, notes);
        }));
    }

    private boolean hasInternetConnection() {
        try {
            android.net.ConnectivityManager cm=(android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
            android.net.NetworkInfo info=cm==null?null:cm.getActiveNetworkInfo();
            return info!=null&&info.isConnected();
        } catch(Throwable ignored) { return false; }
    }

    private boolean chinese(){return Locale.getDefault().getLanguage().toLowerCase().startsWith("zh");}

    private void showUpdateDialog(int code, String version, String notes) {
        boolean zh=chinese();
        String body=(zh?"发现新版本 ":"A new version is available: ")+version;
        if(notes!=null&&!notes.trim().isEmpty())body+="\n\n"+notes.trim();
        LinearLayout content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24),dp(18),dp(24),dp(18));
        content.setBackgroundColor(Color.rgb(20,23,28));

        TextView title=new TextView(this);
        title.setText(zh?"软件更新":"Software Update");
        title.setTextColor(Color.WHITE);title.setTextSize(22);title.setTypeface(null,1);title.setIncludeFontPadding(false);
        content.addView(title,new LinearLayout.LayoutParams(-1,-2));

        TextView messageView=new TextView(this);
        messageView.setText(body);messageView.setTextColor(Color.rgb(215,220,226));messageView.setTextSize(15);messageView.setIncludeFontPadding(false);
        messageView.setMaxLines(3);messageView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams messageParams=new LinearLayout.LayoutParams(-1,-2);messageParams.setMargins(0,dp(8),0,dp(10));
        content.addView(messageView,messageParams);

        Button update=updateChoiceButton(zh?"立即更新":"Update Now");
        Button later=updateChoiceButton(zh?"稍后提醒":"Remind Me Later");
        Button skip=updateChoiceButton(zh?"跳过此版本":"Skip This Version");
        update.setId(View.generateViewId());later.setId(View.generateViewId());skip.setId(View.generateViewId());
        update.setNextFocusDownId(later.getId());later.setNextFocusUpId(update.getId());later.setNextFocusDownId(skip.getId());skip.setNextFocusUpId(later.getId());
        content.addView(update,choiceLayout());content.addView(later,choiceLayout());content.addView(skip,choiceLayout());

        AlertDialog dialog=new AlertDialog.Builder(this).setView(content).setCancelable(true).create();
        update.setOnClickListener(v->{dialog.dismiss();downloadAndInstall();});
        later.setOnClickListener(v->dialog.dismiss());
        skip.setOnClickListener(v->{UpdateManager.skipVersion(code);dialog.dismiss();});
        dialog.setOnShowListener(ignored->{
            if(dialog.getWindow()!=null){DisplayMetrics metrics=getResources().getDisplayMetrics();int width=Math.min(dp(620),metrics.widthPixels-dp(40));dialog.getWindow().setLayout(width,WindowManager.LayoutParams.WRAP_CONTENT);}
            handler.postDelayed(()->{update.requestFocus();applyChoiceState(update,true);},250);
        });
        dialog.show();
    }

    private Button updateChoiceButton(String label){
        Button button=new Button(this);
        button.setTag(label);button.setText(label);button.setTextColor(Color.WHITE);button.setTextSize(17);button.setAllCaps(false);
        button.setSingleLine(true);button.setEllipsize(TextUtils.TruncateAt.END);button.setIncludeFontPadding(false);
        button.setPadding(dp(16),0,dp(16),0);
        button.setFocusable(true);button.setFocusableInTouchMode(true);button.setMinHeight(dp(48));
        if(android.os.Build.VERSION.SDK_INT>=21)button.setBackgroundTintList(null);
        applyChoiceState(button,false);
        button.setOnFocusChangeListener((view,focused)->applyChoiceState((Button)view,focused));
        button.setOnKeyListener((view,key,event)->{
            if(event.getAction()==KeyEvent.ACTION_UP&&(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_NUMPAD_ENTER)){view.performClick();return true;}
            return false;
        });
        return button;
    }

    private void applyChoiceState(Button button,boolean focused){
        String label=String.valueOf(button.getTag());button.setText(focused?"▶  "+label:label);
        button.setTypeface(null,focused?1:0);button.setScaleX(1f);button.setScaleY(1f);
        GradientDrawable background=new GradientDrawable();background.setCornerRadius(dp(10));
        background.setColor(focused?Color.rgb(255,91,62):Color.rgb(43,48,57));
        background.setStroke(dp(focused?4:2),focused?Color.WHITE:Color.rgb(115,124,138));
        button.setBackground(background);button.setTextColor(Color.WHITE);
    }

    private LinearLayout.LayoutParams choiceLayout(){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(50));p.setMargins(0,dp(3),0,dp(3));return p;}
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}

    private void downloadAndInstall() {
        boolean zh=chinese();
        ProgressDialog dialog=new ProgressDialog(this);
        dialog.setTitle(zh?"正在更新":"Updating");
        dialog.setMessage(zh?"正在下载更新包…":"Downloading update…");
        dialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        dialog.setMax(100);dialog.setCancelable(false);dialog.show();
        UpdateManager.download();
        Runnable poll=new Runnable(){@Override public void run(){
            if(isFinishing()){dialog.dismiss();return;}
            dialog.setProgress(UpdateManager.progress());
            if(UpdateManager.isOnlineUpdatePhase("ready")){
                dialog.dismiss();UpdateManager.install();
            }else if(UpdateManager.isOnlineUpdatePhase("failed")){
                dialog.dismiss();new AlertDialog.Builder(MainActivity.this).setTitle(zh?"更新失败":"Update Failed").setMessage(zh?"请检查网络后重试。":"Please check the network and try again.").setPositiveButton(zh?"确定":"OK",null).show();
            }else handler.postDelayed(this,500);
        }};
        handler.postDelayed(poll,300);
    }

    private void showError(String message) {
        runOnUiThread(() -> {
            TextView error = new TextView(this);
            error.setText("RugBeam Studio\n\n" + message + "\n\nPress BACK twice to exit / 连按两次返回键退出");
            error.setTextColor(Color.WHITE); error.setBackgroundColor(Color.rgb(13, 15, 18));
            error.setTextSize(20); error.setGravity(Gravity.CENTER); error.setPadding(48, 48, 48, 48);
            setContentView(error);
        });
    }

    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
    public void openHotspotSettings() { try { startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS)); } catch(Exception ignored) {} }
    @Override public void onWindowFocusChanged(boolean focus) { super.onWindowFocusChanged(focus); if(focus) immersive(); }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if(requestCode==501 && results.length>0 && results[0]==PackageManager.PERMISSION_GRANTED) NetworkModeManager.apply(this);
        else if(requestCode==501) Toast.makeText(this,"Wi-Fi hotspot permission was denied / 热点权限被拒绝",Toast.LENGTH_LONG).show();
    }
    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) {
            if (event.getRepeatCount() > 0) return true;
            if (webView != null) webView.evaluateJavascript("window.handleAndroidBack?window.handleAndroidBack():'exit'", result -> {
                if (result != null && result.contains("connection")) {
                    lastBackPress = 0;
                    Toast.makeText(this, "Connection page / 已返回连接页面", Toast.LENGTH_SHORT).show();
                } else confirmExit();
            });
            else confirmExit();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
    private void confirmExit() {
        long now = System.currentTimeMillis();
        if (now - lastBackPress < 2000) finish();
        else {
            lastBackPress = now;
            Toast.makeText(this, "Press BACK again to exit / 再按一次返回键退出", Toast.LENGTH_SHORT).show();
        }
    }
    @Override protected void onResume() {
        super.onResume();
        try { RugBeamService.start(this); } catch (Throwable ignored) {}
        if (webView != null) {
            webView.onResume();
            String url = webView.getUrl();
            int port = ServerManager.ensureStarted(this);
            if (port > 0 && (url == null || url.equals("about:blank"))) webView.loadUrl("http://127.0.0.1:" + port + "/projector.html");
        }
    }
    @Override protected void onPause() { if(webView != null) webView.onPause(); super.onPause(); }
    @Override protected void onDestroy() { if(webView != null) { webView.stopLoading(); webView.loadUrl("about:blank"); webView.destroy(); webView=null; } super.onDestroy(); }
}
