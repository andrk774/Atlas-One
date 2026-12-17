package ru.atlas;

import android.view.*;
import android.os.*;
import android.widget.Button;
import org.json.JSONObject;
import java.util.*;

final class PreviewStats implements Window.OnFrameMetricsAvailableListener {
    private final Window window;
    private final Button header;
    private final LabTools tools;
    private final long[] times=new long[6000];
    private long start,last;
    private int count,slow,missed;
    private boolean ended;
    PreviewStats(Window w,Button b,LabTools t){
        window=w;header=b;tools=t;
        start=last=SystemClock.elapsedRealtime();
        tools.metrics();
        w.addOnFrameMetricsAvailableListener(this,new Handler(Looper.getMainLooper()));
    }
    public void onFrameMetricsAvailable(Window w,FrameMetrics m,int lost){
        if(ended)return;
        long nanos=m.getMetric(FrameMetrics.TOTAL_DURATION);
        if(nanos<0)return;
        times[count++%times.length]=nanos;
        if(nanos>50000000)slow++;
        missed+=lost;
        long now=SystemClock.elapsedRealtime();
        if(now-last>=1000){
            header.setText("‹   "+Math.round(1000.0*count/Math.max(1,now-start))+" кадр/с   ·   >50 мс  "+slow+"   ·   Завершить");
            last=now;
        }
    }
    String finish(){
        ended=true;window.removeOnFrameMetricsAvailableListener(this);
        long elapsed=Math.max(1,SystemClock.elapsedRealtime()-start);
        long[] sample=Arrays.copyOf(times,Math.min(count,times.length));
        Arrays.sort(sample);
        try{
            return new JSONObject().put("kind","preview").put("seconds",elapsed/1000.0)
                .put("fps",Math.round(count*10000.0/elapsed)/10.0).put("slow",slow)
                .put("lost",missed).put("frames",count).put("stats",new JSONObject(tools.metrics()))
                .put("p95",count>0?Math.round(sample[(int)Math.ceil(sample.length*.95)-1]/100000.0)/10.0:0).toString();
        }catch(Exception e){return "{}";}
    }
}
