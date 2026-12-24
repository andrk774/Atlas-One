package ru.volna;

import static ru.volna.MixState.*;
import java.util.Arrays;

/** One engine instance per transport. UI publishes snapshots, the audio thread owns all history. */
final class MixEngine {
    static float gain(int db){return db<=-80?0:(float)Math.pow(10,db/20.0);}
    static float smooth(int ms){return (float)(1-Math.exp(-1000.0/(ms*RATE)));}
    static float max(float l,float r){return Math.max(Math.abs(l),Math.abs(r));}
    static final class Filter {
        float b0=1,b1,b2,a1,a2;
        final float[] s=new float[4];
        void tune(int hz,int db,int q,boolean low){
            Arrays.fill(s,0);
            double w=2*Math.PI*hz/RATE,cos=Math.cos(w),a=Math.pow(10,db/40.);
            double alpha=Math.sin(w)/(low?Math.sqrt(2):q*.2),d=1+alpha/a;
            b0=(float)((low?(1-cos)/2:1+alpha*a)/d);
            b1=(float)((low?1-cos:-2*cos)/d);
            b2=low?b0:(float)((1-alpha*a)/d);
            a1=(float)(-2*cos/d);a2=(float)((1-alpha/a)/d);
        }
        float pass(float x,int k){
            float y=b0*x+s[k];
            s[k]=b1*x-a1*y+s[k+2];s[k+2]=b2*x-a2*y;
            return y;
        }
    }
    static final class Curve {
        final Filter[] f=new Filter[13];int count;int[] last;int cutoff;
        Curve(){for(int i=0;i<f.length;i++)f[i]=new Filter();}
        void set(int[] bands,int lp){
            if(Arrays.equals(bands,last)&&lp==cutoff)return;
            last=bands;cutoff=lp;count=0;
            for(int i=0;i<bands.length;i+=3)
                if(bands[i+1]!=0)f[count++].tune(bands[i],bands[i+1],bands[i+2],false);
            if(lp>0)f[count++].tune(Math.max(20,lp),0,7,true);
        }
        float apply(float x,int k){for(int i=0;i<count;i++)x=f[i].pass(x,k);return x;}
    }
    static final class Strip {
        final Curve eq=new Curve();
        float left,right,targetL,targetR,gate,threshold,exponent,attack,release,env,reduction=1;
        boolean enabled;float sendR,sendD,sendC;
        void set(int[] a,int[] b,int group,boolean solo,boolean first){
            eq.set(b,0);
            enabled=a[MUTE]==0&&(!solo||a[SOLO]>0);
            float vol=enabled?gain(a[LEVEL])*gain(group):0;
            targetL=vol*Math.min(1,1-a[PAN]*.01f);targetR=vol*Math.min(1,1+a[PAN]*.01f);
            if(first){left=targetL;right=targetR;}
            gate=gain(a[GATE]);threshold=gain(a[COMP]);exponent=1f/a[RATIO]-1;
            attack=smooth(a[ATTACK]);release=smooth(a[REL]);
            sendR=a[REVERB]*.01f;sendD=a[ECHO]*.01f;sendC=a[CHORUS]*.01f;
        }
        float dynamics(float x){
            env=Math.max(x,env*(1-release));
            float g=env<gate?0:env>threshold&&threshold<1?(float)Math.pow(env/threshold,exponent):1;
            reduction+=(g-reduction)*(g<reduction?attack:release);
            return reduction;
        }
    }
    /** A sustained, near-periodic high-level whistle can trigger one temporary notch.
        Opt-in because a held musical note can also match. */
    static final class Suppressor {
        final Filter filter=new Filter();
        int n,cross,stable,previous,hold;
        volatile int hz;
        float last,peak;
        void detect(float x){
            if(last<=0&&x>0)cross++;
            peak=Math.max(peak,Math.abs(x));last=x;
            if(++n<2048)return;
            if(peak>.12f&&cross>=18&&cross<=430&&Math.abs(cross-previous)<=1)stable++;
            else stable=0;
            if(stable>=5){
                int f=(cross+previous)*RATE/4096;
                if(Math.abs(f-hz)>24){hz=f;filter.tune(hz,-15,100,false);}
                hold=25;
            }else if(hold>0&&--hold==0)hz=0;
            previous=cross;n=cross=0;peak=0;
        }
    }
    final Strip[] strips=new Strip[N];
    final Curve eq=new Curve();
    final Suppressor suppress=new Suppressor();
    final float[] sum=new float[BLOCK*2],echo=new float[RATE*3+2],chorus=new float[4096],
        roomA=new float[2786],roomB=new float[3542],delay=new float[RATE+2];
    final float[][] bus=new float[3][BLOCK];
    final float[] peaks=new float[N+2];
    volatile float duck=1;
    int echoPos,chorPos,roomPos,delayPos,phase;
    float lim=1,lastGain;
    MixState current;
    MixEngine(){for(int i=0;i<N;i++)strips[i]=new Strip();}
    void configure(MixState m){
        boolean solo=false;
        for(int[] a:m.ch)solo|=a[SOLO]!=0;
        for(int i=0;i<N;i++)strips[i].set(m.ch[i],m.eq[i],m.group[m.ch[i][GROUP]],solo,current==null);
        eq.set(m.out().eq,m.out().set[LP]);
        if(current!=null&&current.main[NOTCH]!=m.main[NOTCH]){
            suppress.hz=0;suppress.stable=suppress.hold=0;
        }
        current=m;
    }
    // input is interleaved stereo. A null strip is silent. The phone mic is sidechain only.
    void mix(MixState m,short[][] input,int frames,float mic,short[] dst,boolean export){
        boolean first=current==null;
        if(current!=m)configure(m);
        Arrays.fill(sum,0);
        for(float[] s:bus)Arrays.fill(s,0);
        Arrays.fill(peaks,0);
        int[] a=m.main,z=m.out().set;
        float trigger=mic;
        for(int i=0;i<N;i++){
            int[] ch=m.ch[i];
            if(input[i]==null||ch[SENSOR]==0||ch[MUTE]!=0)continue;
            int peak=0;
            for(int j=0;j<frames*2;j++)peak=Math.max(peak,Math.abs((int)input[i][j]));
            trigger=Math.max(trigger,peak*gain(ch[SENS])/32768f);
        }
        float target=a[DUCK]>0&&trigger>=gain(a[THRESH])?gain(-a[RANGE]):1;
        float speed=smooth(target<duck?8:a[RECOVER]);
        float start=duck;
        for(int i=0;i<N;i++){
            short[] in=input[i];if(in==null)continue;
            Strip s=strips[i];int[] ch=m.ch[i];
            boolean key=ch[SENSOR]!=0;
            float d=start,peak=0;
            for(int j=0,k=0;j<frames;j++,k+=2){
                float l=s.eq.apply(in[k]/32768f,0),r=s.eq.apply(in[k+1]/32768f,1);
                float dyn=s.dynamics(max(l,r));
                d+=(target-d)*speed;
                float g=dyn*(key?1:d);
                s.left+=(s.targetL-s.left)*.009f;s.right+=(s.targetR-s.right)*.009f;
                float outL=l*s.left*g,outR=r*s.right*g;
                sum[k]+=outL;sum[k+1]+=outR;peak=Math.max(peak,max(outL,outR));
                float send=ch[PRE]==0?(outL+outR)*.5f:s.enabled?(l+r)*.5f*g:0;
                bus[0][j]+=send*s.sendR;bus[1][j]+=send*s.sendD;bus[2][j]+=send*s.sendC;
            }
            peaks[i]=peak;
        }
        duck=target+(start-target)*(float)Math.pow(1-speed,frames);
        float ceiling=gain(a[LIMIT]),v=a[SILENT]+z[OFF]>0?0:gain(z[VOL])*gain(m.zoneGroup[z[LINK]])*
                (export&&a[BEFORE]>0?1:gain(a[MASTER]));
        float fx=a[FXMUTE]>0?0:gain(a[FX]),feedback=a[FEEDBACK]*.01f,room=a[ROOM]*.01f;
        if(first)lastGain=v;
        int lag=a[TIME]*RATE/1000*2,offset=z[DELAY]*RATE/1000*2;
        float up=smooth(90);
        for(int j=0,k=0;j<frames;j++,k+=2){
            lastGain+=(v-lastGain)*.009f;
            phase=(phase+1)%(RATE*3);
            int mod=2*(int)(860+a[MOD]*18*Math.sin(phase*2*Math.PI/(RATE*3)));
            for(int side=0;side<2;side++){
                int e=(echoPos+echo.length-lag+side)%echo.length;
                float reflected=echo[e];echo[echoPos+side]=bus[1][j]+feedback*reflected;
                int aa=(roomPos+side)%roomA.length,bb=(roomPos+side)%roomB.length;
                float ra=roomA[aa],rb=roomB[bb];
                roomA[aa]=bus[0][j]+rb*room;roomB[bb]=bus[0][j]+ra*room;
                float ch=chorus[(chorPos+chorus.length-mod+side*39)%chorus.length];
                chorus[chorPos+side]=bus[2][j];
                float sample=sum[k+side]+fx*(reflected+(ra+rb)*.4f+ch*.65f);
                sample=eq.apply(sample,side)*(z[INVERT]==1?-1:1);
                delay[delayPos+side]=sample;
                sum[k+side]=delay[(delayPos+side+delay.length-offset)%delay.length];
            }
            echoPos=(echoPos+2)%echo.length;roomPos=(roomPos+2)%(roomA.length*roomB.length);
            chorPos=(chorPos+2)%chorus.length;delayPos=(delayPos+2)%delay.length;
            float l=sum[k],r=sum[k+1];
            if(a[NOTCH]==1){
                suppress.detect((l+r)*.5f);
                if(suppress.hz>0){l=suppress.filter.pass(l,0);r=suppress.filter.pass(r,1);}
            }
            if(z[STEREO]==1)r=l;else if(z[STEREO]==2)l=r;
            l*=lastGain;r*=lastGain;
            float peak=max(l,r);
            lim=Math.min(lim+(1-lim)*up,peak>ceiling?ceiling/peak:1);
            l*=lim;r*=lim;
            peaks[N]=Math.max(peaks[N],Math.abs(l));peaks[N+1]=Math.max(peaks[N+1],Math.abs(r));
            dst[k]=(short)Math.round(l*32767);dst[k+1]=(short)Math.round(r*32767);
        }
    }
}
