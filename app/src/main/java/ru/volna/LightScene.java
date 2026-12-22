package ru.volna;

import android.graphics.Color;
import org.json.*;
import java.util.*;
import java.util.regex.*;

/** Validated preview. No transport address or operation is accepted from a prompt. */
final class LightScene {
    static final String[] FX={"Ровный свет","Дыхание","Радуга","Волна","Свеча"};
    static final int[] IDS={0,2,9,11,88};
    final int rgb,level,kelvin,fx,speed;
    LightScene(int color,int brightness,int white,int effect,int rate){
        if(brightness<1||brightness>100||white!=0&&(white<1900||white>10000)
            ||effect<0||effect>=FX.length||rate<1||rate>100)throw new IllegalArgumentException();
        kelvin=white;rgb=white==0?color|0xff000000:white(white);
        level=brightness;fx=effect;speed=rate;
    }
    static int clip(double x){return (int)Math.max(0,Math.min(255,Math.round(x)));}
    static int white(int k){
        double t=k/100.0;
        return Color.rgb(t<=66?255:clip(329.699*Math.pow(t-60,-.133205)),
            clip(t<=66?99.471*Math.log(t)-161.12:288.122*Math.pow(t-60,-.075515)),
            t>=66?255:t<=19?0:clip(138.518*Math.log(t-10)-305.045));
    }
    static LightScene initial(){return new LightScene(0xfff8a85e,70,0,0,50);}
    String hex(){return String.format(Locale.ROOT,"#%06X",rgb&0xffffff);}
    String title(){return (kelvin==0?hex():kelvin+" К")+"  ·  "+level+"%  ·  "+FX[fx];}
    LightScene color(int c){return new LightScene(c,level,0,fx,speed);}
    LightScene brightness(int b){return new LightScene(rgb,b,kelvin,fx,speed);}
    LightScene warmth(int k){return new LightScene(rgb,level,k,0,speed);}
    LightScene effect(int f){return new LightScene(rgb,level,kelvin,f,speed);}
    LightScene rate(int value){return new LightScene(rgb,level,kelvin,fx,value);}
    JSONObject json()throws JSONException{
        return new JSONObject().put("rgb",hex()).put("brightness",level).put("kelvin",kelvin)
            .put("effect",fx).put("speed",speed);
    }
    private static int number(JSONObject o,String key,int fallback)throws JSONException{
        if(!o.has(key))return fallback;
        Object n=o.get(key);if(!(n instanceof Integer))throw new JSONException(key);
        return (Integer)n;
    }
    static LightScene read(JSONObject o)throws JSONException{
        String c=o.getString("rgb");
        if(!c.matches("#[0-9a-fA-F]{6}"))throw new JSONException("rgb");
        return new LightScene(Color.parseColor(c),number(o,"brightness",70),number(o,"kelvin",0),
            number(o,"effect",0),number(o,"speed",50));
    }
    static LightScene restore(String value){
        try{return read(new JSONObject(value));}catch(Exception bad){return initial();}
    }
    static boolean confirmed(JSONObject sent,JSONObject reply){
        try{
            if(sent.getBoolean("on")!=reply.getBoolean("on")||sent.getInt("bri")!=reply.getInt("bri"))return false;
            JSONObject target=sent.getJSONObject("seg");
            JSONArray expected=target.getJSONArray("col").getJSONArray(0);
            Object seg=reply.get("seg");
            JSONObject active=seg instanceof JSONArray?((JSONArray)seg).getJSONObject(0):(JSONObject)seg;
            for(String key:new String[]{"fx","sx","pal"})if(target.getInt(key)!=active.getInt(key))return false;
            if(target.has("cct")){
                int actual=active.getInt("cct"),kelvin=target.getInt("cct");
                // WLED can report calibrated kelvin or the raw 0..255 colour-temperature slider.
                if(actual!=kelvin&&actual!=(kelvin-1900)/32)return false;
            }
            JSONArray actual=active.getJSONArray("col").getJSONArray(0);
            for(int i=0;i<expected.length();i++)if(expected.getInt(i)!=actual.getInt(i))return false;
            return true;
        }catch(JSONException|ClassCastException e){return false;}
    }
    JSONObject wled()throws JSONException{
        JSONArray primary=new JSONArray().put(Color.red(rgb)).put(Color.green(rgb)).put(Color.blue(rgb));
        JSONObject seg=new JSONObject().put("col",new JSONArray().put(primary)).put("fx",IDS[fx])
            .put("sx",Math.round(speed*2.55f)).put("pal",0);
        if(kelvin!=0)seg.put("cct",kelvin);
        return new JSONObject().put("on",true).put("bri",Math.round(level*2.55f)).put("seg",seg);
    }
    // A spoken instruction always produces a preview, never an immediate command.
    static boolean cancel(String s){
        for(String token:s.toLowerCase(Locale.ROOT).split("[^а-яёa-z]+"))
            if(Arrays.asList("не","нет","отмена","отмени","стоп","без","cancel","stop","don't").contains(token))return true;
        return false;
    }
    static int power(String raw){
        if(cancel(raw))return 0;
        String s=raw.toLowerCase(Locale.ROOT).replaceAll("[^а-яёa-z]+"," ").trim();
        if(s.matches("(включи|включить|зажги|выключи|выключить|погаси)( свет| ленту| подсветку)?"))
            return s.startsWith("включ")||s.startsWith("зажги")?LedBle.ON:LedBle.OFF;
        return 0;
    }
    static LightScene phrase(String raw,LightScene current){
        String s=raw.toLowerCase(Locale.ROOT).replace('ё','е');
        if(cancel(s)||s.matches("(?s).*[-−]\\s*\\d.*"))return null;
        LightScene result=current;
        String[] names={"красн","оранж","желт","зелен","голуб","син","фиолет","розов","бирюз","бел","red","green","blue"};
        int[] codes={0xff2536,0xff8a25,0xffdc30,0x23ff79,0x51d7ff,0x365dff,0xa760ff,0xff6ba7,0x26fcd5,0xffffff,0xff0000,0x00ff00,0x0000ff};
        for(int i=0;i<names.length;i++)if(s.contains(names[i])){result=result.color(codes[i]).effect(0);break;}
        if(s.contains("тепл"))result=result.warmth(2700);
        if(s.contains("холод"))result=result.warmth(6500);
        if(s.contains("рассвет"))result=result.warmth(2800).brightness(25);
        if(s.contains("закат"))result=result.color(0xff6d45).brightness(40).effect(1);
        if(s.contains("ночник"))result=result.warmth(2100).brightness(9);
        if(s.contains("чтени"))result=result.warmth(4100).brightness(85);
        if(s.contains("радуг"))result=result.effect(2);
        if(s.contains("дыхани"))result=result.effect(1);
        if(s.contains("волн"))result=result.effect(3);
        if(s.contains("свеч"))result=result.effect(4);
        if(s.contains("ровн"))result=result.effect(0);
        Matcher m=Pattern.compile("(?<![-0-9])([0-9]{1,5})\\s*(%|процент|кельвин|[кk](?![a-zа-я]))?").matcher(s);
        while(m.find()){
            int n=Integer.parseInt(m.group(1));
            if(m.group(2)!=null&&m.group(2).matches("кельвин|к|k")){
                if(n<1900||n>10000)return null;
                result=result.warmth(n);
            }else if(n>=1&&n<=100)result=result.brightness(n);
            else return null;
        }
        return result==current?null:result;
    }
    static String prompt(String request){
        return "Choose an LED scene for the description. Return only a JSON object with rgb (#RRGGBB), brightness (integer 1-100), kelvin (0 for RGB, or 1900-10000 for white), effect (0 solid,1 breathe,2 rainbow,3 scan,4 candle), speed (1-100). No other fields. Description: "+JSONObject.quote(request);
    }
}
