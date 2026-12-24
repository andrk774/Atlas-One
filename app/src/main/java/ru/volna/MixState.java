package ru.volna;

import org.json.*;
import java.util.*;
import java.io.IOException;

/** Portable, versioned console settings. No file handles, permissions or routes in a scene. */
final class MixState {
    static final int N=7, RATE=44100, BLOCK=512, MAX_ZONES=10;
    static final String[] MODELS={"Студия","PRX ONE","EON ONE MK2","EON ONE COMPACT",
        "EON 710","EON 712","EON 715","PRX 908","PRX 912","PRX 915","PRX 925","PRX 935",
        "EON 718S","PRX 915XLF","PRX 918XLF"};
    static final int[] EQ={12,8,8,8,8,8,8,12,12,12,12,12,6,6,6};
    static final int[] INPUTS={7,7,5,4,2,2,2,3,3,3,3,3,0,0,0};
    // Packed indices are stable within schema 1. Ranges apply both to controls and imported scenes.
    static final int LEVEL=0,MUTE=1,SOLO=2,PAN=3,GROUP=4,SENSOR=5,SENS=6,REVERB=7,ECHO=8,CHORUS=9,
        GATE=10,COMP=11,RATIO=12,ATTACK=13,REL=14,PRE=15;
    static final int[] CH={-6,0,0,0,0,0,0,0,0,0,-80,0,3,10,150,0};
    static final int[] CMIN={-80,0,0,-100,0,0,-24,0,0,0,-80,-48,1,1,30,0};
    static final int[] CMAX={6,1,1,100,4,1,24,100,100,100,-15,0,12,100,1500,1};
    static final int MASTER=0,SILENT=1,LIMIT=2,DUCK=3,THRESH=4,RANGE=5,RECOVER=6,TIME=7,
        FEEDBACK=8,ROOM=9,MOD=10,FX=11,FXMUTE=12,NOTCH=13,BEFORE=14;
    static final int[] MAIN={-3,0,-1,0,-28,15,450,375,30,54,9,-3,0,0,0};
    static final int[] MMIN={-80,0,-24,0,-60,0,40,40,0,0,1,-80,0,0,0};
    static final int[] MMAX={6,1,0,1,-4,48,3500,1500,85,92,30,6,1,1,1};
    static final int MODEL=0,VOL=1,OFF=2,LINK=3,DELAY=4,LP=5,INVERT=6,STEREO=7;
    static final int[] ZONE={0,0,0,0,0,0,0,0};
    static final int[] ZMIN={0,-80,0,0,0,0,0,0},ZMAX={14,6,1,4,500,250,1,2};
    final int[] main=MAIN.clone(),group=new int[5],zoneGroup=new int[5];
    final int[][] ch=new int[N][],eq=new int[N][];
    final String[] names=new String[N];
    static final class Zone {
        int[] set=ZONE.clone(),eq=bands(12);
        String title="Главный выход";
        Zone(int model){model(model);}
        void model(int i){
            set[MODEL]=i;eq=bands(EQ[i]);set[LP]=i>=12?100:0;
            title=MODELS[i];
        }
        Zone copy(){Zone z=new Zone(0);z.set=set.clone();z.eq=eq.clone();z.title=title;return z;}
    }
    final ArrayList<Zone> zones=new ArrayList<>();
    int selected;
    Zone out(){return zones.get(selected);}
    MixState(){
        for(int i=0;i<N;i++){ch[i]=CH.clone();eq[i]=bands(4);names[i]="Канал "+(i+1);}
        zones.add(new Zone(0));
    }
    MixState copy(){
        MixState m=new MixState();m.selected=selected;m.zones.clear();
        for(Zone z:zones)m.zones.add(z.copy());
        System.arraycopy(main,0,m.main,0,main.length);
        System.arraycopy(group,0,m.group,0,5);System.arraycopy(zoneGroup,0,m.zoneGroup,0,5);
        for(int i=0;i<N;i++){m.names[i]=names[i];m.ch[i]=ch[i].clone();m.eq[i]=eq[i].clone();}
        return m;
    }
    // Frequency in Hz, gain in dB, Q in tenths.
    static int[] bands(int count){
        int[] b=new int[3*count];
        for(int i=0;i<count;i++){b[3*i]=(int)Math.round(50*Math.pow(280.,i/(count-1.)));b[3*i+2]=10;}
        return b;
    }
    static String clean(String s){return s.replaceAll("[\\p{Cntrl}\\p{Cf}]","").trim();}
    static String name(String s){
        s=clean(s);
        if(s.isEmpty()||s.length()>42)throw new IllegalArgumentException("Название от 1 до 42 символов");
        return s;
    }
    static JSONArray array(int[] xs){JSONArray a=new JSONArray();for(int x:xs)a.put(x);return a;}
    String encode(){
        JSONArray inputs=new JSONArray(),outputs=new JSONArray();
        for(int i=0;i<N;i++)inputs.put(new JSONArray().put(names[i]).put(array(ch[i])).put(array(eq[i])));
        for(Zone z:zones)outputs.put(new JSONArray().put(z.title).put(array(z.set)).put(array(z.eq)));
        return new JSONArray().put("AtlasMix/1").put(array(main)).put(array(group)).put(inputs)
                .put(array(zoneGroup)).put(outputs).put(selected).toString();
    }
    static int number(Object v,int min,int max)throws IOException{
        if(!(v instanceof Integer)||(int)v<min||(int)v>max)throw new IOException("Значение вне диапазона");
        return (int)v;
    }
    static void read(JSONArray a,int[] dst,int[] min,int[] max)throws Exception{
        if(a.length()!=dst.length)throw new IOException();
        for(int i=0;i<dst.length;i++)dst[i]=number(a.get(i),min[i%min.length],max[i%max.length]);
    }
    static void curve(JSONArray a,int[] b)throws Exception{
        read(a,b,new int[]{20,-15,2},new int[]{20000,15,120});
    }
    static JSONArray document(String src)throws Exception{
        // Bound structure depth before handing untrusted documents to Android's recursive parser.
        int level=0;boolean str=false;
        for(int i=0;i<src.length();i++){
            char c=src.charAt(i);
            if(str){if(c=='\\')i++;else if(c=='"')str=false;continue;}
            if(c=='"')str=true;
            else if(c=='['){if(++level>4)throw new IOException();}
            else if(c==']'){if(--level<0)throw new IOException();}
            else if("0123456789-, \t\n\r".indexOf(c)<0)throw new IOException();
        }
        if(str||level!=0)throw new IOException();
        JSONTokener parser=new JSONTokener(src);JSONArray r=new JSONArray(parser);
        if(parser.nextClean()!=0)throw new IOException();
        return r;
    }
    static MixState decode(String src)throws Exception{
        if(src.length()>32768)throw new IOException();
        JSONArray r=document(src);
        if(r.length()!=7||!"AtlasMix/1".equals(r.get(0)))throw new IOException();
        MixState m=new MixState();
        read(r.getJSONArray(1),m.main,MMIN,MMAX);
        read(r.getJSONArray(2),m.group,new int[]{-80},new int[]{6});
        read(r.getJSONArray(4),m.zoneGroup,new int[]{-80},new int[]{6});
        if(m.group[0]!=0||m.zoneGroup[0]!=0)throw new IOException();
        JSONArray ins=r.getJSONArray(3),outs=r.getJSONArray(5);
        if(ins.length()!=N||outs.length()<1||outs.length()>MAX_ZONES)throw new IOException();
        for(int i=0;i<N;i++){
            JSONArray a=ins.getJSONArray(i);m.names[i]=name((String)a.get(0));
            read(a.getJSONArray(1),m.ch[i],CMIN,CMAX);curve(a.getJSONArray(2),m.eq[i]);
        }
        m.zones.clear();
        for(int i=0;i<outs.length();i++){
            JSONArray a=outs.getJSONArray(i);Zone z=new Zone(0);z.title=name((String)a.get(0));
            read(a.getJSONArray(1),z.set,ZMIN,ZMAX);int fields=a.getJSONArray(2).length();
            if(fields!=18&&fields!=24&&fields!=36)throw new IOException();
            z.eq=bands(fields/3);
            curve(a.getJSONArray(2),z.eq);m.zones.add(z);
        }
        m.selected=number(r.get(6),0,m.zones.size()-1);return m;
    }
}
