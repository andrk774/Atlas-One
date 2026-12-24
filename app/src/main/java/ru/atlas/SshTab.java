package ru.atlas;

import android.annotation.SuppressLint;
import android.webkit.*;
import android.graphics.Color;
import android.widget.TextView;
import android.net.Uri;
import com.jcraft.jsch.*;
import java.io.*;
import java.util.Base64;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;

final class SshTab {
    static final String ORIGIN="https://atlas.invalid/";
    final String id;
    String name;
    final FilesActivity h;
    final SshDesk desk;
    final WebView web;
    final TextView status;
    final CountDownLatch loaded=new CountDownLatch(1);
    final Semaphore budget=new Semaphore(8);
    final ThreadPoolExecutor writes=new ThreadPoolExecutor(1,1,0L,TimeUnit.SECONDS,new ArrayBlockingQueue<>(128));
    volatile boolean closed,demo;
    volatile Session session;
    volatile ChannelShell channel;
    volatile OutputStream output;
    volatile int cols=80,rows=24;
    Thread reader;
    @SuppressLint("SetJavaScriptEnabled")
    SshTab(SshDesk d,String key,String title){
        desk=d;h=d.h;id=key;name=title;
        status=h.text("Подключение…",13,h.ACCENT);
        web=new WebView(h);web.setBackgroundColor(h.BG);
        web.setSaveEnabled(false);web.setSaveFromParentEnabled(false);
        web.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        WebSettings s=web.getSettings();
        s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setJavaScriptEnabled(true);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){return true;}
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest req){
                String url=req.getUrl().toString();
                if(url.startsWith(ORIGIN)){
                    String path=url.substring(ORIGIN.length());
                    if(path.matches("index[.]html|xterm[.]css|xterm[.]js|addon-fit[.]js|client[.]js")){
                        String type=path.endsWith(".js")?"application/javascript":path.endsWith(".css")?"text/css":"text/html";
                        try{return new WebResourceResponse(type,"utf-8",h.getAssets().open("console/"+path));}catch(IOException ignored){}
                    }
                }
                return new WebResourceResponse("text/plain","utf-8",new ByteArrayInputStream(new byte[0]));
            }
        });
        web.addJavascriptInterface(this,"Bridge");
        web.loadUrl(ORIGIN+"index.html");
    }
    void js(String code){if(!closed)web.evaluateJavascript(code,null);}
    void post(Runnable r){h.runOnUiThread(()->{if(!closed&&!h.isDestroyed())r.run();});}
    void theme(){js("theme("+desk.prefs.getInt("palette",0)+","+desk.prefs.getInt("font",14)+")");}
    void showDemo(){
        status.setText("Локальная проверка • без подключения");
        js("demoMode()");
        android.util.Log.i("AtlasConsole","Local terminal initialized");
    }
    @JavascriptInterface public void ready(){post(()->{theme();loaded.countDown();if(demo)showDemo();});}
    @JavascriptInterface public void ack(){budget.release();}
    @JavascriptInterface public void resize(int x,int y){
        if(x<1||x>1000||y<1||y>500)return;
        cols=x;rows=y;
        enqueue(()->{ChannelShell ch=channel;if(ch!=null&&ch.isConnected())ch.setPtySize(cols,rows,0,0);});
    }
    void enqueue(Runnable r){
        if(closed||writes.isShutdown())return;
        try{writes.execute(r);}catch(RejectedExecutionException e){post(()->status.setText("Очередь ввода заполнена"));}
    }
    static String clipboardLine(String value){
        if(value==null||value.length()>4096)return "";
        return value.replaceAll("[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}]"," ");
    }
    private boolean pasting;
    @JavascriptInterface public void paste(String text){
        String line=clipboardLine(text);
        post(()->{
            if(pasting||desk.current!=this||h.isFinishing()||desk.dialog==null||!desk.dialog.isShowing())return;
            if(line.trim().isEmpty()){h.toast("Нужен текст до 4096 символов");return;}
            android.app.AlertDialog prompt=new ru.tools.FieldDialog(h).setTitle("Вставить без Enter")
                .setMessage(line).setNegativeButton("Отмена",null)
                .setPositiveButton("Вставить",(d,n)->{
                    if(!closed&&desk.current==this&&desk.dialog!=null&&desk.dialog.isShowing())send(line);
                }).create();
            prompt.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
            prompt.setOnDismissListener(v->pasting=false);pasting=true;prompt.show();
        });
    }
    @JavascriptInterface public void send(String value){
        if(value==null||value.length()>65536)return;
        if(demo){String b64=Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));post(()->js("echoDemo('"+b64+"')"));return;}
        if(output==null)return;
        enqueue(()->{
            OutputStream out=output;
            if(out==null)return;
            try{out.write(value.getBytes(StandardCharsets.UTF_8));out.flush();}
            catch(IOException ex){post(()->status.setText("Связь прервана"));disconnect();}
        });
    }
    void start(Server server){
        if(server==null){
            demo=true;
            status.setText("Демо • ожидание WebView");
            web.postDelayed(()->{if(!closed&&loaded.getCount()>0)status.setText("Обновите Android System WebView");},25000);
            if(loaded.getCount()==0)showDemo();
            return;
        }
        reader=new Thread(()->{
            String end="Сеанс завершён";
            try{
                if(!loaded.await(25,TimeUnit.SECONDS)){end="Обновите Android System WebView";return;}
                if(closed)return;
                Session s=server.newSession();session=s;
                if(closed)return;
                s.connect(15000);s.setServerAliveInterval(30000);s.setServerAliveCountMax(3);
                if(closed)return;
                ChannelShell ch=(ChannelShell)s.openChannel("shell");channel=ch;
                ch.setPtyType("xterm-256color",cols,rows,0,0);
                InputStream in=ch.getInputStream();OutputStream out=ch.getOutputStream();
                ch.connect(12000);output=out;
                String connected="●  "+server.user+"@"+server.base.getHost();
                post(()->status.setText(connected));
                byte[] buf=new byte[8192];
                for(int n;!closed&&(n=in.read(buf))>=0;){
                    if(n==0)continue;
                    if(!budget.tryAcquire(45,TimeUnit.SECONDS)){end="Терминал не отвечает";break;}
                    String encoded=Base64.getEncoder().encodeToString(java.util.Arrays.copyOf(buf,n));
                    post(()->js("incoming('"+encoded+"')"));
                }
            }catch(InterruptedException ex){Thread.currentThread().interrupt();}
            catch(Exception ex){
                String message=String.valueOf(ex.getMessage()).toLowerCase(java.util.Locale.ROOT);
                end=message.contains("hostkey")||message.contains("host key")?"Ключ сервера не совпал":message.contains("auth")?"Ошибка входа":"Нет соединения. Проверьте сервер и ключ";
            }finally{
                disconnect();writes.shutdownNow();
                String text=end;post(()->status.setText(text));
            }
        },"Atlas SSH");
        reader.start();
    }
    void disconnect(){
        output=null;Session s=session;if(s!=null)s.disconnect();session=null;channel=null;
    }
    void close(){
        desk.histories.remove(this);closed=true;loaded.countDown();if(reader!=null)reader.interrupt();
        writes.shutdownNow();new Thread(this::disconnect).start();
        web.removeJavascriptInterface("Bridge");
        if(web.getParent()!=null)((android.view.ViewGroup)web.getParent()).removeView(web);
        web.destroy();
    }
}
