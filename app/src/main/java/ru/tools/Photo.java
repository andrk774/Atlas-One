package ru.tools;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.view.*;
import android.widget.*;
import com.antonkarpenko.ffmpegkit.*;
import com.caverock.androidsvg.SVG;
import java.io.*;

public final class Photo {
    static final int EDGE=Runtime.getRuntime().maxMemory()<(192L<<20)?1280:2048;
    static final java.util.concurrent.ExecutorService worker=java.util.concurrent.Executors.newSingleThreadExecutor();
    public static final class Result {
        public final Drawable image;
        public final String note;
        Result(Drawable d,String message){image=d;note=message;}
    }
    static Result bitmap(Context c,Bitmap b,String note)throws IOException{
        if(b==null)throw new IOException();
        return new Result(new BitmapDrawable(c.getResources(),b),note);
    }
    static Result modern(Context c,Uri u)throws IOException{
        Drawable d=ImageDecoder.decodeDrawable(ImageDecoder.createSource(c.getContentResolver(),u),(decoder,info,source)->{
            int w=info.getSize().getWidth(),h=info.getSize().getHeight();
            float k=Math.min(1f,EDGE/(float)Math.max(w,h));
            if(k<1)decoder.setTargetSize(Math.max(1,Math.round(w*k)),Math.max(1,Math.round(h*k)));
        });
        return new Result(d,"");
    }
    static File copy(Context c,Uri u,String ext,int limit)throws IOException{
        File f=File.createTempFile("photo-","."+ext,c.getCacheDir());
        try(InputStream in=c.getContentResolver().openInputStream(u);OutputStream out=new FileOutputStream(f)){
            if(in==null)throw new IOException();
            byte[] buf=new byte[65536];int n;
            while((n=in.read(buf))!=-1){
                if((limit-=n)<0)throw new IOException("Слишком большой файл");
                out.write(buf,0,n);
            }
            return f;
        }catch(IOException|RuntimeException e){f.delete();throw e;}
    }
    public static Result decode(Context c,Uri u,String name)throws Exception{
        String ext=Formats.ext(name);
        if(ext.equals("svg")||"image/svg+xml".equals(c.getContentResolver().getType(u))){
            File f=copy(c,u,"svg",4<<20);
            try(InputStream in=new FileInputStream(f)){
                SVG.setInternalEntitiesEnabled(false);
                SVG svg=SVG.getFromInputStream(in);
                float ratio=svg.getDocumentAspectRatio();
                if(!(ratio>0))ratio=1;
                int w=Math.max(1,Math.round(EDGE*Math.min(ratio,1))),h=Math.max(1,Math.round(EDGE*Math.min(1/ratio,1)));
                Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                svg.setDocumentWidth("100%");svg.setDocumentHeight("100%");
                svg.renderToCanvas(new Canvas(b));
                return bitmap(c,b,"SVG");
            }finally{f.delete();}
        }
        if(Build.VERSION.SDK_INT>=28)try{return modern(c,u);}catch(Exception ignored){}
        ContentResolver r=c.getContentResolver();
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
        try(InputStream in=r.openInputStream(u)){BitmapFactory.decodeStream(in,null,o);}
        if(o.outWidth>0&&o.outHeight>0){
            o.inJustDecodeBounds=false;o.inSampleSize=1;
            while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>EDGE)o.inSampleSize*=2;
            try(InputStream in=r.openInputStream(u)){
                Bitmap b=BitmapFactory.decodeStream(in,null,o);
                if(b!=null){
                    try(InputStream meta=r.openInputStream(u)){
                        ExifInterface ex=new ExifInterface(meta);
                        Matrix m=new Matrix();
                        int orientation=ex.getAttributeInt(ExifInterface.TAG_ORIENTATION,1);
                        if(orientation==2||orientation==4||orientation==5||orientation==7)m.postScale(-1,1);
                        if(orientation>=3&&orientation<=8)m.postRotate(new int[]{180,180,270,90,90,270}[orientation-3]);
                        if(!m.isIdentity())b=Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);
                    }catch(Exception ignored){}
                    return bitmap(c,b,"");
                }
            }
        }
        try(InputStream in=r.openInputStream(u)){
            byte[] data=new ExifInterface(in).getThumbnail();
            if(data!=null)return bitmap(c,BitmapFactory.decodeByteArray(data,0,data.length),"Миниатюра EXIF");
        }catch(Exception ignored){}
        if(!ext.matches("tiff?|tga|targa|pcx|jp2|j2k|j2c|jpc|jpf|jpx|psd|exr|dds|pnm|ppm|pam|pgm|pbm|pfm|ico|bmp|xbm|xpm|jpe?g|gif|webp|avif|heic|heif"))throw new IOException();
        File src=copy(c,u,ext,128<<20);
        try{
            File dst=File.createTempFile("view-",".bmp",c.getCacheDir());
            try{
                String[] args={"-nostdin","-loglevel","error","-y","-protocol_whitelist","file","-f","image2","-pattern_type","none","-max_pixels","64000000","-threads","2","-i",src.getPath(),"-frames:v","1","-vf","scale=min("+EDGE+"\\,iw):min("+EDGE+"\\,ih):force_original_aspect_ratio=decrease","-c:v","bmp",dst.getPath()};
                if(!ReturnCode.isSuccess(FFmpegKit.executeWithArguments(args).getReturnCode()))throw new IOException();
                return bitmap(c,BitmapFactory.decodeFile(dst.getPath()),"Первый кадр");
            }finally{dst.delete();}
        }finally{src.delete();}
    }
    public static void show(Activity a,Uri u,String title){
        Dialog d=new Dialog(a,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        LinearLayout root=new LinearLayout(a);root.setOrientation(1);root.setBackgroundColor(0xff0c121c);
        TextView label=new TextView(a);label.setText(title+"  •  Загрузка…");label.setTextColor(0xffbcefe9);
        label.setPadding(24,24,24,16);label.setMaxLines(2);label.setTextSize(16);root.addView(label);
        FrameLayout frame=new FrameLayout(a);root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
        ImageView v=new ImageView(a);frame.addView(v,-1,-1);
        LinearLayout row=new LinearLayout(a);root.addView(row);
        String[] buttons={"−","+","↻","1×","×"},descriptions={"Уменьшить","Увеличить","Повернуть","Сброс","Закрыть"};
        for(int i=0;i<buttons.length;i++){
            int j=i;Button b=new Button(a);b.setText(buttons[i]);b.setTextSize(22);b.setContentDescription(descriptions[i]);b.setTextColor(0xff80edda);
            row.addView(b,new LinearLayout.LayoutParams(0,-2,1));
            b.setOnClickListener(x->{
                if(j==4)d.dismiss();
                if(j==2)v.setRotation(v.getRotation()+90);
                if(j==3){v.setRotation(0);zoom(v,1);}
                if(j<2)zoom(v,v.getScaleX()*(j==0?0.7f:1.4f));
            });
        }
        ScaleGestureDetector scale=new ScaleGestureDetector(a,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            public boolean onScale(ScaleGestureDetector s){zoom(v,v.getScaleX()*s.getScaleFactor());return true;}
        });
        GestureDetector gestures=new GestureDetector(a,new GestureDetector.SimpleOnGestureListener(){
            public boolean onDown(MotionEvent e){return true;}
            public boolean onDoubleTap(MotionEvent e){zoom(v,v.getScaleX()>1?1:2);return true;}
            public boolean onScroll(MotionEvent e,MotionEvent f,float dx,float dy){
                if(!scale.isInProgress()){
                    v.setTranslationX(v.getTranslationX()-dx);v.setTranslationY(v.getTranslationY()-dy);zoom(v,v.getScaleX());
                }return true;
            }
        });
        frame.setOnTouchListener((x,e)->{scale.onTouchEvent(e);gestures.onTouchEvent(e);return true;});
        d.setContentView(root);d.setOnDismissListener(x->{if(v.getDrawable() instanceof Animatable)((Animatable)v.getDrawable()).stop();v.setImageDrawable(null);});d.show();
        worker.execute(()->{
            if(a.isDestroyed()||a.isFinishing()||!d.isShowing())return;
            try{
                Result result=decode(a,u,title);
                a.runOnUiThread(()->{
                    if(!d.isShowing()||a.isDestroyed())return;
                    label.setText(title+(result.note.isEmpty()?"":"  •  "+result.note));
                    v.setImageDrawable(result.image);
                    if(result.image instanceof Animatable)((Animatable)result.image).start();
                });
            }catch(Exception|LinkageError|OutOfMemoryError e){
                a.runOnUiThread(()->{if(d.isShowing())label.setText(title+"\nНе удалось открыть изображение. Проверьте формат и размер.");});
            }
        });
    }
    static void zoom(ImageView v,float factor){
        float s=Math.min(8,Math.max(0.25f,factor));v.setScaleX(s);v.setScaleY(s);
        float w=v.getWidth()*Math.max(0,s-1)/2,h=v.getHeight()*Math.max(0,s-1)/2;
        v.setTranslationX(Math.max(-w,Math.min(w,v.getTranslationX())));
        v.setTranslationY(Math.max(-h,Math.min(h,v.getTranslationY())));
    }
}
