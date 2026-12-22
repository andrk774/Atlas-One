package ru.marshrut;

import android.util.Xml;
import org.json.*;
import org.xmlpull.v1.*;
import java.io.*;
import java.util.*;
import java.time.Instant;

final class Gpx {
    // The optional fifth column travels with a stop. Segment membership does not
    // depend on the current order, including after reversing or filtering a trip.
    static JSONObject metadata(JSONArray row){return row==null?null:row.optJSONObject(4);}
    static String segment(JSONArray row){
        JSONObject m=metadata(row);return m==null?"":m.optString("segment","");
    }
    static boolean linked(JSONArray a,JSONArray b){return segment(a).equals(segment(b));}
    static double height(JSONArray row){
        JSONObject m=metadata(row);return m==null?Double.NaN:m.optDouble("ele",Double.NaN);
    }
    static long time(JSONArray row){
        JSONObject m=metadata(row);return m==null?Long.MIN_VALUE:m.optLong("stamp",Long.MIN_VALUE);
    }
    static double[] cumulative(JSONArray rows){
        double[] result=new double[rows.length()];
        for(int i=1;i<result.length;i++){
            JSONArray a=rows.optJSONArray(i-1),b=rows.optJSONArray(i);
            result[i]=result[i-1]+(linked(a,b)?Main.distance(a,b):0);
        }
        return result;
    }
    static String summary(JSONArray rows){
        if(rows.length()==0)return "";
        double[] path=cumulative(rows);
        int gaps=0,segments=1;
        for(int i=0;i<rows.length();i++){
            if(!Double.isFinite(height(rows.optJSONArray(i))))gaps++;
            if(i>0&&!linked(rows.optJSONArray(i-1),rows.optJSONArray(i)))segments++;
        }
        return "Длина • "+Math.round(path[path.length-1])+" м • участков "+segments+
            (gaps==0?"":"\nБез высоты • "+gaps+" из "+rows.length());
    }
    static String toGeo(String data)throws Exception{
        if(!data.trim().startsWith("<"))return data;
        if(data.contains("<!DOCTYPE"))throw new IOException("GPX с DTD не поддерживается");
        XmlPullParser x=Xml.newPullParser();
        x.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
        x.setInput(new StringReader(data));
        if(x.nextTag()!=XmlPullParser.START_TAG||!"gpx".equals(x.getName()))throw new IOException("Нужен GPX");
        JSONArray features=new JSONArray();
        int segment=0;
        String batch=UUID.randomUUID().toString();
        for(int e=x.next();e!=XmlPullParser.END_DOCUMENT;e=x.next()){
            if(e!=XmlPullParser.START_TAG)continue;
            if("trkseg".equals(x.getName())||"rte".equals(x.getName())){segment++;continue;}
            if(!x.getName().matches("trkpt|wpt|rtept"))continue;
            if(features.length()>=500)throw new IOException("Разделите маршрут на части по 500 точек");
            String lat=x.getAttributeValue(null,"lat"),lon=x.getAttributeValue(null,"lon");
            if(lat==null||lon==null)throw new IOException("Пропущены координаты");
            JSONObject meta=new JSONObject().put("segment",batch+"-"+segment);
            int depth=x.getDepth();String label="";
            while((e=x.next())!=XmlPullParser.END_DOCUMENT){
                if(e==XmlPullParser.END_TAG&&x.getDepth()==depth)break;
                if(e!=XmlPullParser.START_TAG||x.getDepth()!=depth+1)continue;
                String key=x.getName();
                if("name".equals(key))label=x.nextText();
                if("ele".equals(key)){
                    String text=x.nextText().trim();
                    try{double value=Double.parseDouble(text);if(Double.isFinite(value))meta.put("ele",value);}
                    catch(NumberFormatException ignored){}
                }
                if("time".equals(key)){
                    String text=x.nextText().trim();
                    try{meta.put("stamp",Instant.parse(text).toEpochMilli());}
                    catch(java.time.DateTimeException|ArithmeticException ignored){}
                }
            }
            features.put(new JSONObject().put("type","Feature").put("properties",new JSONObject().put("name",label).put("gpx",meta))
                .put("geometry",new JSONObject().put("type","Point").put("coordinates",
                    new JSONArray().put(Double.parseDouble(lon)).put(Double.parseDouble(lat)))));
        }
        return new JSONObject().put("type","FeatureCollection").put("features",features).toString();
    }
    static byte[] track(JSONArray rows)throws Exception{
        StringWriter out=new StringWriter();
        XmlSerializer x=Xml.newSerializer();x.setOutput(out);x.startDocument("UTF-8",null);
        x.startTag(null,"gpx").attribute(null,"xmlns","http://www.topografix.com/GPX/1/1")
            .attribute(null,"version","1.1").attribute(null,"creator","Atlas One");
        x.startTag(null,"trk").startTag(null,"trkseg");
        for(int i=0;i<rows.length();i++){
            JSONArray row=rows.getJSONArray(i);
            if(i>0&&!linked(rows.getJSONArray(i-1),row))x.endTag(null,"trkseg").startTag(null,"trkseg");
            x.startTag(null,"trkpt").attribute(null,"lat",row.getString(1)).attribute(null,"lon",row.getString(2));
            if(Double.isFinite(height(row)))x.startTag(null,"ele").text(Double.toString(height(row))).endTag(null,"ele");
            if(time(row)!=Long.MIN_VALUE)x.startTag(null,"time").text(Instant.ofEpochMilli(time(row)).toString()).endTag(null,"time");
            x.startTag(null,"name").text(row.getString(0)).endTag(null,"name").endTag(null,"trkpt");
        }
        x.endTag(null,"trkseg").endTag(null,"trk").endTag(null,"gpx");
        x.endDocument();return out.toString().getBytes("UTF-8");
    }
    static final class Split {
        final double metres,millis;
        Split(double length,double time){metres=length;millis=time;}
        String pace(){
            if(!Double.isFinite(millis)||millis<=0)return "нет времени";
            long seconds=Math.round(millis/metres);
            return String.format(Locale.ROOT,"%d:%02d мин/км",seconds/60,seconds%60);
        }
    }
    // Distribute the time of each observed leg over the kilometre boundaries
    // it crosses. Never charge the distance or elapsed time between GPX segments.
    static List<Split> splits(JSONArray rows){
        ArrayList<Split> result=new ArrayList<>();
        double metres=0,millis=0;
        for(int i=1;i<rows.length();i++){
            JSONArray a=rows.optJSONArray(i-1),b=rows.optJSONArray(i);
            if(!linked(a,b))continue;
            long from=time(a),until=time(b);
            double length=Main.distance(a,b),remaining=length;
            double duration=from!=Long.MIN_VALUE&&until>=from?(double)until-from:Double.NaN;
            if(length==0){millis+=duration;continue;}
            while(remaining>1e-6){
                if(result.size()>=10000)throw new IllegalArgumentException("Разделите трек на части до 10000 км");
                double step=Math.min(1000-metres,remaining);
                metres+=step;millis+=duration*step/length;remaining-=step;
                if(metres>=1000-1e-6){result.add(new Split(1000,millis));metres=millis=0;}
            }
        }
        if(metres>=.5)result.add(new Split(metres,millis));
        return result;
    }
    static String laps(JSONArray rows){
        StringBuilder out=new StringBuilder(summary(rows)).append("\nТемп на границе километра рассчитан пропорционально расстоянию между записями.\n");
        int n=0;
        for(Split leg:splits(rows))out.append("\n").append(++n).append(". ").append(Math.round(leg.metres)).append(" м • ").append(leg.pace());
        return out.toString();
    }
}
