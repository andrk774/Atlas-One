package ru.atlas;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.*;

final class Badge extends View {
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    boolean folder,archive;
    volatile long sequence;
    Bitmap thumb;
    java.util.concurrent.Future<?> request;
    String ext,media;
    final Shader gradient=new LinearGradient(0,15,0,41,0xffffdc87,0xffffb955,Shader.TileMode.CLAMP);
    Badge(Context c,String name,boolean dir,boolean compressed){
        super(c);bind(name,dir,compressed);
    }
    void bind(String name,boolean dir,boolean compressed){
        sequence++;thumb=null;
        if(request!=null){request.cancel(false);request=null;}
        media=ru.tools.Formats.category(name);invalidate();folder=dir;archive=compressed;
        int i=name.lastIndexOf('.');
        String s=i<1?"FILE":name.substring(i+1).toUpperCase(Locale.ROOT);
        ext=s.substring(0,Math.min(4,s.length()));
    }
    protected void onDraw(Canvas c){
        if(thumb!=null){
            int w=thumb.getWidth(),h=thumb.getHeight(),side=Math.min(w,h),x=(w-side)/2,y=(h-side)/2;
            c.drawBitmap(thumb,new Rect(x,y,x+side,y+side),new Rect(0,0,getWidth(),getHeight()),null);return;
        }
        c.scale(getWidth()/48f,getHeight()/48f);
        if(folder){
            p.setColor(0xffd08c38);c.drawRoundRect(3,8,24,25,4,4,p);c.drawRoundRect(3,13,45,40,5,5,p);
            p.setShader(gradient);c.drawRoundRect(3,17,45,41,5,5,p);p.setShader(null);
        }else{
            int color=archive?0xffbda5ff:"Музыка".equals(media)?0xffff9aac:"Фото".equals(media)?0xff76e4c4:0xff89c8ff;
            p.setColor(color);c.drawRoundRect(7,3,41,45,6,6,p);p.setColor(0xff203042);
            if(archive){for(int i=0;i<6;i++)c.drawRect(21+i%2*4,3+i*3,25+i%2*4,6+i*3,p);c.drawRoundRect(20,22,29,26,2,2,p);}
            else{c.drawRoundRect(14,12,34,15,1,1,p);c.drawRoundRect(14,19,27,22,1,1,p);}
            p.setTextAlign(Paint.Align.CENTER);p.setTextSize(10);p.setFakeBoldText(true);c.drawText(ext,24,37,p);
        }
    }
}
