package ru.volna;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.speech.RecognizerIntent;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;
import ru.atlas.Lights;

final class LightTools {
    final LightActivity h;
    LightTools(LightActivity a){h=a;}
    void renameRoom(){
        String[] rooms=h.store.rooms().toArray(new String[0]);
        if(rooms.length==0){h.hint("Сначала назначьте комнату ленте");return;}
        h.choose("Комната",Arrays.stream(rooms).map(h.store::label).toArray(String[]::new),i->
            h.ask("Новое имя комнаты",h.store.label(rooms[i]),name->{
                try{h.store.renameRoom(rooms[i],name);h.select(h.store.saved());}
                catch(Exception invalid){h.hint("Введите новое уникальное имя до 40 символов");}
            }));
    }
    void identify(){
        if(!h.devices.single())return;
        String ip=h.selected;
        h.confirm("Найти "+h.store.label(ip)+"?","Для включённой ленты плавно изменим яркость на 10% и вернём исходную. При потере связи возврат может не сработать.","Показать",()->{
            h.stopMusic();
            h.run("Проверяем яркость…",()->{
                JSONObject old=Lights.exchange(ip,null);
                int before=old.getInt("bri");
                if(!old.getBoolean("on")||before<1||before>255)return "Сначала включите ленту";
                int target=before>128?before-25:before+25;
                try{
                    Lights.exchange(ip,new JSONObject().put("bri",target).put("transition",8));
                    Thread.sleep(1250);
                }finally{
                    Lights.exchange(ip,new JSONObject().put("bri",before).put("transition",8));
                }
                Thread.sleep(900);
                return Lights.exchange(ip,null).getInt("bri")==before?"Яркость восстановлена":"Проверьте яркость ленты";
            },h::hint);
        });
    }
    static double[] watts(double length,double density,double watt,double voltage){
        double power=length*density*watt;
        if(!(length>0&&density>0&&watt>0&&voltage>0&&power>0&&Double.isFinite(power)&&Double.isFinite(power/voltage)))
            throw new IllegalArgumentException();
        return new double[]{power,power/voltage};
    }
    void power(){
        LinearLayout form=h.box(false);h.pad(form,18,6);
        String[] names={"Длина, м","Элементов на метр","Мощность элемента, Вт","Напряжение, В"};
        String[] defaults={"5","60","0.3","5"};
        EditText[] fields=new EditText[4];
        for(int i=0;i<4;i++){
            EditText field=fields[i]=new EditText(h);
            field.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
            field.setText(defaults[i]);ru.tools.Fields.label(field,names[i]);form.addView(field);
        }
        TextView result=h.label("",15,h.WHITE);form.addView(result);
        AlertDialog dialog=new ru.tools.FieldDialog(h).setTitle("Потребление ленты").setView(form)
            .setPositiveButton("Рассчитать",null).setNegativeButton("Закрыть",null).show();
        dialog.getButton(-1).setOnClickListener(v->{
            try{
                double[] n=new double[4];
                for(int i=0;i<4;i++)n[i]=Double.parseDouble(fields[i].getText().toString().trim().replace(',','.'));
                double[] power=watts(n[0],n[1],n[2],n[3]);
                result.setText(String.format(Locale.getDefault(),"До %.2f Вт • %.2f А\nВсе элементы на максимуме. Потери, контроллер и запас блока питания не учтены.",power[0],power[1]));
            }catch(IllegalArgumentException bad){result.setText("Введите четыре положительных числа");}
        });
    }
    static int color(String s){
        if(s.matches("#?[0-9a-fA-F]{6}"))return Color.parseColor("#"+s.replace("#",""));
        String[] parts=s.split(",",-1);
        if(parts.length!=3)throw new IllegalArgumentException();
        int value=0;
        for(String part:parts){
            int channel=Integer.parseInt(part.trim());
            if(channel<0||channel>255)throw new IllegalArgumentException();
            value=value*256+channel;
        }
        return value|0xff000000;
    }
    void rgb(){
        LinearLayout form=h.box(false);h.pad(form,20,8);
        EditText field=new EditText(h);field.setTag("hex-input");ru.tools.Fields.label(field,"Цвет");field.setHint("#FF9933 или 255, 153, 51");
        field.setText(h.scene.hex());field.setSelectAllOnFocus(true);field.setSingleLine();form.addView(field,-1,-2);
        form.addView(h.label("Укажите HEX или три значения от 0 до 255 через запятую.",14,h.DIM));
        AlertDialog d=new ru.tools.FieldDialog(h).setTitle("Цвет RGB").setView(form)
            .setPositiveButton("Посмотреть",null).setNegativeButton("Отмена",null).setNeutralButton("RGB ⇄ HEX",null).show();
        d.getButton(-3).setOnClickListener(v->{
            String text=field.getText().toString().trim();
            try{
                int rgb=color(text);
                field.setText(text.contains(",")?String.format(Locale.ROOT,"#%06X",rgb&0xffffff):
                    Color.red(rgb)+", "+Color.green(rgb)+", "+Color.blue(rgb));
            }catch(IllegalArgumentException e){field.setError("Проверьте цвет");}
        });
        d.getButton(-1).setOnClickListener(v->{
            String s=field.getText().toString().trim();
            try{
                int value=color(s);
                h.preview(h.scene.color(value).effect(0));d.dismiss();
            }catch(IllegalArgumentException invalid){field.setError("Пример  #FF9933");}
        });
    }
    void favorites(){
        List<String> keys=new ArrayList<>();
        for(String k:h.store.db.getAll().keySet())if(k.startsWith("look/"))keys.add(k.substring(5));
        Collections.sort(keys);
        List<String> items=new ArrayList<>();
        items.add("＋  Сохранить текущую сцену");
        for(String k:keys)items.add(k+"\n"+LightScene.restore(h.store.db.getString("look/"+k,"")).title());
        h.choose("Мои сцены",items.toArray(new String[0]),i->{
            if(i==0){
                h.ask("Сохранить на телефоне","Имя сцены",name->{
                    try{
                        String id="look/"+LightStore.name(name);
                        List<String> members=h.store.targets(h.selected);
                        String raw=h.scene.json().put("members",new JSONArray(members)).toString();
                        Runnable save=()->{h.store.db.edit().putString(id,raw).apply();h.hint("Сцена сохранена");};
                        if(h.store.db.contains(id)){
                            JSONObject old=new JSONObject(h.store.db.getString(id,"{}"));
                            JSONArray oldIds=old.optJSONArray("members");
                            List<String> before=new ArrayList<>();
                            if(oldIds!=null)for(int j=0;j<oldIds.length();j++)before.add(oldIds.optString(j));
                            List<String> added=new ArrayList<>(members),removed=new ArrayList<>(before);
                            added.removeAll(before);removed.removeAll(members);
                            String diff=name+"\n"+LightScene.read(old).title()+" → "+h.scene.title()+
                                "\nДобавлены • "+devices(added)+"\nИсключены • "+devices(removed);
                            h.confirm("Заменить сцену?",diff,"Заменить",save);
                        }else save.run();
                    }catch(Exception bad){h.hint("Введите имя до 40 символов");}
                });
                return;
            }
            String name=keys.get(i-1),k="look/"+name;
            h.choose(name,new String[]{"Предпросмотр","Удалить сцену","Выбрать комнату и посмотреть"},n->{
                if(n==0){h.preview(LightScene.restore(h.store.db.getString(k,"")));top();}
                else if(n==2){
                    String[] rooms=h.store.rooms().toArray(new String[0]);
                    if(rooms.length==0){h.hint("Сначала добавьте устройства в комнату");return;}
                    String[] labels=new String[rooms.length];for(int j=0;j<rooms.length;j++)labels[j]=rooms[j].substring(LightStore.ROOM.length());
                    h.choose("Комната",labels,j->{
                        h.select(rooms[j]);h.preview(LightScene.restore(h.store.db.getString(k,"")));top();
                        h.hint("Проверьте цвет и нажмите «Применить»");
                    });
                }
                else h.confirm("Удалить сцену?",name,"Удалить",()->h.store.db.edit().remove(k).apply());
            });
        });
    }
    private String devices(List<String> ids){
        if(ids.isEmpty())return "нет";
        List<String> names=new ArrayList<>();
        for(String id:ids)names.add(h.store.label(id));
        return String.join(", ",names);
    }
    private void top(){((ScrollView)h.list.getParent()).smoothScrollTo(0,0);}
    void speech(){
        h.stopMusic();
        h.choose("Голос и ИИ",new String[]{"Продиктовать команду","Написать команду","Провайдер ИИ из «Волны»"},i->{
            if(i==2){if(h.kids())h.hint("Недоступно в детском профиле");else Provider.choose(h);return;}
            if(i==1){text("");return;}
            h.confirm("Голосовая команда","Системное распознавание речи может передавать звук своему сервису. Можно ввести текст вручную.","Говорить",()->{
                try{h.startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE,"ru-RU").putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true)
                    .putExtra(RecognizerIntent.EXTRA_PROMPT,"Например, тёплый белый 40 процентов"),LightActivity.VOICE);}
                catch(RuntimeException unavailable){h.hint("Распознавание речи недоступно");text("");}
            });
        });
    }
    void text(String request){
        LinearLayout form=h.box(false);h.pad(form,20,6);
        EditText field=new EditText(h);field.setTag("phrase");ru.tools.Fields.label(field,"Команда");field.setHint("Закат, яркость 40%");field.setMinLines(2);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(300)});field.setText(request);form.addView(field,-1,-2);
        form.addView(h.label("Можно сказать «включи свет» или «выключи свет». На телефоне распознаются названия цветов, проценты, температура в кельвинах, «чтение», «ночник», «свеча», «волна» и «радуга». ИИ можно попросить подобрать свет по настроению.",14,h.DIM));
        AlertDialog d=new ru.tools.FieldDialog(h).setTitle("Описание света").setView(form).setPositiveButton("На телефоне",null)
            .setNegativeButton("Отмена",null).setNeutralButton("Спросить ИИ",null).show();
        d.getButton(-1).setOnClickListener(v->{
            String raw=field.getText().toString();
            int power=LightScene.power(raw);
            if(power!=0){
                d.dismiss();h.confirm(power==LedBle.ON?"Включить свет?":"Выключить свет?",h.store.label(h.selected),"Применить",()->h.send(power));return;
            }
            LightScene result=LightScene.phrase(raw,h.scene);
            if(result==null){field.setError("Уточните цвет, яркость или эффект");return;}
            d.dismiss();h.preview(result);top();
        });
        d.getButton(-3).setOnClickListener(v->{
            if(h.kids()){h.hint("ИИ недоступен в детском профиле");return;}
            String prompt=field.getText().toString().trim();
            if(prompt.isEmpty()){field.setError("Опишите желаемый свет");return;}
            int id=Provider.current(h);Provider p=new Provider(h,id);
            if(id==0||p.url.isEmpty()||!p.url.startsWith("https://")||p.box.isEmpty()&&id!=4){
                h.hint("Выберите и настройте текстовую модель");Provider.choose(h);return;
            }
            h.confirm("Отправить описание?",Provider.names[id]+"  ·  "+p.model+"\n"+p.url+"\n\n"+prompt+
                "\n\nПровайдер получит этот текст и инструкцию подбора цвета. Возможна плата за API. Ответ откроется в предпросмотре.","Отправить",()->{
                d.dismiss();
                h.run("Подбираем свет…",()->LightScene.read(p.generate(LightScene.prompt(prompt))).json().toString(),raw->{
                    h.preview(LightScene.restore(raw));h.report.setText("Предложение ИИ. Для отправки на ленту нажмите «Применить».");top();
                });
            });
        });
    }
    void infrared(){
        h.stopMusic();
        boolean can=LedRemote.supported(h);
        ScrollView scroll=new ScrollView(h);LinearLayout panel=h.box(false);h.pad(panel,12,8);scroll.addView(panel);
        panel.addView(h.label(can?"Направьте ИК-передатчик на приёмник. Пульт не получает подтверждения от ленты.":"На устройстве нет доступного ИК-передатчика 38 кГц. Кнопки показаны для ознакомления.",14,h.DIM));
        int[] order={0,1,2,3,4,5,6,7,8,9,10,12,13,14,16,17,18,20,21,22,11,15,19,23};
        for(int row=0;row<6;row++){
            if(row==0||row==1||row==5)panel.addView(h.label(row==0?"Питание и яркость":row==1?"Цвет":"Эффекты",16,h.WHITE));
            h.gap(panel,7);LinearLayout line=h.box(true);
            for(int col=0;col<4;col++){
                int n=order[row*4+col],c=LedRemote.COLORS[n]|0xff000000;
                if(col>0)h.gap(line,5);
                TextView b=h.chip(LedRemote.BUTTONS[n],"ir"+n,()->{
                    Runnable tx=()->h.run("Отправляем ИК…",()->{
                        LedRemote.send(h.getApplicationContext(),n);return "ИК-сигнал отправлен";
                    },h::hint);
                    if(h.gentle()&&(n==11||n==15||n==19||n==23)){h.hint("Отключите плавный свет для эффектов");return;}
                    if(n==11||n==15)h.confirm("Мигающий свет","Этот режим может вызвать частые вспышки.","Отправить",tx);
                    else tx.run();
                });
                b.setEnabled(can);b.setTextSize(11);h.pad(b,2,4);b.setTextColor(Color.luminance(c)>.38?Color.BLACK:Color.WHITE);
                b.setBackground(ru.tools.StudioUI.action(b,c,0xffffffff,12));
                line.addView(b,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
            }
            panel.addView(line,-1,-2);
        }
        new ru.tools.FieldDialog(h).setTitle("RGB 24  ·  NEC").setView(scroll).setNegativeButton("Закрыть",null).show();
    }
    void timers(){
        h.stopMusic();
        List<String> rows=new ArrayList<>(Arrays.asList("Выключить через…","Отменить таймер на ленте","Ежедневное включение","Ежедневное выключение"));
        List<Integer> rules=new ArrayList<>();
        for(int i=0;i<LightJob.COUNT;i++){
            if(!h.store.db.contains("daily"+i))continue;
            try{
                rows.add(LightJob.title(new JSONObject(h.store.db.getString("daily"+i,"")))+"\n"+h.store.db.getString("result"+i,"Ожидает запуска"));
            }catch(Exception bad){rows.add("Неверная запись");}
            rules.add(i);
        }
        h.choose("Расписание WLED",rows.toArray(new String[0]),i->{
            if(i>=4){
                h.confirm("Удалить ежедневное правило?",rows.get(i),"Удалить",()->{LightJob.cancel(h,rules.get(i-4));timers();});
                return;
            }
            if(i<2){
                if(!h.devices.single())return;
                String ip=h.selected;
                if(i==1){night(ip,0);return;}
                h.ask("Выключить через сколько минут?","1–255",s->{
                    try{int n=Integer.parseInt(s);if(n<1||n>255)throw new NumberFormatException();night(ip,n);}
                    catch(NumberFormatException bad){h.hint("Введите от 1 до 255 минут");}
                });return;
            }
            String selected=h.selected;
            List<String> targets=h.store.targets(selected);
            boolean all=!targets.isEmpty();for(String addr:targets)if(!LightStore.wled(addr))all=false;
            if(!all){h.info("Расписание WLED","Выберите ленту WLED или комнату только с контроллерами WLED.");return;}
            boolean on=i==2;
            new TimePickerDialog(h,(view,hour,min)->h.confirm(on?"Включать ежедневно?":"Выключать ежедневно?",
                h.store.label(selected)+"  ·  "+String.format(Locale.ROOT,"%02d:%02d",hour,min)+"\n"+String.join(", ",targets)+
                "\n\nИспользуйте только в доверенной сети. Требуется Wi-Fi. Android может отложить выполнение. При задержке более 15 минут запуск пропускается.",
                "Сохранить",()->{
                    try{LightJob.create(h,selected,on,hour,min);h.hint("Правило сохранено");}
                    catch(Exception unavailable){h.info("Правило не сохранено","Проверьте разрешения Android и число правил. Одновременно доступны восемь правил.");}
                }),on?8:22,0,true).show();
        });
    }
    private void night(String ip,int minutes){
        h.run("Настраиваем таймер…",()->{
            JSONObject timer=new JSONObject().put("on",minutes>0);
            if(minutes>0)timer.put("dur",minutes).put("mode",0).put("tbri",0);
            JSONObject state=Lights.exchange(ip,new JSONObject().put("nl",timer)).getJSONObject("nl");
            if(state.getBoolean("on")!=(minutes>0)||minutes>0&&(state.optInt("dur")!=minutes||state.optInt("tbri")!=0))
                return "Таймер не подтверждён";
            return minutes==0?"Таймер отменён":"Выключение через "+minutes+" мин";
        },h::hint);
    }
}
