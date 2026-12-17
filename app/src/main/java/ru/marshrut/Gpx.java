package ru.marshrut;

import android.util.Xml;
import org.json.*;
import org.xmlpull.v1.*;
import java.io.*;

final class Gpx {
    static String toGeo(String data)throws Exception{
        if(!data.trim().startsWith("<"))return data;
        if(data.contains("<!DOCTYPE"))throw new IOException("GPX с DTD не поддерживается");
        XmlPullParser x=Xml.newPullParser();
        x.setInput(new StringReader(data));
        if(x.nextTag()!=XmlPullParser.START_TAG||!"gpx".equals(x.getName()))throw new IOException("Нужен GPX");
        JSONArray features=new JSONArray();
        for(int e=x.next();e!=XmlPullParser.END_DOCUMENT;e=x.next()){
            if(e!=XmlPullParser.START_TAG||!x.getName().matches("trkpt|wpt|rtept"))continue;
            if(features.length()>=500)throw new IOException("Разделите маршрут на части по 500 точек");
            String lat=x.getAttributeValue(null,"lat"),lon=x.getAttributeValue(null,"lon");
            if(lat==null||lon==null)throw new IOException("Пропущены координаты");
            int depth=x.getDepth();String label="";
            while((e=x.next())!=XmlPullParser.END_DOCUMENT){
                if(e==XmlPullParser.END_TAG&&x.getDepth()==depth)break;
                if(e==XmlPullParser.START_TAG&&x.getDepth()==depth+1&&"name".equals(x.getName()))label=x.nextText();
            }
            features.put(new JSONObject().put("type","Feature").put("properties",new JSONObject().put("name",label))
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
            x.startTag(null,"trkpt").attribute(null,"lat",row.getString(1)).attribute(null,"lon",row.getString(2));
            x.startTag(null,"name").text(row.getString(0)).endTag(null,"name").endTag(null,"trkpt");
        }
        x.endTag(null,"trkseg").endTag(null,"trk").endTag(null,"gpx");
        x.endDocument();return out.toString().getBytes("UTF-8");
    }
}
