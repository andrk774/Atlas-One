package ru.atlas.one;

import android.widget.*;
import java.io.*;
import java.util.*;
import java.net.URI;
import org.json.*;
import ru.tools.*;

final class HomeLink {
    final Hub h;
    volatile RoomControl.Session session;
    String base;
    private final RoomPanel rooms;
    HomeLink(Hub h){this.h=h;rooms=new RoomPanel(this);}
    void connect(){rooms.show();}
    static String origin(String text)throws IOException{
        try{
            URI u=new URI(text.trim());
            if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getRawUserInfo()!=null||
                    u.getRawQuery()!=null||u.getRawFragment()!=null||u.getPort()>65535||u.getPort()==0||
                    u.getRawAuthority().endsWith(":")||!(u.getRawPath().isEmpty()||u.getRawPath().equals("/")))
                throw new IllegalArgumentException();
            return "https://"+u.getRawAuthority().toLowerCase(Locale.ROOT);
        }catch(Exception e){throw new IOException("Нужен адрес HTTPS без пути и параметров");}
    }
    void login(String server){
        LinearLayout l=Fields.body(h);
        l.addView(Fields.note(h,"Укажите сервер с доверенным сертификатом. Токен хранится только в памяти этого экрана. Для MQTT настройте брокер в Home Assistant."));
        EditText url=h.entry(l,"Сервер","https://ha.example.org",false);
        if(server!=null)url.setText(server);
        EditText password=h.entry(l,"Токен","Токен доступа",true);
        android.app.AlertDialog dialog=new FieldDialog(h).setTitle("Home Assistant").setView(l)
            .setPositiveButton("Подключить",null).setNegativeButton("Отмена",null).show();
        dialog.getButton(-1).setOnClickListener(v->{
            try{
                RoomControl.Session selected=new RoomControl.Session(url.getText().toString(),password.getText().toString().trim());
                password.setText("");dialog.dismiss();base=selected.origin;
                devices(selected);
            }catch(IOException bad){password.setError(bad.getMessage());}
        });
    }
    void disconnect(){
        if(session!=null)session.close();
        session=null;
    }
    void devices(){
        if(session==null){login(base);return;}
        devices(session);
    }
    private void devices(RoomControl.Session selected){
        h.run(()->{
            JSONArray a=new JSONArray(selected.request("states",null));ArrayList<JSONObject> devices=new ArrayList<>();
            for(int i=0;i<a.length();i++){
                JSONObject item=a.getJSONObject(i);
                if(RoomDevice.entity(item.optString("entity_id")))devices.add(item);
            }
            return devices;
        },devices->{
            if(!selected.active())return;
            if(session!=selected)disconnect();
            session=selected;
            String[] labels=new String[devices.size()+6];
            labels[0]="Панель комнат";labels[1]="Отправить MQTT через Home Assistant";
            labels[2]="Обновить список · "+devices.size();labels[3]="Цвет и яркость · выбрать светильники";
            labels[4]="Импортировать свет по зонам";labels[5]="Получить показания MQTT";
            List<JSONObject> lights=new ArrayList<>();
            for(int i=0;i<devices.size();i++){
                JSONObject obj=devices.get(i),attr=obj.optJSONObject("attributes");
                String id=obj.optString("entity_id");
                labels[i+6]=(attr==null?id:attr.optString("friendly_name",id))+"  ·  "+obj.optString("state")+"\n"+id;
                if(id.startsWith("light."))lights.add(obj);
            }
            new FieldDialog(h).setTitle("Home Assistant").setItems(labels,(d,k)->{
                if(k==0)connect();
                else if(k==1)mqtt(selected);
                else if(k==2)devices();
                else if(k==3)room(lights,selected);
                else if(k==4)zones(selected);
                else if(k==5)listen(selected);
                else{
                    JSONObject obj=devices.get(k-6),attr=obj.optJSONObject("attributes");
                    String id=obj.optString("entity_id"),name=attr==null?id:attr.optString("friendly_name",id);
                    if(!id.startsWith("light.")){rooms.fromServer(id,name,selected.origin);return;}
                    new FieldDialog(h).setTitle(name).setItems(new String[]{"Добавить в комнату","Цвет и яркость"},(x,n)->{
                        if(n==0)rooms.fromServer(id,name,selected.origin);else lamp(obj,selected);
                    }).show();
                }
            }).setNegativeButton("Отключиться",(d,k)->disconnect()).show();
        });
    }
    void zones(RoomControl.Session connection){
        // Area membership lives in the registry, not in /api/states.
        String template="{% set ns = namespace(rows=[]) %}{% for s in states.light %}"
            +"{% set ns.rows = ns.rows + [[s.entity_id, s.name, area_name(s.entity_id) or 'Без зоны']] %}"
            +"{% endfor %}{{ ns.rows | to_json }}";
        h.run(()->new JSONArray(connection.request("template",new JSONObject().put("template",template))),data->{
            if(!connection.active()||connection!=session)return;
            List<RoomDevice> lights=new ArrayList<>();
            for(int i=0;i<data.length();i++){
                JSONArray row=data.optJSONArray(i);
                if(row==null||!row.optString(0).startsWith("light."))continue;
                try{lights.add(new RoomDevice(RoomDevice.Link.HA,"Home Assistant",clip(row.getString(2)),
                    clip(row.getString(1)),connection.origin,row.getString(0)));}
                catch(Exception invalid){/* Skip invalid entity identifiers. */}
            }
            if(lights.isEmpty()){h.message("Нет доступных светильников");return;}
            lights.sort(Comparator.comparing((RoomDevice d)->d.room).thenComparing(d->d.name));
            boolean[] selected=new boolean[lights.size()];
            String[] names=lights.stream().map(d->d.room+" • "+d.name+"\n"+d.address).toArray(String[]::new);
            new FieldDialog(h).setTitle("Зоны Home Assistant • выберите свет")
                .setMultiChoiceItems(names,selected,(d,i,on)->selected[i]=on)
                .setNegativeButton("Отмена",null).setPositiveButton("Обновить имена и комнаты",(d,k)->{
                    if(!connection.active()||connection!=session)return;
                    int count=0;
                    for(int i=0;i<selected.length;i++)if(selected[i])try{
                        lights.get(i).save(h);count++;
                    }catch(Exception failure){h.message("Обновлено • "+count);return;}
                    h.message("Обновлено светильников • "+count);
                }).show();
        });
    }
    static String clip(String raw){
        int end=Math.min(raw.length(),40);
        if(end>0&&Character.isHighSurrogate(raw.charAt(end-1)))end--;
        return raw.substring(0,end);
    }
    void listen(RoomControl.Session connection){
        LinearLayout l=Fields.body(h);
        EditText topic=h.entry(l,"Тема показаний MQTT","home/lamp/state",false);
        l.addView(Fields.note(h,"Подписка действует, пока открыто окно. Для определения возраста нужен timestamp или ts в JSON сообщения. Может потребоваться доступ администратора Home Assistant."));
        new FieldDialog(h).setTitle("Показания MQTT").setView(l).setNegativeButton("Отмена",null)
            .setPositiveButton("Получать",(d,i)->{
                String path=topic.getText().toString().trim();
                if(!RoomDevice.topic(path)||connection!=session){h.message("Проверьте тему и подключение");return;}
                TextView view=Fields.note(h,"Ожидаем сообщение…");
                android.app.AlertDialog monitor=new FieldDialog(h).setTitle(path).setView(view).setNegativeButton("Закрыть",null).show();
                Runnable stop=connection.listen(path,msg->h.runOnUiThread(()->{
                    if(monitor.isShowing()&&!h.isDestroyed()&&connection==session)view.setText(msg);
                }));
                monitor.setOnDismissListener(x->stop.run());
            }).show();
    }
    static boolean matches(JSONObject state,int level,JSONArray rgb)throws JSONException{
        if(!"on".equals(state.optString("state")))return false;
        JSONObject a=state.getJSONObject("attributes");
        if(Math.abs(a.getInt("brightness")-Math.round(level*255/100f))>1)return false;
        JSONArray actual=a.getJSONArray("rgb_color");
        for(int i=0;i<3;i++)if(Math.abs(actual.getInt(i)-rgb.getInt(i))>2)return false;
        return true;
    }
    void room(List<JSONObject> lights,RoomControl.Session connection){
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
                                    connection.request("services/light/turn_on",new JSONObject().put("entity_id",id).put("rgb_color",target).put("brightness_pct",bri));
                                    JSONObject after=new JSONObject(connection.request("states/"+id,null));
                                    out.append(matches(after,bri,target)?"подтверждено":"отличается или ещё не обновлено");
                                }catch(Exception unavailable){out.append("нет подтверждения");}
                                out.append('\n');
                            }
                            return out.toString();
                        },h::message);
                    }).show();
            }).show();
    }
    void lamp(JSONObject obj,RoomControl.Session connection){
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
                return connection.request("services/light/turn_on",data);
            },v->devices());
        }).setNeutralButton("Выключить",(d,k)->h.run(()->connection.request("services/light/turn_off",new JSONObject().put("entity_id",id)),v->devices())).setNegativeButton("Отмена",null).show();
    }
    void mqtt(RoomControl.Session connection){
        LinearLayout l=Fields.body(h);
        EditText topic=h.entry(l,"Тема","home/lamp/set",false),text=h.entry(l,"Сообщение","ON",false);
        new FieldDialog(h).setTitle("Публикация MQTT").setView(l).setMessage("Команда будет отправлена без сохранения на брокере. Проверьте адрес устройства и сообщение.").setPositiveButton("Отправить",(d,k)->{
            String t=topic.getText().toString().trim(),msg=text.getText().toString();
            if(!RoomDevice.topic(t)||msg.isEmpty()){h.message("Проверьте тему и текст");return;}
            h.run(()->connection.request("services/mqtt/publish",new JSONObject().put("topic",t).put("payload",msg).put("retain",false)),v->h.message("Сервер принял MQTT-команду"));
        }).setNegativeButton("Отмена",null).show();
    }
}
