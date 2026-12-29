package ru.sstv;

import java.io.*;
import java.util.Arrays;

public final class Robot36 {
    public interface Listener {void frame(int[] pixels,int rows);}
    // Durations in milliseconds. The end of sync is the line time origin.
    public enum Mode {
        R36("Robot 36",320,240,9,141,44),
        R72("Robot 72",320,240,9,291,69),
        M1("Martin M1",320,256,4.862,441.584,146.432),
        M2("Martin M2",320,256,4.862,221.936,73.216),
        S1("Scottie S1",320,256,9,419.22,138.24),
        S2("Scottie S2",320,256,9,268.98,88.16),
        SDX("Scottie DX",320,256,9,1041.30,345.6),
        PD50("PD 50",320,256,20,368.16,91.52),
        PD90("PD 90",320,256,20,683.04,170.24),
        PD120("PD 120",640,496,20,488.48,121.6),
        PD160("PD 160",512,400,20,784.416,195.584),
        PD180("PD 180",640,496,20,734.24,183.04),
        PD240("PD 240",640,496,20,980,244.48),
        PD290("PD 290",800,616,20,932,232.48),
        W180("Wraase SC2-180",320,256,5.5225,705.5,235);
        final int w,h;final double sync,length,scan;final String title;
        Mode(String name,int w,int h,double sync,double length,double scan){
            this.title=name;this.w=w;this.h=h;this.sync=sync;this.length=length;this.scan=scan;
        }
        public String toString(){return title+"   ·   "+w+" × "+h;}
        boolean scottie(){return this==S1||this==S2||this==SDX;}
    }
    final Mode mode;
    public int rows;
    final int rate,window,lag;
    final double[] real,imag,weights,prevI,prevQ,cos,sin;
    final float[] line;
    final int[] pixels; final float[] history; int origin;
    final Listener listener;
    int n,sync,pos=-1,last=-1;
    final StringBuilder gaps=new StringBuilder();
    int losses;
    void measureSync(int tick){
        if(last>=0&&tick-last>samples((mode.sync+mode.length)*1.45)){
            losses++;
            if(losses<=10)gaps.append(String.format(java.util.Locale.getDefault(),"\n%.2f–%.2f с · перед строкой %d",last/(double)rate,tick/(double)rate,rows+1));
        }
    }
    double[] y0,cr;
    public Robot36(int hz,Listener listener){this(hz,listener,Mode.R36);}
    public Robot36(int hz,Listener listener,Mode mode){
        this.mode=mode;pixels=new int[mode.w*mode.h];
        if(hz<8000||hz>96000)throw new IllegalArgumentException("Нужна частота от 8 до 96 кГц");
        rate=hz;this.listener=listener;
        window=Math.max(7,samples(.8)|1);lag=Math.max(1,samples(.16));
        real=new double[window];imag=new double[window];weights=new double[window];
        prevI=new double[lag];prevQ=new double[lag];line=new float[samples(mode.scottie()?mode.scan+1.5:mode.length)];
        history=new float[mode.scottie()?samples(1100):1];
        int period=hz,g=1900;while(g!=0){int r=period%g;period=g;g=r;}
        cos=new double[hz/period];sin=new double[cos.length];
        for(int j=0;j<cos.length;j++){
            double phase=2*Math.PI*1900*j/hz;cos[j]=Math.cos(phase);sin[j]=-Math.sin(phase);
        }
        for(int j=0;j<window;j++)weights[j]=.5-.5*Math.cos(2*Math.PI*j/(window-1));
        Arrays.fill(pixels,0xff192733);
    }
    int samples(double ms){return (int)Math.round(rate*ms/1000);}
    public void accept(int value){
        if(rows==mode.h)return;
        int p=n%window,k=n%cos.length,l=n%lag;
        real[p]=value*cos[k];imag[p]=value*sin[k];
        double i=0,q=0;
        for(int j=0;j<window;j++){
            if(++p==window)p=0;
            i+=weights[j]*real[p];q+=weights[j]*imag[p];
        }
        double hz=1900+Math.atan2(q*prevI[l]-i*prevQ[l],i*prevI[l]+q*prevQ[l])*rate/(2*Math.PI*lag);
        prevI[l]=i;prevQ[l]=q;n++;
        if(mode.scottie())history[n%history.length]=(float)hz;
        if(hz>1070&&hz<1350)sync++;
        else{
            if(sync>=samples(mode.sync*.68)&&sync<=samples(mode.sync*1.32)&&(last<0||n-last>samples((mode.sync+mode.length)*.94))){
                measureSync(n);
                if(last>=0&&n-last>samples(185))cr=null;
                pos=0;last=n;origin=n;
                if(mode.scottie()&&n<samples(2*mode.scan+10.5))pos=-1;
            }
            sync=0;
        }
        if(pos>=0){
            line[pos++]=(float)hz;
            if(pos==line.length){pos=-1;if(mode==Mode.R36)decode();else colorLine();}
        }
    }
    double avg(double start,double duration){
        int a=samples(start),b=Math.min(line.length,Math.max(a+1,samples(start+duration)));
        double sum=0;
        for(int j=a;j<b;j++)sum+=line[j];
        return sum/(b-a);
    }
    double[] channel(double start,int width){
        double[] values=new double[width];
        for(int x=0;x<width;x++)values[x]=(avg(start+.275*x,.275)-1500)*255/800;
        return values;
    }
    static int clamp(double x){return Math.max(0,Math.min(255,(int)Math.round(x)));}
    int intensity(double start,double length,int x){
        double step=length/mode.w;
        int a=samples(start+x*step),b=Math.max(a+1,samples(start+(x+1)*step));
        double sum=0;
        for(int j=a;j<b;j++)sum+=j<0?history[Math.floorMod(origin+j,history.length)]:line[Math.min(j,line.length-1)];
        return clamp((sum/(b-a)-1500)*255/800);
    }
    int rgb(int r,int g,int b){return 0xff000000|(r<<16)|(g<<8)|b;}
    int yuv(int y,double v,double u){return rgb(clamp(y+1.402*v),clamp(y-.344136*u-.714136*v),clamp(y+1.772*u));}
    void colorLine(){
        double t=mode.scan;
        boolean pd=mode.sync==20;
        for(int x=0;x<mode.w;x++){
            int k=rows*mode.w+x;
            if(mode==Mode.R72){
                pixels[k]=yuv(intensity(3,138,x),intensity(147,69,x)-127.5,intensity(222,69,x)-127.5);
            }else if(pd){
                double cr=intensity(2.08+t,t,x)-127.5,cb=intensity(2.08+2*t,t,x)-127.5;
                pixels[k]=yuv(intensity(2.08,t,x),cr,cb);
                pixels[k+mode.w]=yuv(intensity(2.08+3*t,t,x),cr,cb);
            }else if(mode.scottie()){
                pixels[k]=rgb(intensity(1.5,t,x),intensity(-10.5-2*t,t,x),intensity(-9-t,t,x));
            }else if(mode==Mode.W180){
                pixels[k]=rgb(intensity(.5,t,x),intensity(.5+t,t,x),intensity(.5+2*t,t,x));
            }else{
                pixels[k]=rgb(intensity(1.716+2*t,t,x),intensity(.572,t,x),intensity(1.144+t,t,x));
            }
        }
        rows+=pd?2:1;
        if(rows%8==0)listener.frame(pixels.clone(),rows);
    }
    void decode(){
        // Times measured from the end of the 9 ms horizontal sync pulse.
        double sep=avg(92,2.5);
        if(Math.abs(sep-1500)<175){y0=channel(3,320);cr=channel(97,160);return;}
        if(cr==null||Math.abs(sep-2300)>175)return;
        double[] y1=channel(3,320),cb=channel(97,160);
        for(int j=0;j<2;j++){
            for(int x=0;x<320;x++){
                double y=(j==0?y0:y1)[x],v=cr[x/2]-127.5,u=cb[x/2]-127.5;
                pixels[rows*320+x]=0xff000000|(clamp(y+1.402*v)<<16)|(clamp(y-.344136*u-.714136*v)<<8)|clamp(y+1.772*u);
            }
            rows++;
        }
        cr=null;
        if(rows%8==0)listener.frame(pixels.clone(),rows);
    }
    public void finish(){
        for(int j=0;j<window+lag;j++)accept(0);
        if(rows>0&&rows%8!=0)listener.frame(pixels.clone(),rows);
    }
    static int word(DataInputStream in)throws IOException{return Short.reverseBytes(in.readShort())&65535;}
    public static Robot36 wav(InputStream source,Listener listener)throws IOException{
        return wav(source,listener,Mode.R36);
    }
    public static Robot36 wav(InputStream source,Listener listener,Mode mode)throws IOException{
        return wav(source,listener,mode,0);
    }
    // Stereo channels may carry unrelated signals, or be out of phase.
    public static Robot36 wav(InputStream source,Listener listener,Mode mode,int channel)throws IOException{
        if(channel<0||channel>2)throw new IOException("Неверный канал");
        DataInputStream in=new DataInputStream(new BufferedInputStream(source,65536));
        IOException format=new IOException("Нужен WAV PCM 16 бит, моно или стерео");
        if(in.readInt()!=0x52494646)throw format;
        in.readInt();if(in.readInt()!=0x57415645)throw format;
        int channels=0,rate=0,metadataLeft=16*1024*1024;
        for(int chunks=0;chunks<2048;chunks++){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            int type=in.readInt(),size=Integer.reverseBytes(in.readInt());
            if(size<0)throw format;
            if(type==0x666d7420){
                if(size<16||word(in)!=1)throw format;
                channels=word(in);rate=Integer.reverseBytes(in.readInt());in.readInt();word(in);
                if(word(in)!=16||channels<1||channels>2)throw format;
                size-=16;
            }else if(type==0x64617461&&channels>0){
                if(size==0||size%(channels*2)!=0||rate<8000||rate>96000)throw format;
                Robot36 r=new Robot36(rate,listener,mode);
                int frames=Math.min(size/(channels*2),rate*360);
                for(int j=0;j<frames&&r.rows<mode.h;j++){
                    if((j&4095)==0&&Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                    int v=(short)word(in);if(channels==2){
                        int right=(short)word(in);
                        if(channel==0)v=(v+right)/2;else if(channel==2)v=right;
                    }
                    r.accept(v);
                }
                r.finish();return r;
            }
            if(size>metadataLeft)throw format;
            size+=size%2;metadataLeft-=size;
            while(size>0){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                int skipped=in.skipBytes(size);
                if(skipped==0){in.readByte();skipped=1;}
                size-=skipped;
            }
        }
        throw format;
    }
}
