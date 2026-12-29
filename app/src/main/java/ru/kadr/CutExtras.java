package ru.kadr;
import android.graphics.*;
import org.json.*;
import java.io.*;
import java.util.*;
import static ru.kadr.Folio.*;
import static ru.kadr.CutPlan.*;

final class CutExtras {
    static void sample(Folio f)throws Exception{
        int[][] sky={{0xff264393,0xffec8f86,0xffffe0a4,0xff283f69},{0xff155962,0xff7ddbb8,0xffffecae,0xff184452},{0xff1e244f,0xff9667ba,0xffd9dcff,0xff22213f}};
        for(int i=0;i<sky.length;i++){
            int[] colors=sky[i];
            Bitmap b=Bitmap.createBitmap(1280,720,Bitmap.Config.ARGB_8888);
            try{
                Canvas c=new Canvas(b);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setShader(new LinearGradient(0,0,180,660,colors[0],colors[1],Shader.TileMode.CLAMP));c.drawPaint(p);
                p.setShader(null);p.setColor(colors[2]);c.drawCircle(875-i*190,275-i*30,119,p);
                for(int band=0;band<4;band++){
                    Path hills=new Path();hills.moveTo(0,720);
                    for(int x=0;x<=1280;x+=4){
                        float value=(float)(350+band*87+72*Math.sin(x*.006+band*1.2+i)+32*Math.cos(x*.013-i*3+band));
                        hills.lineTo(x,value);
                    }
                    hills.lineTo(1280,720);hills.close();p.setColor(colors[3]);p.setAlpha(86+band*56);c.drawPath(hills,p);
                }
                p.setColor(0xffffffff);p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(78);
                c.drawText(new String[]{"Рассвет","Север","Сумерки"}[i],78,270,p);
                p.setTextSize(26);c.drawText("МАРШРУТ    /    0"+(i+1),82,165,p);
                JSONObject slide=photo(CanvasLab.raster(f,b),2500);set(slide,"z1",112);f.clips().put(slide);
            }finally{b.recycle();}
        }
        set(f.doc,"transition",1);
        addTitle(f,title("Дорога в горах",250,2140));
        addTitle(f,title("Воздух и тишина",2510,4200));
        addTitle(f,title("До следующей встречи",4670,6380));
    }
    /** 20 ms windows of the user's own audio. Positive energy changes are preferred near each desired cut. */
    static int[] onsets(InputStream input)throws IOException{
        ArrayList<Integer> found=new ArrayList<>();
        try(BufferedInputStream src=new BufferedInputStream(input)){
            int time=0;double floor=0;
            for(;time<240000;time+=20){
                double sum=0;
                for(int j=0;j<160;j++){
                    int lo=src.read(),hi=src.read();
                    if(hi<0||lo<0)return toArray(found);
                    short v=(short)(lo|(hi<<8));sum+=(double)v*v;
                }
                double rms=Math.sqrt(sum/160);
                if(rms>Math.max(640,2.1*floor)&&(found.isEmpty()||time-found.get(found.size()-1)>230))found.add(time);
                floor=rms*.16+floor*.84;
            }
        }
        return toArray(found);
    }
    static int[] toArray(List<Integer> times){
        int[] v=new int[times.size()];
        for(int i=0;i<v.length;i++)v[i]=times.get(i);
        return v;
    }
    static int[] analyse(Folio f,File cache)throws Exception{
        File wave=File.createTempFile("pulse-",".pcm",cache);
        try{
            ArrayList<String> cmd=new ArrayList<>(Arrays.asList("-ss",Montage.time(f.doc.optInt("audioTrim")/1000d)));
            Montage.input(cmd,f.file(f.doc.getString("audio")));
            Collections.addAll(cmd,"-t","240","-vn","-ar","8000","-ac","1","-f","s16le",wave.getPath());
            Studio.ff(cmd.toArray(new String[0]));
            return onsets(new FileInputStream(wave));
        }finally{wave.delete();}
    }
    static void auto(Folio f,int step,int[] hits)throws Exception{
        if(hits!=null&&hits.length<2)throw new IOException("Мало акцентов. Выберите монтаж по длительности.");
        int total=0,aligned=0;
        for(int i=0;i<f.clips().length();i++){
            JSONObject c=f.clips().getJSONObject(i);
            int speed=c.optInt("speed",100);
            int limit=c.optBoolean("still")?30000:(int)Math.round(Montage.length(c)*1000);
            int delta=Math.min(step,limit);
            if(hits!=null){
                int score=Integer.MAX_VALUE;
                for(int at:hits){
                    int n=at+f.doc.optInt("audioAt")-total;
                    if(n>=Math.max(500,step/2)&&n<=limit&&n<=step*3/2&&Math.abs(n-step)<score){
                        delta=n;score=Math.abs(n-step);
                    }
                }
                if(score<Integer.MAX_VALUE)aligned++;
            }
            int len=Math.max(200,(int)Math.round(delta*speed/100d));
            if(c.optBoolean("still")){
                set(c,"start",0);set(c,"end",len);set(c,"duration",len);
            }else if(c.optBoolean("reverse"))set(c,"start",Math.max(c.getInt("start"),c.getInt("end")-len));
            else set(c,"end",Math.min(c.getInt("end"),c.getInt("start")+len));
            set(c,"in",0);total+=Math.round(Montage.length(c)*1000);
        }
        if(hits!=null&&aligned==0)throw new IOException("Нет подходящих акцентов для этих клипов");
        set(f.doc,"transition",0);
    }
    static void autoLight(Folio f)throws Exception{
        JSONObject l=f.layer();
        if(!l.has("src"))throw new IOException("Выберите слой с изображением");
        Bitmap b=CanvasLab.decode(f.file(l.getString("src")));
        int[] spectrum=new int[256];int count=0;
        try{
            for(int y=0;y<b.getHeight();y+=4)for(int x=0;x<b.getWidth();x+=4){
                int p=b.getPixel(x,y);if(Color.alpha(p)<128)continue;
                spectrum[(54*Color.red(p)+183*Color.green(p)+19*Color.blue(p))>>8]++;count++;
            }
        }finally{b.recycle();}
        if(count==0)throw new IOException("Слой полностью прозрачен");
        int lo=0,hi=255,lost=0;
        while(lo<255&&lost+spectrum[lo]<=count/50)lost+=spectrum[lo++];
        lost=0;
        while(hi>lo&&lost+spectrum[hi]<=count/50)lost+=spectrum[hi--];
        int contrast=Math.min(160,Math.max(100,23500/Math.max(1,hi-lo)));
        set(l,"contrast",contrast);set(l,"light",Math.max(-75,Math.min(75,(128-(lo+hi)/2)*contrast/100)));
    }
}
