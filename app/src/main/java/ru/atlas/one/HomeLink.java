package ru.atlas.one;

import android.widget.*;
import android.content.Intent;
import java.io.*;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import java.net.URL;
import org.json.*;
import ru.tools.*;

final class HomeLink {
    final Hub h;
    private String base,token;
    HomeLink(Hub h){this.h=h;}
    static String origin(String text)throws Exception{
        URL u=new URL(text.trim());
        if(!u.getProtocol().equals("https")||u.getHost().length()==0||u.getUserInfo()!=null||u.getQuery()!=null||u.getRef()!=null||!(u.getPath().isEmpty()||u.getPath().equals("/")))throw new IOException();
        return "https://"+u.getAuthority();
    }
    void connect(){
        LinearLayout l=Fields.body(h);
        l.addView(Fields.note(h,"Подключите Matter, Thread, Aqara, WLED, TLED или платы ESP и Arduino через ваш Home Assistant. Для MQTT нужен настроенный брокер в Home Assistant. Укажите HTTPS-сервер с доверенным сертификатом. Токен остаётся в памяти этого экрана."));
        EditText url=h.entry(l,"Сервер","https://ha.example.org",false);
        if(base!=null)url.setText(base);
        EditText password=h.entry(l,"Токен","Токен доступа",true);
        new FieldDialog(h).setTitle("Home Assistant").setView(l).setPositiveButton("Подключить",(dlg,k)->{
            try{base=origin(url.getText().toString());}catch(Exception e){h.message("Нужен адрес HTTPS без пути и параметров");return;}
            token=password.getText().toString().trim();password.setText("");
            if(token.length()<8){h.message("Укажите токен Home Assistant");return;}
            devices();
        }).setNegativeButton("Отмена",null).show();
    }
    String request(String path,JSONObject payload)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL(base+"/api/"+path).openConnection();
        try{
            c.setConnectTimeout(7000);c.setReadTimeout(12000);c.setUseCaches(false);c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Authorization","Bearer "+token);
            if(payload!=null){
                c.setRequestMethod("POST");c.setRequestProperty("Content-Type","application/json");c.setDoOutput(true);
                try(OutputStream out=c.getOutputStream()){out.write(payload.toString().getBytes("UTF-8"));}
            }
            int code=c.getResponseCode();
            if(code/100!=2)throw new Hub.UserError("Home Assistant • HTTP "+code);
            try(InputStream input=c.getInputStream();ByteArrayOutputStream buf=new ByteArrayOutputStream()){
                byte[] block=new byte[8192];int n;
                while((n=input.read(block))>0){if(buf.size()+n>8388608)throw new Hub.UserError("Слишком большой ответ сервера");buf.write(block,0,n);}
                return buf.toString("UTF-8");
            }
        }finally{c.disconnect();}
    }
    void devices(){
        h.run(()->{
            JSONArray a=new JSONArray(request("states",null));ArrayList<JSONObject> lights=new ArrayList<>();
            for(int i=0;i<a.length();i++){
                JSONObject item=a.getJSONObject(i);
                if(item.optString("entity_id").matches("light[.][a-z0-9_]+"))lights.add(item);
            }return lights;
        },lights->{
            String[] labels=new String[lights.size()+3];
            labels[2]="Комната · выбрать светильники";labels[0]="Отправить MQTT через Home Assistant";labels[1]="Обновить список • "+lights.size()+" светильников";
            for(int i=0;i<lights.size();i++){
                JSONObject obj=lights.get(i),attr=obj.optJSONObject("attributes");
                String id=obj.optString("entity_id");
                labels[i+3]=(attr==null?id:attr.optString("friendly_name",id))+"  ·  "+obj.optString("state");
            }
            new FieldDialog(h).setTitle("Освещение и MQTT").setItems(labels,(d,k)->{
                if(k==0)mqtt();else if(k==1)devices();else if(k==2)room(lights);else lamp(lights.get(k-3));
            }).setNegativeButton("Отключиться",(d,k)->token=null).show();
        });
    }
    static boolean matches(JSONObject state,int level,JSONArray rgb)throws JSONException{
        if(!"on".equals(state.optString("state")))return false;
        JSONObject a=state.getJSONObject("attributes");
        if(Math.abs(a.getInt("brightness")-Math.round(level*255/100f))>1)return false;
        JSONArray actual=a.getJSONArray("rgb_color");
        for(int i=0;i<3;i++)if(Math.abs(actual.getInt(i)-rgb.getInt(i))>2)return false;
        return true;
    }
    void room(List<JSONObject> lights){
        if(lights.isEmpty()){h.message("Нет доступных светильников");return;}
        String[] names=new String[lights.size()];boolean[] chosen=new boolean[names.length];
        for(int i=0;i<names.length;i++){
            JSONObject attrs=lights.get(i).optJSONObject("attributes");
            String id=lights.get(i).optString("entity_id");names[i]=attrs==null?id:attrs.optString("friendly_name",id);
        }
        new FieldDialog(h).setTitle("Светильники одной комнаты").setMultiChoiceItems(names,chosen,(d,n,on)->chosen[n]=on)
            .setNegativeButton("Отмена",null).setPositiveButton("Далее",(d,n)->{
                Map<String,String> selected=new LinkedHashMap<>();
                for(int i=0;i<chosen.length;i++)if(chosen[i])selected.put(lights.get(i).optString("entity_id"),names[i]);
                if(selected.isEmpty()){h.message("Выберите светильники");return;}
                LinearLayout box=Fields.body(h);EditText level=h.entry(box,"Яркость, %","1–100",false);
                EditText rgb=h.entry(box,"Цвет","#RRGGBB",false);
                new FieldDialog(h).setTitle("Комната · "+selected.size()).setView(box).setNegativeButton("Отмена",null)
                    .setPositiveButton("Применить",(dlg,k)->{
                        String pct=level.getText().toString().trim(),color=rgb.getText().toString().trim();
                        if(!pct.matches("([1-9][0-9]?|100)")||!color.matches("#[0-9a-fA-F]{6}")){h.message("Проверьте цвет и яркость");return;}
                        int c=android.graphics.Color.parseColor(color),bri=Integer.parseInt(pct);
                        JSONArray target=new JSONArray().put(c>>16&255).put(c>>8&255).put(c&255);
                        h.run(()->{
                            StringBuilder out=new StringBuilder();
                            for(Map.Entry<String,String> item:selected.entrySet()){
                                String id=item.getKey();out.append(item.getValue()).append(" · ");
                                try{
                                    request("services/light/turn_on",new JSONObject().put("entity_id",id).put("rgb_color",target).put("brightness_pct",bri));
                                    JSONObject after=new JSONObject(request("states/"+id,null));
                                    out.append(matches(after,bri,target)?"подтверждено":"отличается или ещё не обновлено");
                                }catch(Exception unavailable){out.append("нет подтверждения");}
                                out.append('\n');
                            }
                            return out.toString();
                        },h::message);
                    }).show();
            }).show();
    }
    void lamp(JSONObject obj){
        String id=obj.optString("entity_id");
        LinearLayout box=Fields.body(h);EditText value=h.entry(box,"Яркость, %","1–100",false);
        EditText rgb=h.entry(box,"Цвет","#RRGGBB • необязательно",false);
        new FieldDialog(h).setTitle(id).setView(box).setPositiveButton("Включить",(d,k)->{
            String n=value.getText().toString().trim(),color=rgb.getText().toString().trim();
            if(!n.isEmpty()&&!n.matches("([1-9][0-9]?|100)")||!color.isEmpty()&&!color.matches("#[0-9a-fA-F]{6}")){h.message("Проверьте яркость и цвет");return;}
            h.run(()->{
                JSONObject data=new JSONObject().put("entity_id",id);
                if(!n.isEmpty())data.put("brightness_pct",Integer.parseInt(n));
                if(!color.isEmpty()){int c=android.graphics.Color.parseColor(color);data.put("rgb_color",new JSONArray().put(c>>16&255).put(c>>8&255).put(c&255));}
                return request("services/light/turn_on",data);
            },v->devices());
        }).setNeutralButton("Выключить",(d,k)->h.run(()->request("services/light/turn_off",new JSONObject().put("entity_id",id)),v->devices())).setNegativeButton("Отмена",null).show();
    }
    void mqtt(){
        LinearLayout l=Fields.body(h);
        EditText topic=h.entry(l,"Тема","home/lamp/set",false),text=h.entry(l,"Сообщение","ON",false);
        new FieldDialog(h).setTitle("Публикация MQTT").setView(l).setMessage("Команда будет отправлена без сохранения на брокере. Проверьте адрес устройства и сообщение.").setPositiveButton("Отправить",(d,k)->{
            String t=topic.getText().toString().trim(),msg=text.getText().toString();
            if(!t.matches("[a-zA-Z0-9_./-]{1,192}")||msg.isEmpty()){h.message("Проверьте тему и текст");return;}
            h.run(()->request("services/mqtt/publish",new JSONObject().put("topic",t).put("payload",msg).put("retain",false)),v->h.message("Сервер принял MQTT-команду"));
        }).setNegativeButton("Отмена",null).show();
    }
}
