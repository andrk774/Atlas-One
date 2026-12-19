package ru.atlas.one;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.util.*;

/** Bundled control panel. No script bridge or file access. The PC exposes only its
 * authenticated API through a reverse ADB tunnel explicitly opened for this phone. */
public final class DeviceCenter extends Activity {
    static final String ORIGIN="http://127.0.0.1:8765";
    private WebView browser;
    private WifiScanner qr;
    private ValueCallback<Uri[]> pending;
    private static final int PICK=438;
    static boolean local(Uri u){
        return "http".equals(u.getScheme())&&"127.0.0.1:8765".equals(u.getEncodedAuthority());
    }
    static String asset(String path){
        if("/center".equals(path))return "index.html";
        if("/panel.js".equals(path)||"/panel.css".equals(path))return path.substring(1);
        return null;
    }
    private static WebResourceResponse blocked(){
        return new WebResourceResponse("text/plain","utf-8",403,"Local only",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ru.tools.SystemBars.colors(getWindow(),0xff0c1729,0xfff1f5fa);
        ru.tools.SystemBars.lightIconsOnDark(getWindow(),true,false);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(0xff0c1729);
        if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Insets edges=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(edges.left,edges.top,edges.right,edges.bottom);return i;
        });
        setContentView(root);
        TextView exit=new TextView(this);exit.setText("‹    Атлас One");exit.setTextSize(16);exit.setTextColor(0xff9beedc);
        float scale=getResources().getDisplayMetrics().density;
        exit.setPadding(Math.round(18*scale),0,0,0);exit.setMinHeight(Math.round(48*scale));
        exit.setGravity(Gravity.CENTER_VERTICAL);exit.setFocusable(true);exit.setOnClickListener(v->finish());
        exit.setText("‹  Атлас");
        LinearLayout toolbar=new LinearLayout(this);
        toolbar.addView(exit,new LinearLayout.LayoutParams(0,-2,1));
        for(String t:new String[]{"QR с ПК","Без ПК"}){
            TextView item=new TextView(this);item.setText(t);item.setTextSize(15);item.setGravity(Gravity.CENTER);
            item.setMinHeight(Math.round(48*scale));item.setTextColor(0xff9beedc);item.setFocusable(true);
            item.setOnClickListener(v->{if(t.equals("Без ПК"))startActivity(new Intent(this,Peer.class));else scan();});
            toolbar.addView(item,new LinearLayout.LayoutParams(0,-2,1));
        }
        root.addView(toolbar,-1,-2);
        TextView rules=new TextView(this);rules.setText("Сценарии на телефоне    ›");rules.setGravity(Gravity.CENTER);
        rules.setTextSize(16);rules.setMinHeight(Math.round(48*scale));rules.setTextColor(0xff9beedc);rules.setFocusable(true);
        rules.setOnClickListener(v->startActivity(new android.content.Intent(this,RulesPage.class)));root.addView(rules,-1,-2);
        try{
            browser=new WebView(this);
            browser.setBackgroundColor(0xfff1f5fa);browser.setSaveEnabled(false);
            browser.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
            WebSettings s=browser.getSettings();s.setJavaScriptEnabled(true);
            s.setAllowContentAccess(false);s.setAllowFileAccess(false);s.setDomStorageEnabled(false);
            s.setCacheMode(WebSettings.LOAD_NO_CACHE);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            browser.setWebViewClient(new WebViewClient(){
                @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
                @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
                    Uri u=r.getUrl();if(!local(u))return blocked();
                    String path=u.getEncodedPath();
                    if("POST".equals(r.getMethod())&&"/api".equals(path)&&!r.isForMainFrame())return null;
                    String name=asset(path);
                    if(name==null||!"GET".equals(r.getMethod()))return blocked();
                    try{
                        String mime=name.endsWith("css")?"text/css":name.endsWith("js")?"application/javascript":"text/html";
                        return new WebResourceResponse(mime,"utf-8",getAssets().open("center/"+name));
                    }catch(IOException e){return blocked();}
                }
            });
            browser.setWebChromeClient(new WebChromeClient(){
                @Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> cb,FileChooserParams params){
                    if(pending!=null||!(ORIGIN+"/center").equals(v.getUrl()))return false;
                    Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                    pending=cb;
                    try{startActivityForResult(pick,PICK);}
                    catch(ActivityNotFoundException e){pending=null;cb.onReceiveValue(null);}
                    return true;
                }
            });
            root.addView(browser,new LinearLayout.LayoutParams(-1,0,1));
            browser.loadUrl(ORIGIN+"/center");
        }catch(RuntimeException unavailable){
            TextView error=new TextView(this);error.setTextColor(0xffffffff);error.setTextSize(16);
            error.setText("Для панели нужен Android System WebView. Установите или обновите его и откройте раздел снова.");
            root.addView(error);
        }
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code!=PICK||pending==null)return;
        Uri u=result==RESULT_OK&&data!=null?data.getData():null;
        pending.onReceiveValue(u!=null&&"content".equals(u.getScheme())?new Uri[]{u}:null);pending=null;
    }
    private void scan(){
        if(checkSelfPermission(android.Manifest.permission.CAMERA)!=0){requestPermissions(new String[]{android.Manifest.permission.CAMERA},71);return;}
        qr=new WifiScanner(this,"QR с компьютера",s->{
            if(browser!=null&&s.matches("[0-9]{8}")&&(ORIGIN+"/center").equals(browser.getUrl())){
                browser.evaluateJavascript("(function(){if(document.getElementById('entry').hidden)return;document.getElementById('code').value='"+s+"';document.querySelector('#login button').click();})()",null);
            }else Toast.makeText(this,"Нужен одноразовый код с ПК",Toast.LENGTH_LONG).show();
        });qr.show();
    }
    public void onRequestPermissionsResult(int r,String[] a,int[] b){super.onRequestPermissionsResult(r,a,b);if(r==71&&b.length>0&&b[0]==0)scan();}
    @Override public void onBackPressed(){
        if(browser==null){finish();return;}
        browser.evaluateJavascript("window.atlasBack ? window.atlasBack() : false",v->{if(!"true".equals(v))finish();});
    }
    @Override protected void onPause(){if(browser!=null)browser.onPause();super.onPause();}
    @Override protected void onResume(){super.onResume();if(browser!=null)browser.onResume();}
    @Override protected void onDestroy(){
        if(qr!=null)qr.close();
        if(pending!=null){pending.onReceiveValue(null);pending=null;}
        if(browser!=null){if(browser.getParent() instanceof ViewGroup)((ViewGroup)browser.getParent()).removeView(browser);
            browser.stopLoading();browser.destroy();browser=null;}
        super.onDestroy();
    }
}
