package ru.atlas.one;

import android.app.AlertDialog;
import android.widget.EditText;
import android.widget.LinearLayout;
import java.io.IOException;
import java.util.*;
import java.util.function.IntConsumer;
import ru.tools.FieldDialog;
import ru.tools.Fields;

/** Local room directory. Opening it never contacts a controller. */
final class RoomPanel {
    private final Hub h;
    private final HomeLink home;
    RoomPanel(HomeLink home){this.home=home;this.h=home.h;}
    private void menu(String title,List<String> labels,IntConsumer action){
        new FieldDialog(h).setTitle(title).setItems(labels.toArray(new String[0]),(d,i)->action.accept(i)).show();
    }
    void show(){
        Map<String,List<RoomDevice>> rooms=RoomDevice.groups(h);
        List<String> keys=new ArrayList<>(rooms.keySet()),names=new ArrayList<>();
        for(String room:keys){
            Set<String> types=new LinkedHashSet<>();
            for(RoomDevice d:rooms.get(room))types.add(d.type);
            names.add(room+"  ·  "+rooms.get(room).size()+"\n"+String.join(", ",types));
        }
        names.add("＋  Добавить устройство");
        names.add(home.session==null?"Подключить Home Assistant":"Home Assistant · устройства и MQTT");
        names.add("Цвет, эффекты и ленты WLED");
        if(home.session!=null)names.add("Отключиться · "+home.session.origin);
        menu("Панель комнат",names,i->{
            if(i<keys.size()){room(keys.get(i));return;}
            switch(i-keys.size()){
                case 0:add("");break;
                case 1:if(home.session==null)home.login(home.base);else home.devices();break;
                case 2:h.open(ru.volna.LightActivity.class);break;
                case 3:home.disconnect();show();break;
            }
        });
    }
    private void room(String name){
        List<RoomDevice> devices=RoomDevice.groups(h).get(name);
        if(devices==null){show();return;}
        List<String> rows=new ArrayList<>(Arrays.asList("Прочитать состояние","Включить всю комнату","Выключить всю комнату"));
        for(RoomDevice d:devices){
            String bridge=d.link==RoomDevice.Link.MQTT?" · MQTT":d.link==RoomDevice.Link.HA&&!d.type.equals("Home Assistant")?" · HA":"";
            rows.add(d.name+"\n"+d.type+bridge);
        }
        rows.add("＋  Добавить в комнату");rows.add("Все комнаты");
        menu(name,rows,i->{
            if(i<3)act(name,devices,i==0?null:i==1);
            else if(i<devices.size()+3)device(devices.get(i-3));
            else if(i==devices.size()+3)add(name);
            else show();
        });
    }
    private void device(RoomDevice d){
        List<String> actions=new ArrayList<>(Arrays.asList("Прочитать состояние","Включить","Выключить",
            "Имя и комната","Удалить устройство","Назад в комнату"));
        if(d.bridge()&&(home.session==null||!d.server.equals(home.session.origin)))actions.add("Подключить "+d.server);
        menu(d.name,actions,i->{
            if(i<3){act(d.room,Collections.singletonList(d),i==0?null:i==1);return;}
            if(i==3)edit(d.link,d.type,d.room,d.name,d.server,d.address,true);
            if(i==4)new FieldDialog(h).setTitle("Удалить из списка?").setMessage(d.details()+
                (d.link==RoomDevice.Link.WLED?"\nАдрес исчезнет и из раздела «Свет».":""))
                .setPositiveButton("Удалить",(x,k)->{d.remove(h);room(d.room);}).setNegativeButton("Отмена",null).show();
            if(i==5)room(d.room);
            if(i==6)home.login(d.server);
        });
    }
    private void act(String room,List<RoomDevice> devices,Boolean power){
        RoomControl.Session selected=home.session;
        if(devices.size()==1){
            RoomDevice d=devices.get(0);
            if(d.bridge()&&(selected==null||!d.server.equals(selected.origin))){
                home.login(d.server);return;
            }
        }
        Runnable run=()->{
            AlertDialog pending=new FieldDialog(h).setTitle(room).setMessage("Ожидают ответа • "+devices.size()).setPositiveButton("Скрыть",null).show();
            h.run(()->{
                StringBuilder report=new StringBuilder();int ok=0,wait=0,fail=0;
                for(RoomDevice device:devices){
                    String state;
                    try{
                        state=RoomControl.apply(device,power,RoomControl.network(selected),true);
                        if(state.startsWith("Включено")||state.startsWith("Выключено"))ok++;
                        else if(state.contains("принял")||state.contains("отличается"))wait++;
                        else fail++;
                    }catch(Exception error){fail++;state="Нет ответа";}
                    report.append(device.name).append(" • ").append(state).append("\n");
                }
                return "Подтверждено "+ok+" · ожидают "+wait+" · недоступно "+fail+"\n\n"+report;
            },result->{
                pending.dismiss();
                boolean[] pick=new boolean[devices.size()];
                new FieldDialog(h).setTitle(room).setMessage(result)
                    .setPositiveButton("К устройствам",(x,k)->room(room)).setNegativeButton("Закрыть",null)
                    .setNeutralButton("Повторить выборочно",(x,k)->new FieldDialog(h).setTitle("Выберите устройства")
                        .setMultiChoiceItems(devices.stream().map(d->d.name).toArray(String[]::new),pick,(v,n,on)->pick[n]=on)
                        .setPositiveButton("Далее",(v,n)->{
                            List<RoomDevice> group=new ArrayList<>();
                            for(int i=0;i<pick.length;i++)if(pick[i])group.add(devices.get(i));
                            if(!group.isEmpty())act(room,group,power);
                        }).setNegativeButton("Отмена",null).show()).show();
            });
        };
        if(power==null){run.run();return;}
        StringBuilder summary=new StringBuilder();
        for(RoomDevice d:devices)summary.append(d.details()).append("\n\n");
        new FieldDialog(h).setTitle(room).setMessage(summary.toString().trim())
            .setPositiveButton(power?"Включить":"Выключить",(x,k)->run.run()).setNegativeButton("Отмена",null).show();
    }
    private void add(String room){
        menu("Добавить устройство",Arrays.asList(RoomDevice.TYPES),i->{
            String type=RoomDevice.TYPES[i];
            List<String> labels=new ArrayList<>();List<RoomDevice.Link> methods=new ArrayList<>();
            if(i==1){labels.add("WLED · локальный IPv4");methods.add(RoomDevice.Link.WLED);}
            if(i>=4){labels.add("HTTPS · интерфейс платы");methods.add(RoomDevice.Link.HTTPS);}
            labels.add("Home Assistant · light или switch");methods.add(RoomDevice.Link.HA);
            labels.add("MQTT · через Home Assistant");methods.add(RoomDevice.Link.MQTT);
            menu(type,labels,n->{
                RoomDevice.Link method=methods.get(n);
                boolean bridge=method==RoomDevice.Link.HA||method==RoomDevice.Link.MQTT;
                edit(method,type,room,"",bridge&&home.session!=null?home.session.origin:"","",false);
            });
        });
    }
    void fromServer(String id,String name,String server){
        menu("Тип устройства",Arrays.asList(RoomDevice.TYPES),
            i->edit(RoomDevice.Link.HA,RoomDevice.TYPES[i],"",name,server,id,false));
    }
    private void edit(RoomDevice.Link link,String type,String room,String name,String server,String address,boolean existing){
        LinearLayout box=Fields.body(h);
        String note;
        switch(link){
            case WLED:note="Контроллер из раздела «Свет». HTTP без шифрования. Используйте только свою доверенную сеть.";break;
            case HTTPS:note="Настройте на плате или шлюзе HTTPS с доверенным сертификатом. GET "+RoomControl.BOARD_PATH+
                " возвращает текущее состояние. POST по этому же пути получает и возвращает JSON вида {\"on\":true} или {\"on\":false}.";break;
            case HA:note="Подключите устройство в Home Assistant. Укажите сервер HTTPS и идентификатор светильника или выключателя. Токен потребуется при подключении.";break;
            default:note="Настройте брокер в Home Assistant и тему устройства. Команды ON и OFF отправляются без сохранения. Для отправки подключите Home Assistant.";break;
        }
        box.addView(Fields.note(h,note+" Для объединения устройств укажите одинаковую комнату."));
        EditText title=h.entry(box,"Имя","Например, потолок",false);title.setText(name);
        EditText zone=h.entry(box,"Комната","Гостиная",false);zone.setText(room);
        EditText host=link==RoomDevice.Link.WLED?null:h.entry(box,link==RoomDevice.Link.HTTPS?"Плата":"Home Assistant",
            link==RoomDevice.Link.HTTPS?"https://board.example":"https://ha.example:8123",false);
        EditText id=link==RoomDevice.Link.HTTPS?null:h.entry(box,
            link==RoomDevice.Link.WLED?"IPv4":link==RoomDevice.Link.HA?"Сущность":"Тема MQTT",
            link==RoomDevice.Link.WLED?"192.168.1.25":link==RoomDevice.Link.HA?"light.desk":"house/lamp/set",false);
        if(host!=null){host.setText(server);host.setEnabled(!existing);}
        if(id!=null){id.setText(address);id.setEnabled(!existing);}
        AlertDialog dialog=new FieldDialog(h).setTitle(type).setView(box)
            .setPositiveButton("Сохранить",null).setNegativeButton("Отмена",null).show();
        dialog.getButton(-1).setOnClickListener(v->{
            try{
                RoomDevice device=new RoomDevice(link,type,zone.getText().toString(),title.getText().toString(),
                    host==null?"":host.getText().toString(),id==null?"":id.getText().toString());
                device.save(h);dialog.dismiss();room(device.room);
            }catch(IOException invalid){h.message(invalid.getMessage());}
            catch(Exception failed){h.message("Не удалось сохранить подключение");}
        });
    }
}
