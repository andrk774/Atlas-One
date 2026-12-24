package ru.volna;

import android.content.*;
import android.net.Uri;
import android.widget.*;
import androidx.core.content.FileProvider;
import java.io.*;
import org.json.JSONArray;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static ru.volna.ProMixer.*;
import static ru.volna.MixState.*;

final class MixScenes {
    final ProMixer host;
    final SceneCloud cloud;
    final SharedPreferences storage;
    static final String PREFIX="snapshot/";
    int limit;
    MixScenes(ProMixer activity){
        host=activity;cloud=new SceneCloud(this);storage=host.prefs();limit=Math.min(100,Math.max(1,storage.getInt("mix.max",40)));
    }
    List<String> names(){
        ArrayList<String> names=new ArrayList<>();
        for(String k:storage.getAll().keySet())if(k.startsWith(PREFIX))names.add(k.substring(PREFIX.length()));
        names.sort(String.CASE_INSENSITIVE_ORDER);return names;
    }
    void draw(){
        List<String> all=names();
        LinearLayout l=host.card("Мои сцены    "+all.size()+" / "+limit);
        host.note(l,"Сохраняются имена и настройки каналов, группы, эффекты и виртуальные выходы. Файлы дорожек остаются на устройстве. Подключите их заново после закрытия.");
        host.addKey(l,"+ Сохранить текущий микс",()->host.ask("Новая сцена","Например, зал или репетиция",n->put(n,host.mix.encode(),null)));
        host.addKey(l,"Синхронизация WebDAV",cloud::show);
        if(cloud.canUndo())host.addKey(l,"Отменить импорт WebDAV",()->host.confirm(
            "Восстановить библиотеку телефона?","Сервер останется без изменений. При следующем обмене сравните версии заново.",cloud::restore));
        host.pair(l,host.key("Открыть JSON",false,()->host.document(IMPORT,new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"))),
            host.key("Сохранить JSON",false,()->{
                host.exportScene=host.mix.encode();host.document(SAVE,new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .setType("application/json").putExtra(Intent.EXTRA_TITLE,"Atlas-Scene.json"));
            }));
        host.pair(l,host.key("Поделиться",false,()->share(host.mix.encode())),host.key("Сбросить микс",false,()->
            host.confirm("Сбросить настройки?","Дорожки останутся в микшере.",()->host.apply(new MixState()))));
        if(host.undo!=null)host.addKey(l,"Вернуть предыдущие настройки",()->host.apply(host.undo));
        host.pair(l,host.key("Импорт библиотеки",false,()->host.document(LOAD_BOOK,
                new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"))),
            host.key("Экспорт библиотеки",false,()->{
                if(all.isEmpty()){host.hint("Сохраните хотя бы одну сцену");return;}
                host.exportScene=book();
                host.document(SAVE,new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json")
                    .putExtra(Intent.EXTRA_TITLE,"Atlas-Mix-Library.json"));
            }));
        if(!all.isEmpty()){
            LinearLayout items=host.card("Библиотека");
            for(String name:all)host.addKey(items,name+"    ›",()->actions(name));
            host.addKey(items,"Удалить все сцены",()->host.confirm("Очистить библиотеку?","Будет удалено сцен — "+all.size()+". Текущий микс сохранится.",()->{
                SharedPreferences.Editor e=storage.edit();for(String name:all)e.remove(PREFIX+name);e.apply();host.drawPage();
            }));
        }
        l=host.card("Хранение");
        host.note(l,"JSON можно сохранить на телефоне или в облачном хранилище через системный выбор файла. Для переноса откройте его на другом устройстве. Автосинхронизации с аккаунтом JBL нет.");
        host.addKey(l,"Лимит сцен    •    "+limit,()->host.ask("Сцен от 1 до 100","40",s->{
            try{
                int n=Integer.parseInt(s);if(n<Math.max(1,names().size())||n>100)throw new IllegalArgumentException();
                storage.edit().putInt("mix.max",limit=n).apply();host.refreshHere();
            }catch(IllegalArgumentException e){host.hint("Выберите от "+Math.max(1,names().size())+" до 100");}
        }));
        host.addKey(l,"Кэш PCM    •    "+host.cacheMb+" МиБ",()->host.ask("Кэш от 64 до 2048 МиБ","512",s->{
            try{
                int n=Integer.parseInt(s);if(n<64||n>2048)throw new IllegalArgumentException();
                host.cacheMb=n;host.saveSettings();host.refreshHere();
            }catch(IllegalArgumentException e){host.hint("Введите число от 64 до 2048");}
        }));
        host.note(l,"Одна минута стерео занимает около 10 МиБ на дорожку. Новый лимит применяется при загрузке. Для распаковки требуется дополнительное место.");
    }
    void put(String raw,String data,String previous){
        String name;
        try{name=MixState.name(raw);}catch(IllegalArgumentException e){host.hint(e.getMessage());return;}
        boolean clash=storage.contains(PREFIX+name);
        if(!clash&&previous==null&&names().size()>=limit){host.hint("Лимит сцен достигнут. Измените его в разделе хранения.");return;}
        Runnable save=()->{
            SharedPreferences.Editor edit=storage.edit();
            if(previous!=null)edit.remove(PREFIX+previous);
            edit.putString(PREFIX+name,data).apply();host.drawPage();
        };
        if(clash)host.confirm("Заменить сцену «"+name+"»?","Старая версия будет перезаписана.",save);
        else save.run();
    }
    void actions(String name){
        String data=storage.getString(PREFIX+name,"");
        host.choose(name,new String[]{"Просмотреть и применить","Обновить из микшера","Переименовать","Создать копию","Поделиться","Удалить"},i->{
            if(i==0)preview(data);
            if(i==1)put(name,host.mix.encode(),null);
            if(i==2||i==3)host.ask("Название сцены",name,s->put(s,data,i==2?name:null));
            if(i==4)share(data);
            if(i==5)host.confirm("Удалить сцену?",name,()->{storage.edit().remove(PREFIX+name).apply();host.drawPage();});
        });
    }
    void preview(String data){
        try{
            MixState scene=MixState.decode(data);
            StringBuilder s=new StringBuilder("Выход • ").append(scene.out().title).append("\nМастер • ").append(level(scene.main[MASTER])).append(" дБ\n");
            for(int i=0;i<N;i++)s.append("\n").append(scene.names[i]).append("    ").append(level(scene.ch[i][LEVEL])).append(" дБ")
                .append(scene.ch[i][MUTE]==1?"   Mute":"").append(scene.ch[i][SOLO]==1?"   Solo":"");
            host.confirm("Применить сцену?",s+"\n\nФайлы сохранятся. Уровни звука могут измениться.",()->{
                if(host.transport.playing)host.transport.stop();
                host.apply(scene);
            });
        }catch(Exception e){host.hint("Не удалось прочитать сцену AtlasMix/1");}
    }
    void share(String data){
        try{
            File dir=new File(host.getCacheDir(),"mix-shared");
            if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException();
            File[] old=dir.listFiles();if(old!=null)for(File f:old)if(System.currentTimeMillis()-f.lastModified()>86400000L)f.delete();
            File f=File.createTempFile("Atlas-",".json",dir);
            try(OutputStream out=new FileOutputStream(f)){out.write(data.getBytes(StandardCharsets.UTF_8));}
            Uri u=FileProvider.getUriForFile(host,"ru.atlas.one.mix",f);
            Intent share=new Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM,u)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            host.startActivity(Intent.createChooser(share,"Отправить сцену"));
        }catch(Exception e){host.hint("Не удалось передать сцену");}
    }
    String book(){
        JSONArray result=new JSONArray().put("AtlasMixLibrary/1");
        for(String name:names())result.put(new JSONArray().put(name).put(storage.getString(PREFIX+name,"")));
        return result.toString();
    }
    static Map<String,String> parseLibrary(String data)throws Exception{
        JSONArray doc=MixState.document(data);
        if(doc.length()<2||doc.length()>101||!"AtlasMixLibrary/1".equals(doc.get(0)))throw new IOException();
        Map<String,String> library=new LinkedHashMap<>();
        for(int i=1;i<doc.length();i++){
            JSONArray item=doc.getJSONArray(i);
            if(item.length()!=2)throw new IOException();
            String name=MixState.name((String)item.get(0));
            if(library.put(name,MixState.decode((String)item.get(1)).encode())!=null)throw new IOException();
        }
        return library;
    }
    void merge(Map<String,String> incoming){
        int added=0;
        StringJoiner conflicts=new StringJoiner(", ");
        for(Map.Entry<String,String> entry:incoming.entrySet()){
            String old=storage.getString(PREFIX+entry.getKey(),null);
            if(old==null)added++;
            else if(!old.equals(entry.getValue()))conflicts.add(entry.getKey());
        }
        if(added+names().size()>limit){
            host.hint("Недостаточно мест. Увеличьте лимит сцен или освободите место.");return;
        }
        if(added==0&&conflicts.length()==0){host.hint("Сцены уже совпадают");return;}
        ru.tools.FieldDialog dialog=new ru.tools.FieldDialog(host).setTitle("Объединить библиотеки?")
            .setMessage("Новых сцен — "+added+". Локальные сцены сохранятся."+
                (conflicts.length()>0?"\n\nРазличаются сцены с одинаковыми именами\n"+conflicts:""));
        dialog.setNegativeButton("Отмена",null);
        dialog.setPositiveButton("Только новые",(d,i)->mergeConfirmed(incoming,false));
        if(conflicts.length()>0)dialog.setNeutralButton("Заменить совпавшие",(d,i)->
            host.confirm("Перезаписать одноимённые сцены?",conflicts.toString(),()->mergeConfirmed(incoming,true)));
        dialog.show();
    }
    void mergeConfirmed(Map<String,String> incoming,boolean replace){
        SharedPreferences.Editor e=storage.edit();int n=0;
        for(Map.Entry<String,String> item:incoming.entrySet()){
            String k=PREFIX+item.getKey();
            if(replace||!storage.contains(k)){e.putString(k,item.getValue());n++;}
        }
        e.apply();host.hint("Записано сцен — "+n);host.drawPage();
    }
    static String read(InputStream stream)throws IOException{return read(stream,32768);}
    static String read(InputStream stream,int max)throws IOException{
        try(InputStream in=stream;ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] bytes=new byte[4096];int n;
            while((n=in.read(bytes))!=-1){
                if(out.size()+n>max||n==0)throw new IOException();
                out.write(bytes,0,n);
            }
            return out.toString("UTF-8");
        }
    }
    void document(int code,Uri uri){
        String value=host.exportScene;MixTransport transport=host.transport;
        if(transport.busy)return;
        transport.busy=true;transport.worker.execute(()->{
            try{
                ContentResolver cr=host.getContentResolver();
                if(code==LOAD_BOOK){
                    Map<String,String> incoming=parseLibrary(read(cr.openInputStream(uri),2<<20));
                    complete(()->merge(incoming));
                }else if(code==IMPORT){
                    String data=read(cr.openInputStream(uri));complete(()->preview(data));
                }else{
                    try(OutputStream out=cr.openOutputStream(uri,"wt")){out.write(value.getBytes(StandardCharsets.UTF_8));}
                    complete(()->host.hint("Файл сохранён"));
                }
            }catch(Exception e){complete(()->host.hint("Проверьте доступ и размер файла сцены"));}
        });
    }
    void complete(Runnable run){host.runOnUiThread(()->{
        if(host.transport.disposed)return;host.transport.busy=false;host.update();
        if(!host.isFinishing())run.run();
    });}
}
