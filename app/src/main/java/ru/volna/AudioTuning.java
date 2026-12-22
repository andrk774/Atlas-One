package ru.volna;

import android.content.SharedPreferences;
import org.json.JSONArray;
import java.util.Arrays;

/** Equalizer settings belong to the current library and output, not the Android mixer. */
final class AudioTuning {
    static final String[] NAMES={"Музыка","Кино","Игры","Разговор"};
    static final String[] BAND={"60","170","310","600","1к","3к","6к","12к","14к","16к"};
    private static final int[][] PRESETS={
        {3,2,0,-1,0,1,2,2,1,0},
        {5,3,0,-1,1,3,2,1,0,0},
        {1,0,-2,-1,2,4,3,1,0,-1},
        {-7,-5,-3,-1,3,4,2,0,-3,-5}
    };
    final SharedPreferences db;
    final String route;
    final int[] bands=new int[10];
    int balance,space;
    AudioTuning(SharedPreferences db,String route){
        this.db=db;this.route=route;
        try{
            JSONArray values=new JSONArray(db.getString("eq:"+route,db.getString("eq","[]")));
            for(int i=0;i<10;i++)bands[i]=limit(values.optInt(i,0),-20,20);
        }catch(Exception ignored){}
        balance=limit(db.getInt("pan:"+route,0),-100,100);
        space=limit(db.getInt("space:"+route,0),0,100);
    }
    static int limit(int n,int min,int max){return Math.max(min,Math.min(n,max));}
    void preset(int index){
        if(index==-1)Arrays.fill(bands,0);
        else System.arraycopy(PRESETS[index],0,bands,0,10);
    }
    int current(){
        for(int i=0;i<PRESETS.length;i++)if(Arrays.equals(bands,PRESETS[i]))return i;
        return -1;
    }
    void save(){
        JSONArray list=new JSONArray();
        for(int n:bands)list.put(n);
        db.edit().putString("eq:"+route,list.toString()).putInt("pan:"+route,balance)
            .putInt("space:"+route,space).apply();
    }
    static double energy(int[] gains){
        double sum=0;
        for(int db:gains)sum+=Math.pow(10,db/10.0);
        return 10*Math.log10(sum/gains.length);
    }
    static float attenuation(int percent){
        return (float)(20*Math.log10(Math.max(0.0001,1-limit(percent,0,100)/100.0)));
    }
}
