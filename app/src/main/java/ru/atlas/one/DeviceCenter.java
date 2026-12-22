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
public final class DeviceCenter extends ru.tools.BackActivity {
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
        OnePalette palette=new OnePalette(this);palette.apply(this);
        final String appearance=palette.light?"day":palette.window==android.graphics.Color.BLACK?"oled":"night";
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(palette.window);
        if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Insets edges=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(edges.left,edges.top,edges.right,edges.bottom);return i;
        });
        setContentView(root);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        int gutter=Design.dp(this,14),gap=Design.dp(this,8);
        header.setPadding(gutter,gap,gutter,gap);
        header.addView(Design.back(this,palette,this::finish));
        TextView name=new TextView(this);name.setText("Центр устройств");name.setTextSize(22);
        name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);name.setTextColor(palette.ink);
        header.addView(name,new LinearLayout.LayoutParams(0,-2,1));root.addView(header,-1,-2);
        LinearLayout toolbar=new LinearLayout(this);toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(gutter,0,gutter,0);
        String[] labels={"QR с ПК","Без ПК"};
        for(int i=0;i<labels.length;i++){
            boolean phone=i==1;
            TextView item=new TextView(this);item.setText(labels[i]);item.setTextSize(15);item.setGravity(Gravity.CENTER);
            item.setPadding(gap,gap,gap,gap);item.setMinHeight(Design.dp(this,52));item.setTextColor(palette.ink);item.setFocusable(true);
            item.setCompoundDrawablesRelative(Design.glyph(this,phone?R.drawable.atlas_devices:R.drawable.wifi_qr,palette.accent,21),null,null,null);
            item.setCompoundDrawablePadding(gap);
            item.setBackground(Design.action(this,palette.card,palette.edge,palette.accent,16));
            item.setOnClickListener(v->{if(phone)startActivity(new Intent(this,Peer.class));else scan();});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
            if(phone)lp.setMarginStart(gap);toolbar.addView(item,lp);
        }
        root.addView(toolbar,-1,-2);
        TextView help=new TextView(this);help.setText("Способы связи и история показов");
        help.setMinHeight(Design.dp(this,48));help.setGravity(Gravity.CENTER);help.setTextColor(palette.accent);
        help.setFocusable(true);help.setOnClickListener(v->connectionInfo());root.addView(help,-1,-2);
        TextView rules=new TextView(this);rules.setText("Сценарии на телефоне");rules.setGravity(Gravity.CENTER_VERTICAL);
        rules.setTextSize(16);rules.setMinHeight(Design.dp(this,52));rules.setTextColor(palette.ink);rules.setFocusable(true);
        rules.setBackground(Design.banner(this,palette,palette.accent));rules.setPadding(gutter,gap,gutter,gap);
        rules.setCompoundDrawablesRelative(Design.glyph(this,R.drawable.bt_clock,palette.accent,22),null,
            Design.glyph(this,R.drawable.bt_next,palette.accent,18),null);
        rules.setCompoundDrawablePadding(gap);
        rules.setOnClickListener(v->startActivity(new android.content.Intent(this,RulesPage.class)));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(gutter,gap,gutter,gap);root.addView(rules,lp);
        try{
            browser=new WebView(this);
            browser.setBackgroundColor(palette.window);browser.setSaveEnabled(false);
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
                        InputStream data=getAssets().open("center/"+name);
                        if(name.equals("index.html")){
                            // Only the locally packaged document gets one of three constant theme names.
                            try(InputStream in=data;ByteArrayOutputStream out=new ByteArrayOutputStream()){
                                byte[] buffer=new byte[4096];int n;
                                while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
                                String html=out.toString("UTF-8").replace("<html ","<html data-atlas='"+appearance+"' ");
                                data=new ByteArrayInputStream(html.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                            }
                        }
                        return new WebResourceResponse(mime,"utf-8",data);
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
            TextView error=new TextView(this);error.setTextColor(palette.ink);error.setTextSize(16);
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
    private void connectionInfo(){
        SharedPreferences prefs=getSharedPreferences("cast.usage",0);
        boolean enabled=prefs.getBoolean("enabled",false);
        String help="Два телефона • Android 8+, общая сеть Wi-Fi с IPv4, камера для QR и системное разрешение на показ. "+
            (android.os.Build.VERSION.SDK_INT<29?"На этом устройстве недоступен звук приложений. Нужен Android 10+.":"Звук доступен с Android 10, если исходное приложение разрешает захват.")+
            "\n\nПК • Android 8+, USB с отладкой ADB, обратный туннель на порт 8765 и панель на ПК. Общая сеть Wi-Fi не нужна. Для панели нужен Android System WebView."+
            "\n\nИстория отправителя • "+(enabled?"включена":"выключена")+". До десяти записей. Объём учитывает только кадры и звук.\n"+prefs.getString("log","");
        new ru.tools.FieldDialog(this).setTitle("Подключение и история").setMessage(help)
            .setPositiveButton("Закрыть",null)
            .setNeutralButton(enabled?"Отключить и стереть":"Включить историю",(d,k)->{
                prefs.edit().putBoolean("enabled",!enabled).remove("log").apply();connectionInfo();
            }).show();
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
    @Override public void navigateBack(){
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
