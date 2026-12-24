package ru.volna;

import java.io.*;
import java.nio.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static ru.volna.MixState.*;

/** Finite numeric fixtures only. No playback or microphone in host tests. */
public class MixEngineTest {
    MixState m=new MixState();
    MixEngine fx=new MixEngine();
    short[] out=new short[2*BLOCK];
    short[][] src=new short[N][];
    void set(int i,int value){
        src[i]=new short[2*BLOCK];Arrays.fill(src[i],(short)value);
    }
    void run(int blocks,float trigger){
        for(int i=0;i<blocks;i++)fx.mix(m,src,BLOCK,trigger,out,false);
    }
    int tail(){return out[out.length-2];}
    @Test public void sumMuteSoloPanning(){
        set(0,8000);set(1,4000);run(2,0);assertEquals(4258,tail(),3);
        m=m.copy();m.ch[0][SOLO]=1;run(5,0);assertEquals(2838,tail(),3);
        m=m.copy();m.ch[0][PAN]=100;run(5,0);assertEquals(0,tail(),1);assertEquals(2838,out[out.length-1],3);
        m=m.copy();m.ch[0][MUTE]=1;run(5,0);assertEquals(0,out[out.length-1],1);
    }
    @Test public void limiterAndMasterMute(){
        for(int i=0;i<N;i++)set(i,32000);
        m.main[LIMIT]=-6;run(2,0);assertEquals(16422,tail(),3);
        m=m.copy();m.main[SILENT]=1;run(5,0);assertEquals(0,tail(),1);
    }
    @Test public void microphoneIsControlOnly(){
        set(0,9000);m.main[DUCK]=1;m.main[RECOVER]=40;run(1,0);int base=tail();
        run(8,1);assertTrue(tail()<base*.22);run(40,0);assertEquals(base,tail(),2);
        set(0,0);run(2,1);assertEquals(0,tail());
    }
    @Test public void channelSensorAndGroups(){
        m.main[DUCK]=1;m.ch[1][SENSOR]=1;m.ch[1][PAN]=-100;
        set(0,8000);set(1,8000);run(6,0);assertTrue(tail()>3000&&out[out.length-1]<650);
        m=m.copy();m.ch[0][GROUP]=m.ch[1][GROUP]=1;m.group[1]=-80;run(5,0);assertEquals(0,tail(),1);
    }
    @Test public void compressedAndGated(){
        m.ch[0][GATE]=-35;set(0,80);run(25,0);assertEquals(0,tail(),1);
        m=m.copy();m.ch[0][COMP]=-30;m.ch[0][RATIO]=8;
        set(0,20000);run(18,0);assertTrue(tail()>0&&tail()<1000);
    }
    @Test public void outputDelayAndPolarity(){
        set(0,0);src[0][0]=16000;m.out().set[DELAY]=10;m.out().set[INVERT]=1;run(1,0);
        assertEquals(0,out[0]);assertTrue(out[882]<-5000);assertEquals(0,out[883]);
    }
    @Test public void sendsActuallyReturn(){
        for(int effect:new int[]{ECHO,REVERB,CHORUS}){
            fx=new MixEngine();m=new MixState();set(0,0);src[0][0]=12000;src[0][1]=12000;
            m.ch[0][effect]=75;m.main[TIME]=45;run(1,0);set(0,0);
            int max=0;for(int i=0;i<8;i++){run(1,0);for(short x:out)max=Math.max(max,Math.abs(x));}
            assertTrue("effect "+effect,max>200);
        }
    }
    @Test public void dryVsEqAndMixOut(){
        set(0,0);src[0][0]=12000;m.main[BEFORE]=1;m.main[MASTER]=-18;run(1,0);int dry=out[0];
        m=m.copy();m.eq[0][10]=12;run(1,0);assertNotEquals(dry,out[0]);
        m=new MixState();m.main[BEFORE]=1;m.main[MASTER]=-18;
        fx=new MixEngine();fx.mix(m,src,BLOCK,0,out,true);assertTrue(out[0]>dry*7);
    }
    @Test public void stereoPcmReadSeekEndAndHeader()throws Exception{
        File tmp=File.createTempFile("mix-test",".pcm");
        try{
            try(OutputStream o=new FileOutputStream(tmp)){o.write(new byte[]{9,0,8,0,7,0,6,0});}
            File[] list=new File[N];list[2]=tmp;
            try(MixTransport.Sources f=new MixTransport.Sources(list,1)){
                f.read(12);assertEquals(7,f.inputs[2][0]);assertEquals(6,f.inputs[2][1]);assertEquals(0,f.inputs[2][2]);
                f.read(12);assertEquals(0,f.inputs[2][0]);
            }
            ByteBuffer head=ByteBuffer.wrap(MixTransport.wav(44100)).order(ByteOrder.LITTLE_ENDIAN);
            assertEquals(44,head.remaining());assertEquals(176400,head.getInt(40));assertEquals(44100,head.getInt(24));
            assertThrows(IOException.class,()->MixTransport.wav(1L<<31));
        }finally{tmp.delete();}
    }
}
