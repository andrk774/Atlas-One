package ru.tools;

import android.graphics.*;
import java.io.*;
import java.util.*;
import static ru.tools.AiNet.require;

final class StudioVisual {
    final int different,total;
    final Bitmap map;
    final String summary;
    StudioVisual(int pixels,int w,int h,int tolerance,Bitmap heat){
        different=pixels;total=w*h;map=heat;
        summary=String.format(Locale.getDefault(),"%d × %d · порог %d из 255\nИзменено %d из %d пикселей (%.3f %%)",
            w,h,tolerance,different,total,100d*different/total);
    }
    static Bitmap decode(InputStream in)throws Exception{
        byte[] data=AiNet.read(in,8*1024*1024);
        BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(data,0,data.length,opt);
        require(opt.outWidth>0&&opt.outHeight>0&&opt.outWidth<=8192&&opt.outHeight<=8192&&
            (long)opt.outWidth*opt.outHeight<=4500000,"Нужен снимок до 4,5 Мп и 8 МиБ");
        opt.inJustDecodeBounds=false;opt.inPreferredConfig=Bitmap.Config.ARGB_8888;
        Bitmap b=BitmapFactory.decodeByteArray(data,0,data.length,opt);
        require(b!=null,"Снимок не прочитан");return b;
    }
    static StudioVisual compare(Bitmap a,Bitmap b,int tolerance)throws Exception{
        int w=a.getWidth(),h=a.getHeight();
        require(b.getWidth()==w&&b.getHeight()==h,"Размеры снимков различаются. Выберите одинаковое разрешение.");
        int step=(Math.max(w,h)+719)/720,cols=(w+step-1)/step,rows=(h+step-1)/step;
        int[] heat=new int[cols*rows],x=new int[w],y=new int[w];
        Arrays.fill(heat,0xff17233d);
        int count=0;
        for(int row=0;row<h;row++){
            a.getPixels(x,0,w,0,row,w,1);b.getPixels(y,0,w,0,row,w,1);
            for(int i=0;i<w;i++){
                if(x[i]==y[i])continue;
                for(int shift=0;shift<32;shift+=8)
                    if(Math.abs(((x[i]>>>shift)&255)-((y[i]>>>shift)&255))>tolerance){
                        count++;heat[(row/step)*cols+i/step]=0xffff966f;break;
                    }
            }
        }
        return new StudioVisual(count,w,h,tolerance,Bitmap.createBitmap(heat,cols,rows,Bitmap.Config.ARGB_8888));
    }
}
