package ru.atlas.one;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.*;
import android.widget.FrameLayout;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Offline workbook. The page has no Java object bridge and no general file or network access. */
public final class MathActivity extends Activity {
    static final String ORIGIN="https://math.atlas.invalid/";
    static final String PROVIDER="ru.atlas.one.math.camera";
    static final int PICK=351, CAMERA=352;
    static final int MAX_BYTES=20*1024*1024;
    static final Set<String> ASSETS=new HashSet<>(Arrays.asList("index.html","styles.css","workbook.js",
        "engine.js","topics.js","scan.js","glyphs.js","symbolic.js","nerdamer.min.js"));
    final ExecutorService loader=Executors.newSingleThreadExecutor();
    WebView web;
    File target;
    boolean busy,ready;
    String pending;
    static String local(Uri uri){
        String url=uri.buildUpon().fragment(null).build().toString();
        if(!url.startsWith(ORIGIN)) return null;
        String key=url.substring(ORIGIN.length());
        return ASSETS.contains(key)?key:null;
    }
    // Older WebViews may send importScripts requests outside the asset interceptor.
    // Package the three local scripts as an inert data block and create a Blob worker.
    InputStream asset(String name)throws IOException{
        if(!ASSETS.contains(name))throw new FileNotFoundException();
        if(!"index.html".equals(name))return getAssets().open("math/"+name);
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        copyAsset("index.html",data);
        String template=data.toString("UTF-8");
        data.reset();
        for(String file:new String[]{"nerdamer.min.js","engine.js","symbolic.js"}){
            copyAsset(file,data);data.write(';');data.write(10);
        }
        return new ByteArrayInputStream(template.replace("/*WORKER*/",data.toString("UTF-8")).getBytes("UTF-8"));
    }
    private void copyAsset(String name,OutputStream out)throws IOException{
        try(InputStream in=getAssets().open("math/"+name)){
            byte[] buf=new byte[16384];int n;
            while((n=in.read(buf))!=-1)out.write(buf,0,n);
        }
    }
    static int sample(int width,int height){
        if(width<=0||height<=0||width>40000||height>40000||(long)width*height>120000000) return 0;
        int n=1;
        while(Math.max(width,height)>1920*n)n*=2;
        return n;
    }
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        OnePalette colors=new OnePalette(this);colors.apply(this);
        if(saved!=null&&saved.getString("shot","").matches("eq[0-9A-Za-z_-]+\\.jpg"))
            target=new File(cache(),saved.getString("shot"));
        prune(cache());prune(imports());
        FrameLayout frame=new FrameLayout(this);
        frame.setBackgroundColor(colors.window);
        if(android.os.Build.VERSION.SDK_INT>=35)frame.setOnApplyWindowInsetsListener((v,i)->{
            Rect b=ru.tools.SystemBars.edges(i); v.setPadding(b.left,b.top,b.right,b.bottom);return i;
        });
        web=new WebView(this);web.setBackgroundColor(colors.window);frame.addView(web,-1,-1);setContentView(frame);
        WebSettings s=web.getSettings();
        s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setBlockNetworkLoads(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        web.setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest r){
                String file=local(r.getUrl());
                if(file!=null&&"GET".equals(r.getMethod()))try{
                    String type=file.endsWith(".js")?"application/javascript":file.endsWith(".css")?"text/css":"text/html";
                    return new WebResourceResponse(type,"UTF-8",200,"OK",Collections.singletonMap("Cache-Control","no-store"),asset(file));
                }catch(IOException ignored){}
                return new WebResourceResponse("text/plain","UTF-8",403,"Blocked",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest r){
                if(r.isForMainFrame()&&r.hasGesture()){
                    String url=r.getUrl().toString();
                    if("atlasmath://back".equals(url)) finish();
                    else if("atlasmath://camera".equals(url))camera();
                    else if("atlasmath://photo".equals(url))choose();
                    else if(url.startsWith("atlasmath://share?")&&url.length()<48000){
                        String text=r.getUrl().getQueryParameter("text");
                        if(text!=null)try{startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                            .setType("text/plain").putExtra(Intent.EXTRA_TEXT,text),"Поделиться решением"));}
                        catch(ActivityNotFoundException ex){notice("Нет приложения для отправки");}
                    }
                }
                return true;
            }
            @Override public void onPageFinished(WebView v,String url){
                ready=true;deliver();
            }
        });
        web.loadUrl(ORIGIN+"index.html#"+(colors.light?"day":colors.window==Color.BLACK?"amoled":colors.ink==0xffeeebff?"dusk":"night"));
    }
    @SuppressWarnings("deprecation")
    @Override public void onBackPressed(){
        if(web==null||!ready){super.onBackPressed();return;}
        web.evaluateJavascript("typeof workbookBack==='function' && workbookBack()",res->{
            if(!"true".equals(res)&&!isFinishing())finish();
        });
    }
    private void prune(File dir){
        File[] old=dir.listFiles();
        if(old!=null)for(File f:old)if(!f.equals(target)&&f.getName().startsWith("eq")&&System.currentTimeMillis()-f.lastModified()>86400000L)f.delete();
    }
    File imports(){return new File(getCacheDir(),"math-input");}
    File cache(){return new File(getCacheDir(),"math-camera");}
    void notice(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
    void choose(){
        if(busy)return;
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),PICK);}
        catch(ActivityNotFoundException e){notice("Не удалось открыть выбор фото");}
    }
    void camera(){
        if(busy)return;
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.CAMERA},CAMERA);return;
        }
        try{
            cache().mkdirs();target=File.createTempFile("eq-",".jpg",cache());
            Uri out=FileProvider.getUriForFile(this,PROVIDER,target);
            Intent i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT,out);
            i.setClipData(ClipData.newRawUri("photo",out));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            startActivityForResult(i,CAMERA);
        }catch(Exception e){discard();notice("Камера недоступна. Выберите снимок из галереи.");}
    }
    @Override public void onRequestPermissionsResult(int r,String[] names,int[] results){
        super.onRequestPermissionsResult(r,names,results);
        if(r==CAMERA){
            if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)camera();
            else notice("Можно выбрать фото или написать пример от руки.");
        }
    }
    @Override protected void onSaveInstanceState(Bundle out){
        if(target!=null)out.putString("shot",target.getName());
        super.onSaveInstanceState(out);
    }
    void discard(){if(target!=null){target.delete();target=null;}}
    InputStream stream(Uri uri,File shot)throws IOException{
        if(shot!=null)return new FileInputStream(shot);
        if(uri==null||!"content".equals(uri.getScheme())||PROVIDER.equals(uri.getAuthority()))throw new IOException();
        InputStream input=getContentResolver().openInputStream(uri);
        if(input==null)throw new IOException();
        return input;
    }
    static void copyImage(InputStream in,OutputStream out,int limit)throws IOException{
        byte[] buf=new byte[16384];
        int total=0,read;
        while((read=in.read(buf))!=-1){
            if(read==0||read>limit-total||Thread.currentThread().isInterrupted())throw new IOException();
            out.write(buf,0,read);
            total+=read;
        }
        if(total==0)throw new IOException();
    }
    // The provider can return different bytes on successive opens. Inspect a single
    // bounded snapshot outside the directory exposed to the camera.
    String decode(Uri uri,File shot)throws IOException{
        imports().mkdirs();
        File local=File.createTempFile("eq-",".img",imports());
        try{
            try(InputStream in=stream(uri,shot);OutputStream out=new FileOutputStream(local)){
                copyImage(in,out,MAX_BYTES);
            }
            return decodeSnapshot(local);
        }finally{local.delete();}
    }
    private String decodeSnapshot(File shot)throws IOException{
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
        try(InputStream in=new FileInputStream(shot)){BitmapFactory.decodeStream(in,null,opts);}
        opts.inSampleSize=sample(opts.outWidth,opts.outHeight);
        if(opts.inSampleSize==0)throw new IOException();
        opts.inJustDecodeBounds=false;
        int angle=1;
        try(InputStream in=new FileInputStream(shot)){
            angle=new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION,1);
        }catch(IOException ignored){}
        Bitmap image;
        try(InputStream in=new FileInputStream(shot)){image=BitmapFactory.decodeStream(in,null,opts);}
        if(image==null)throw new IOException();
        Bitmap turned=Vision.orient(image,angle);if(turned!=image)image.recycle();
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try{if(!turned.compress(Bitmap.CompressFormat.JPEG,92,out))throw new IOException();}
        finally{turned.recycle();}
        return Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP);
    }
    @Override protected void onActivityResult(int r,int result,Intent data){
        super.onActivityResult(r,result,data);
        if(r!=PICK&&r!=CAMERA)return;
        if(result!=RESULT_OK){if(r==CAMERA)discard();return;}
        File photo=r==CAMERA?target:null;
        if(r==CAMERA)target=null;
        Uri uri=r==PICK&&data!=null?data.getData():null;
        busy=true;
        loader.execute(()->{
            try{
                String b64=decode(uri,photo);
                runOnUiThread(()->{if(web!=null){pending=b64;deliver();}});
            }catch(Exception|OutOfMemoryError e){
                runOnUiThread(()->{if(web!=null)notice("Снимок не прочитан. Выберите JPEG или PNG до 20 МиБ и 120 Мп.");});
            }finally{
                if(photo!=null)photo.delete();
                runOnUiThread(()->busy=false);
            }
        });
    }
    void deliver(){
        if(ready&&web!=null&&pending!=null){
            web.evaluateJavascript("window.receivePhoto('data:image/jpeg;base64,"+pending+"')",null);
            pending=null;
        }
    }
    @Override protected void onDestroy(){
        loader.shutdownNow();pending=null;
        if(isFinishing())discard();
        if(web!=null){web.stopLoading();web.destroy();web=null;}
        super.onDestroy();
    }
}
