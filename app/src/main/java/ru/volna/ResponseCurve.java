package ru.volna;

import android.graphics.*;
import android.view.View;

/** Actual magnitude of the same cascaded peaking filters used by MixEngine. */
final class ResponseCurve extends View {
    final int[] eq;
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path=new Path();
    final ProMixer host;
    final MixEngine.Curve curve=new MixEngine.Curve();
    ResponseCurve(ProMixer host,int[] eq){
        super(host);this.host=host;this.eq=eq;setContentDescription("Частотная характеристика эквалайзера");
    }
    static double norm(double a,double b,double c,double x,double y){
        double re=a+b*x+c*(2*x*x-1),im=y*(b+2*c*x);
        return re*re+im*im;
    }
    double response(double hz){
        double w=2*Math.PI*hz/MixState.RATE,x=Math.cos(w),y=Math.sin(w),total=0;
        for(int i=0;i<curve.count;i++){
            MixEngine.Filter f=curve.f[i];
            total+=10*Math.log10(norm(f.b0,f.b1,f.b2,x,y)/norm(1,f.a1,f.a2,x,y));
        }
        return total;
    }
    @Override protected void onDraw(Canvas c){
        int width=getWidth(),h=getHeight()-host.dp(22);
        p.setStyle(Paint.Style.FILL);p.setColor(host.rail);p.setStrokeWidth(host.dp(1));
        for(int i=0;i<=4;i++)c.drawLine(0,i*h/4f,width,i*h/4f,p);
        p.setTextSize(host.dp(11));p.setTextAlign(Paint.Align.CENTER);
        for(int i=0;i<4;i++){
            float x=width*i/3f;
            p.setColor(host.rail);c.drawLine(x,0,x,h,p);p.setColor(host.DIM);
            c.drawText(i==0?"20 Гц":i==1?"200":"2"+(i==2?"к":"0к"),Math.max(host.dp(16),Math.min(width-host.dp(16),x)),getHeight()-host.dp(5),p);
        }
        curve.set(eq.clone(),0);path.reset();
        for(int i=0;i<=160;i++){
            float y=h*(.5f-(float)Math.min(18,Math.max(-18,response(20*Math.pow(1000,i/160.))))/36f);
            if(i==0)path.moveTo(0,y);else path.lineTo(width*i/160f,y);
        }
        p.setColor(host.accent);p.setStrokeWidth(host.dp(2));p.setStyle(Paint.Style.STROKE);c.drawPath(path,p);
        p.setStyle(Paint.Style.FILL);p.setColor(host.hot);
        for(int i=0;i<eq.length;i+=3){
            float x=(float)(width*Math.log10(eq[i]/20.)/3);
            c.drawCircle(x,h*(.5f-eq[i+1]/36f),host.dp(3),p);
        }
    }
}
