package ru.volna;

import android.content.Context;
import android.graphics.*;
import android.view.View;

final class Welcome extends View {
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path curve=new Path();
    Welcome(Context c){super(c);}
    protected void onDraw(Canvas c){
        float w=getWidth(),h=getHeight(),s=Math.min(w/320,h/150);
        c.translate(w/2,h/2);c.scale(s,s);
        p.setShader(new RadialGradient(0,0,108,0x663c76b3,0x00232c47,Shader.TileMode.CLAMP));
        c.drawCircle(0,0,108,p);
        p.setShader(new LinearGradient(-148,0,148,0,new int[]{0x007365fc,0xff9180ff,0xff67e6f9,((Screen)getContext()).MINT,0x0063ebcb},null,Shader.TileMode.CLAMP));
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.1f);
        for(int j=0;j<18;j++){
            curve.reset();curve.moveTo(-150,14);
            curve.cubicTo(-90,-100+j*5,-62,90-j*3,0,2);
            curve.cubicTo(66,-106+j*4,83,78-j*6,150,-12);
            c.drawPath(curve,p);
        }
        p.setShader(null);p.setColor(0x665ed9e0);c.drawCircle(0,0,51,p);
        p.setStyle(Paint.Style.FILL);p.setColor(0xff14223d);c.drawCircle(0,0,44,p);
        p.setShader(new LinearGradient(-25,-25,25,25,0xffafeaff,((Screen)getContext()).MINT,Shader.TileMode.CLAMP));
        c.drawCircle(0,0,37,p);
        p.setShader(null);p.setColor(((Screen)getContext()).BG);p.setStrokeJoin(Paint.Join.ROUND);p.setStyle(Paint.Style.FILL_AND_STROKE);p.setStrokeWidth(4);
        curve.reset();curve.moveTo(-8,-14);curve.lineTo(15,0);curve.lineTo(-8,14);curve.close();c.drawPath(curve,p);
    }
}
