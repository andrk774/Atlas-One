package ru.volna;

import android.app.*;
import android.bluetooth.*;
import android.bluetooth.le.ScanResult;
import android.companion.*;
import android.content.*;
import android.os.*;
import android.text.*;
import android.widget.*;
import java.util.*;
import java.util.regex.Pattern;
import org.json.*;
import ru.atlas.Lights;

final class LightDevices {
    private final LightActivity h;
    String kind=LedBle.ELK;
    LightDevices(LightActivity a){h=a;}
    private String detail(String d){
        String name=h.store.label(d),zone=h.store.zone(d);
        return name+(zone.isEmpty()?"":"  ·  "+zone)+(name.equals(d)?"":"\n"+d);
    }
    void select(){
        ArrayList<String> ids=new ArrayList<>(),labels=new ArrayList<>();
        ids.add("");labels.add("Демо-лента");
        if(h.store.devices().size()>1){ids.add("*");labels.add("Все устройства");}
        for(String r:h.store.rooms()){ids.add(r);labels.add("Комната  ·  "+h.store.label(r));}
        for(String d:h.store.devices()){ids.add(d);labels.add(detail(d));}
        labels.add("＋  Добавить ленту");labels.add("Настроить комнаты");
        Drop.show(h,h.target,"Где изменить свет",labels.toArray(new String[0]),ids.indexOf(h.selected),i->{
            if(i<ids.size())h.select(ids.get(i));else if(i==ids.size())add();else manage();
        });
    }
    void add(){
        h.choose("Добавить ленту",new String[]{"WLED  ·  Wi-Fi","ELK-BLEDOM  ·  Bluetooth","Triones  ·  Bluetooth","Открыть ИК-пульт"},i->{
            if(i==0)edit(null,"");
            else if(i==3)h.tools.infrared();
            else{kind=i==1?LedBle.ELK:LedBle.TRI;bluetooth();}
        });
    }
    private void bluetooth(){
        h.choose(kind,new String[]{"Выбрать через Android","Сопряжённые устройства","Указать адрес вручную"},i->{
            if(i==2)edit(null,kind);
            else h.requestBlue(()->{if(i==0)associate();else known();});
        });
    }
    private void known(){
        try{
            BluetoothAdapter a=h.getSystemService(BluetoothManager.class).getAdapter();
            if(!a.isEnabled()){h.hint("Включите Bluetooth");return;}
            List<BluetoothDevice> devices=new ArrayList<>(a.getBondedDevices());
            List<String> labels=new ArrayList<>();
            for(BluetoothDevice d:devices)labels.add((d.getName()==null?"Устройство":d.getName())+"\n"+d.getAddress());
            if(labels.isEmpty()){h.hint("Сопряжённых устройств нет");return;}
            h.choose(kind,labels.toArray(new String[0]),i->edit(devices.get(i).getAddress(),kind));
        }catch(RuntimeException unavailable){h.hint("Bluetooth недоступен");}
    }
    private void associate(){
        try{
            CompanionDeviceManager manager=h.getSystemService(CompanionDeviceManager.class);
            String pattern=kind.equals(LedBle.ELK)?"^(ELK-BLEDOM|ELK-BLEDDM)":"^Triones";
            BluetoothLeDeviceFilter filter=new BluetoothLeDeviceFilter.Builder()
                .setNamePattern(Pattern.compile(pattern,Pattern.CASE_INSENSITIVE)).build();
            AssociationRequest request=new AssociationRequest.Builder().addDeviceFilter(filter).setSingleDevice(false).build();
            h.report.setText("Bluetooth • поиск устройств");
            manager.associate(request,new CompanionDeviceManager.Callback(){
                @Override @SuppressWarnings("deprecation") public void onDeviceFound(IntentSender sender){show(sender);}
                @Override public void onAssociationPending(IntentSender sender){show(sender);}
                private void show(IntentSender sender){
                    if(!h.visible||h.isDestroyed())return;
                    try{h.startIntentSenderForResult(sender,LightActivity.PAIR,null,0,0,0);}
                    catch(Exception failed){h.hint("Используйте ручной ввод адреса");}
                }
                @Override public void onFailure(CharSequence error){h.hint("Устройство не выбрано. Можно указать адрес вручную.");}
            },h.ui);
        }catch(RuntimeException unavailable){h.hint("Системный поиск недоступен. Введите адрес вручную.");}
    }
    void paired(Intent reply){
        try{
            if(Build.VERSION.SDK_INT>=33){
                String addr=Modern.address(reply);if(addr!=null){edit(addr,kind);return;}
            }
            BluetoothDevice d=legacyDevice(reply);
            if(d!=null){edit(d.getAddress(),kind);return;}
        }catch(RuntimeException ignored){}
        h.hint("Не удалось получить адрес. Введите его вручную.");
    }
    private static class Modern{
        static String address(Intent data){
            AssociationInfo info=data.getParcelableExtra(CompanionDeviceManager.EXTRA_ASSOCIATION,AssociationInfo.class);
            return info!=null&&info.getDeviceMacAddress()!=null?info.getDeviceMacAddress().toString().toUpperCase(Locale.ROOT):null;
        }
    }
    void manage(){
        List<String> ids=new ArrayList<>(h.store.devices());
        List<String> labels=new ArrayList<>();
        for(String id:ids)labels.add(detail(id));labels.add("＋  Добавить ленту");
        h.choose("Ленты и комнаты",labels.toArray(new String[0]),i->{
            if(i==ids.size()){add();return;}
            String id=ids.get(i);
            h.choose(h.store.label(id),new String[]{"Управлять","Имя и комната","Удалить из списка"},k->{
                if(k==0)h.select(id);
                if(k==1)edit(LedBle.valid(id)?id.split("/")[1]:id,LedBle.valid(id)?LedBle.profile(id):"");
                if(k==2)h.confirm("Удалить из «Атласа»?",detail(id),"Удалить",()->{
                    h.store.remove(id);h.select("");
                });
            });
        });
    }
    private EditText field(LinearLayout form,String hint,String value){
        EditText t=new EditText(h);t.setHint(hint);t.setText(value);t.setSingleLine();t.setMinHeight(h.dp(52));
        t.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});form.addView(t,-1,-2);return t;
    }
    private void edit(String address,String profile){
        boolean wifi=profile.isEmpty();
        String id=(wifi?"":profile+"/")+(address==null?"":address);
        boolean exists=h.store.devices().contains(id);
        LinearLayout form=h.box(false);h.pad(form,21,6);ScrollView scroll=new ScrollView(h);scroll.addView(form);
        EditText addr=field(form,wifi?"Локальный IPv4":"Адрес BLE · AA:BB:CC:DD:EE:FF",address==null?"":address);
        ru.tools.Fields.label(addr,wifi?"IP-адрес":"Адрес BLE");addr.setHint(wifi?"192.168.1.25":"AA:BB:CC:DD:EE:FF");addr.setTag("address");addr.setEnabled(!exists);
        EditText name=field(form,"Название ленты",exists?h.store.label(id):"");name.setTag("nickname");ru.tools.Fields.label(name,"Название");name.setHint("Например, потолок");
        EditText room=field(form,"Комната, например Гостиная",exists?h.store.zone(id):"");room.setTag("room");ru.tools.Fields.label(room,"Комната");room.setHint("Гостиная");
        form.addView(ru.tools.Fields.heading(h,"Подключение"));
        ru.tools.Fields.detail(form,"Протокол",wifi?"WLED по Wi-Fi":profile+" · BLE");
        form.addView(h.label(wifi?"Команды WLED передаются по HTTP. Используйте только свои устройства в доверенной сети. Для группы введите одинаковое название комнаты.":"Для группы введите одинаковое название комнаты. Профиль должен соответствовать вашей ленте. Адрес некоторых устройств меняется.",14,h.DIM));
        AlertDialog d=new ru.tools.FieldDialog(h).setTitle(wifi?"Лента WLED":profile).setView(scroll)
            .setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).show();
        d.getButton(-1).setOnClickListener(v->{
            String a=addr.getText().toString().trim().toUpperCase(Locale.ROOT);
            String device=wifi?a:profile+"/"+a;
            if(wifi?!LightStore.wled(device):!LedBle.valid(device)){addr.setError("Проверьте адрес");return;}
            try{
                h.store.put(device,name.getText().toString().trim(),room.getText().toString().trim());
                d.dismiss();h.select(device);
            }catch(Exception invalid){h.hint("Проверьте название и комнату");}
        });
    }
    boolean single(){
        if(LightStore.wled(h.selected)&&h.store.devices().contains(h.selected))return true;
        h.info("Нужна одна лента WLED","Выберите отдельный контроллер WLED в верхней строке.");return false;
    }
    void state(){
        if(!single())return;
        String ip=h.selected;
        String[] values=new String[4];
        h.run("Читаем состояние…",()->{
            JSONObject s=Lights.exchange(ip,null);
            values[0]=s.getBoolean("on")?"Включено":"Выключено";
            values[1]=Math.round(s.getInt("bri")*100f/255)+" %";
            values[2]=s.optInt("ps")>0?String.valueOf(s.optInt("ps")):"Не выбрана";
            values[3]=String.valueOf(s.optJSONArray("seg")==null?0:s.optJSONArray("seg").length());
            return values[0]+"  ·  "+values[1]+"  ·  Сегментов  "+values[3];
        },text->{
            LinearLayout box=ru.tools.Fields.body(h);
            ru.tools.Fields.detail(box,"Название",h.store.label(ip));
            ru.tools.Fields.detail(box,"IP-адрес",ip);
            ru.tools.Fields.detail(box,"Комната",h.store.zone(ip).isEmpty()?"Не указана":h.store.zone(ip));
            box.addView(ru.tools.Fields.heading(h,"Состояние"));
            ru.tools.Fields.detail(box,"Питание",values[0]);
            ru.tools.Fields.detail(box,"Яркость",values[1]);
            ru.tools.Fields.detail(box,"Сцена",values[2]);
            ru.tools.Fields.detail(box,"Сегменты",values[3]);
            new ru.tools.FieldDialog(h).setTitle("Подробная информация").setView(box).setPositiveButton("Закрыть",null).show();
        });
    }
    void presets(){
        h.choose("Сцены WLED",new String[]{"Загрузить названия с контроллера","Выбрать номер 1–250","Сцены при воспроизведении","Отключить связь с «Волной»"},i->{
            if(i==3){Scenes.setup(h,"");return;}
            if(!single())return;
            final String ip=h.selected;
            if(i==2){Scenes.setup(h,ip);return;}
            if(i==1){h.ask("Номер сохранённой сцены","1–250",s->{
                try{int n=Integer.parseInt(s);if(n<1||n>250)throw new NumberFormatException();preset(ip,n);}
                catch(Exception bad){h.hint("Нужен номер от 1 до 250");}
            });return;}
            Map<Integer,String> names=new LinkedHashMap<>();
            h.run("Читаем сцены…",()->{names.putAll(LightStore.presets(Lights.presets(ip)));return "Сцен  ·  "+names.size();},s->{
                if(names.isEmpty()){h.hint("На контроллере нет сохранённых сцен");return;}
                List<Integer> keys=new ArrayList<>(names.keySet());String[] rows=new String[keys.size()];
                for(int j=0;j<rows.length;j++)rows[j]=keys.get(j)+"  ·  "+names.get(keys.get(j));
                h.choose("Сцены WLED",rows,j->preset(ip,keys.get(j)));
            });
        });
    }
    private void preset(String ip,int id){
        if(h.gentle()){h.hint("Для пресетов контроллера сначала отключите плавный свет");return;}
        h.stopMusic();
        h.run("Меняем сцену…",()->Lights.exchange(ip,new JSONObject().put("ps",id)).optInt("ps",-1)==id?
            "Сцена "+id+" включена":"Контроллер не подтвердил номер сцены",h::hint);
    }

    @SuppressWarnings("deprecation") // Pre-Tiramisu device selection response.
    private static BluetoothDevice legacyDevice(Intent reply){
        Object item=androidx.core.content.IntentCompat.getParcelableExtra(reply,CompanionDeviceManager.EXTRA_DEVICE,android.os.Parcelable.class);
        if(item instanceof ScanResult)return ((ScanResult)item).getDevice();
        return item instanceof BluetoothDevice?(BluetoothDevice)item:null;
    }
}
