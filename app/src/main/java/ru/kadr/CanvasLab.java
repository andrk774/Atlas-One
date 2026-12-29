package ru.kadr;

import android.graphics.*;
import android.media.ExifInterface;
import org.json.*;
import java.io.*;
import java.util.*;
import static ru.kadr.Folio.*;

/** Raster assets keep their own aspect ratio. Layer placement is relative to the canvas. */
final class CanvasLab {
    static final String[] BRUSHES={"Перо","Маркер","Карандаш","Ластик","Заливка","Перемещение","Ретушь","Убрать фон","Пипетка"};
    static final String[] FILTERS={"Оригинал","Монохром","Сепия","Холодный","Негатив","Тёплый"};
    static final String[] TEMPLATES={"Обложка","Открытка","Логотип","Коллаж · 2 фото","Коллаж · 4 фото","История"};
    static Bitmap decode(File src)throws Exception{
        BitmapFactory.Options o=new BitmapFactory.Options();
        o.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(src.getPath(),o);
        int length=Math.max(o.outWidth,o.outHeight);
        if(length<=0||length>40000)throw new IOException("Изображение повреждено или формат не поддерживается");
        o.inJustDecodeBounds=false;o.inSampleSize=1;
        while(length/o.inSampleSize>2048)o.inSampleSize*=2;
        Bitmap b=BitmapFactory.decodeFile(src.getPath(),o);
        if(b==null)throw new IOException("Не удалось открыть изображение");
        int orientation=1;
        try{orientation=new ExifInterface(src.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION,1);}catch(IOException ignored){}
        Matrix m=new Matrix();
        if(orientation==2||orientation==4||orientation==5||orientation==7)m.setScale(-1,1);
        if(orientation==3||orientation==4)m.postRotate(180);
        if(orientation==5||orientation==8)m.postRotate(-90);
        if(orientation==6||orientation==7)m.postRotate(90);
        float k=Math.min(1f,1440f/Math.max(b.getWidth(),b.getHeight()));
        m.postScale(k,k);
        Bitmap image=Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);
        if(b!=image)b.recycle();
        return image;
    }
    static void save(Bitmap b,File target,boolean jpg)throws IOException{
        try(FileOutputStream out=new FileOutputStream(target)){
            if(!b.compress(jpg?Bitmap.CompressFormat.JPEG:Bitmap.CompressFormat.PNG,94,out))
                throw new IOException("Не удалось сохранить рисунок");
        }
    }
    static String raster(Folio f,Bitmap b)throws IOException{
        File pic=f.asset("png");save(b,pic,false);return pic.getName();
    }
    static void importPhoto(Folio f,File src,boolean replace)throws Exception{
        Bitmap b=decode(src);
        try{
            String id=raster(f,b);
            JSONObject layer=f.layer();
            if(replace){
                set(f.doc,"w",Math.max(2,b.getWidth()));set(f.doc,"h",Math.max(2,b.getHeight()));
                set(f.doc,"paper",0);
                set(f.doc,"frames",new JSONArray().put(blank()));set(f.doc,"frame",0);
                set(f.layer(),"name","Фото");set(f.layer(),"src",id);
            }else if(layer.has("slot")){
                set(layer,"src",id);
            }else f.add(obj("name","Фото","src",id,"scale",75));
        }finally{b.recycle();}
    }
    static JSONObject title(String text,int color,int y,int size){
        return obj("name","Текст","text",text,"color",color,"y",y,"size",size);
    }
    static void template(Folio f,int n)throws Exception{
        int w=n==0?1280:n==5?720:960,h=n==0?720:n==5?1280:960;
        set(f.doc,"w",w);set(f.doc,"h",h);set(f.doc,"frame",0);
        set(f.doc,"paper",new int[]{0xff1a1648,0xffffece1,0,0xfff9f5ed,0xff191e2f,0xff112634}[n]);
        set(f.doc,"frames",new JSONArray().put(blank()));
        f.layers().remove(0);
        if(n==3||n==4){
            int rows=n==3?1:2;
            for(int i=0;i<rows*2;i++){
                f.add(obj("name","Фото "+(i+1),"slot",i+1,"x",i%2==0?-24:24,
                    "y",rows==1?0:i<2?-24:24,"width",46,"height",rows==1?94:46));
            }
            set(f.frame(),"selected",0);
        }else{
            if(n==5)f.add(obj("name","Фото 1","slot",1,"width",96,"height",70,"y",-13));
            else f.add(obj("name","Круг","circle",true,"scale",n==2?90:61,"x",n==2?0:29,
                "y",n==2?0:-17,"color",n==0?0xff7258eb:n==1?0xffffba9e:0xff027866));
            f.add(title(new String[]{"МОЙ КАНАЛ","С праздником!","АО","","","Моя история"}[n],
                n==1?0xff692443:Color.WHITE,n==5?32:0,n==2?38:11));
        }
    }
    static ColorMatrix matrix(JSONObject l){
        ColorMatrix m=new ColorMatrix();
        switch(l.optInt("filter")){
            case 1:m.setSaturation(0);break;
            case 2:m.set(new float[]{.393f,.769f,.189f,0,0,.349f,.686f,.168f,0,0,.272f,.534f,.131f,0,0,0,0,0,1,0});break;
            case 3:m.setScale(.85f,1,1.16f,1);break;
            case 4:m.set(new float[]{-1,0,0,0,255,0,-1,0,0,255,0,0,-1,0,255,0,0,0,1,0});break;
            case 5:m.setScale(1.16f,1,.83f,1);break;
        }
        ColorMatrix s=new ColorMatrix();s.setSaturation(l.optInt("sat",100)/100f);m.postConcat(s);
        float c=l.optInt("contrast",100)/100f,b=l.optInt("light",0)+128*(1-c);
        m.postConcat(new ColorMatrix(new float[]{c,0,0,0,b,0,c,0,0,b,0,0,c,0,b,0,0,0,1,0}));
        float warm=l.optInt("warm")*.5f,tint=l.optInt("tone")*.36f;
        m.postConcat(new ColorMatrix(new float[]{1,0,0,0,warm+tint*.5f,0,1,0,0,-tint,0,0,1,0,-warm+tint*.5f,0,0,0,1,0}));
        return m;
    }
    static void draw(Folio f,Canvas canvas,JSONObject l)throws Exception{
        if(l.optBoolean("hidden"))return;
        int w=f.w(),h=f.h();
        float scale=l.optInt("scale",100)/100f;
        canvas.save();
        canvas.translate(w*(.5f+l.optInt("x")/100f),h*(.5f+l.optInt("y")/100f));
        canvas.rotate(l.optInt("angle"));canvas.scale(l.optBoolean("flip")?-scale:scale,scale);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        p.setColor(l.optInt("color",Color.WHITE));p.setAlpha(l.optInt("alpha",100)*255/100);
        p.setColorFilter(new ColorMatrixColorFilter(matrix(l)));
        if(l.has("src")){
            Bitmap b=BitmapFactory.decodeFile(f.file(l.getString("src")).getPath());
            if(b==null)throw new IOException("Потерян слой "+l.optString("name"));
            float x=w*l.optInt("width",100)/200f,y=h*l.optInt("height",100)/200f;
            float rx=x/b.getWidth(),ry=y/b.getHeight();
            if(l.has("slot"))canvas.clipRect(-x,-y,x,y);
            float r=l.has("slot")?Math.max(rx,ry):Math.min(rx,ry);
            x=r*b.getWidth();y=r*b.getHeight();
            canvas.drawBitmap(b,null,new RectF(-x,-y,x,y),p);b.recycle();
        }else if(l.has("slot")){
            float x=w*l.optInt("width")/200f,y=h*l.optInt("height")/200f;
            p.setColor(0xffa5daca);canvas.drawRoundRect(-x,-y,x,y,18,18,p);
            p.setColor(0xff12352f);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(44);
            canvas.drawText("+  "+l.optString("name"),0,14,p);
        }else if(l.has("text")){
            p.setTextSize(Math.min(w,h)*l.optInt("size",10)/100f);
            p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextAlign(Paint.Align.CENTER);
            String[] lines=l.getString("text").split("\n");
            for(String t:lines)if(p.measureText(t)>w*.94f)p.setTextSize(p.getTextSize()*w*.94f/p.measureText(t));
            for(int i=0;i<lines.length;i++)canvas.drawText(lines[i],0,(i-(lines.length-1)/2f)*p.getFontSpacing()-(p.descent()+p.ascent())/2f,p);
        }else if(l.has("circle"))canvas.drawCircle(0,0,Math.min(w,h)*.5f,p);
        canvas.restore();
    }
    static Bitmap render(Folio f,int frame)throws Exception{
        Bitmap b=Bitmap.createBitmap(f.w(),f.h(),Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);c.drawColor(f.doc.optInt("paper"));
        JSONArray layers=f.frames().getJSONObject(frame).getJSONArray("layers");
        for(int i=0;i<layers.length();i++)draw(f,c,layers.getJSONObject(i));
        return b;
    }
    static void crop(Folio f,int a,int b,boolean rotate)throws Exception{
        int w=f.w(),h=f.h(),nw=rotate?h:Math.min(w,h*a/b),nh=rotate?w:Math.min(h,w*b/a);
        if(nw<2||nh<2)throw new IOException("Изображение слишком маленькое");
        Bitmap src=render(f,0),dst=Bitmap.createBitmap(nw,nh,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(dst);c.translate(nw*.5f,nh*.5f);if(rotate)c.rotate(90);
        c.drawBitmap(src,-w*.5f,-h*.5f,null);
        set(f.doc,"w",nw);set(f.doc,"h",nh);set(f.doc,"paper",0);
        set(f.doc,"frames",new JSONArray().put(blank()));set(f.layer(),"src",raster(f,dst));
        src.recycle();dst.recycle();
    }
    static int distance(int v,int target){
        return Math.max(Math.abs(Color.red(v)-Color.red(target)),Math.max(Math.abs(Color.green(v)-Color.green(target)),
            Math.max(Math.abs(Color.blue(v)-Color.blue(target)),Math.abs(Color.alpha(v)-Color.alpha(target)))));
    }
    // Visit only the connected region. A same-coloured object across a border is preserved.
    static void flood(Bitmap b,int x,int y,int ink,int tolerance){
        int w=b.getWidth(),h=b.getHeight(),n=w*h;
        int[] pixels=new int[n],queue=new int[n];
        b.getPixels(pixels,0,w,0,0,w,h);
        int start=y*w+x,target=pixels[start],tail=1;
        BitSet seen=new BitSet(n);queue[0]=start;seen.set(start);
        int[] offsets={-w,w,-1,1};
        for(int k=0;k<tail;k++){
            int j=queue[k];pixels[j]=ink;
            for(int step:offsets){
                int i=j+step;
                if(i<0||i>=n||seen.get(i)||step==-1&&j%w==0||step==1&&j%w==w-1)continue;
                seen.set(i);
                if(distance(pixels[i],target)<=tolerance)queue[tail++]=i;
            }
        }
        b.setPixels(pixels,0,w,0,0,w,h);
    }
    static void stroke(Canvas c,Paint p,int tool,int color,float size,float[] a,float[] b){
        p.setColor(color);p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(Math.max(1,size*(a[2]+b[2])*.5f*(tool==2?.38f:1f)));
        if(tool==1)p.setAlpha(76);
        if(tool==2)p.setAlpha(185);
        if(tool==3)p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        c.drawLine(a[0],a[1],b[0],b[1],p);
        if(a[0]==b[0]&&a[1]==b[1])c.drawPoint(a[0],a[1],p);
    }
    static void paint(Folio f,int tool,int color,int size,int tolerance,List<float[]> points)throws Exception{
        JSONObject l=f.layer();
        if(l.optBoolean("hidden"))throw new IOException("Покажите слой перед правкой");
        float[] start=points.get(0),last=points.get(points.size()-1);
        if(tool==5){
            set(l,"x",Math.max(-100,Math.min(100,l.optInt("x")+Math.round((last[0]-start[0])*100/f.w()))));
            set(l,"y",Math.max(-100,Math.min(100,l.optInt("y")+Math.round((last[1]-start[1])*100/f.h()))));return;
        }
        Bitmap pic=Bitmap.createBitmap(f.w(),f.h(),Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(pic);draw(f,c,l);
        int x=(int)start[0],y=(int)start[1];
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        if(tool==4||tool==7)flood(pic,x,y,tool==7?0:color,tolerance);
        else if(tool==6){
            Bitmap small=Bitmap.createScaledBitmap(pic,Math.max(1,f.w()/16),Math.max(1,f.h()/16),true);
            Bitmap blur=Bitmap.createScaledBitmap(small,f.w(),f.h(),true);
            p.setShader(new BitmapShader(blur,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP));
            for(float[] at:points)c.drawCircle(at[0],at[1],size,p);
            if(small!=pic)small.recycle();if(blur!=pic)blur.recycle();
        }else{
            float[] prev=start;
            for(float[] at:points){stroke(c,p,tool,color,size,prev,at);prev=at;}
        }
        f.layers().put(f.selected(),obj("name",l.optString("name"),"src",raster(f,pic)));pic.recycle();
    }
    static void tween(Folio f,int count,int dx,int dy,int angle)throws Exception{
        int current=f.doc.getInt("frame");
        if(count<1||count+f.frames().length()>MAX_FRAMES)throw new IOException("Максимум 90 кадров");
        JSONArray result=new JSONArray();
        for(int i=0;i<f.frames().length();i++){
            result.put(f.frames().get(i));
            if(i!=current)continue;
            for(int j=1;j<=count;j++){
                JSONObject frame=copy(f.frame()),layer=frame.getJSONArray("layers").getJSONObject(f.selected());
                set(layer,"x",layer.optInt("x")+Math.round(dx*j/(float)count));
                set(layer,"y",layer.optInt("y")+Math.round(dy*j/(float)count));
                set(layer,"angle",layer.optInt("angle")+Math.round(angle*j/(float)count));result.put(frame);
            }
        }
        set(f.doc,"frames",result);set(f.doc,"frame",current+count);
    }
}
