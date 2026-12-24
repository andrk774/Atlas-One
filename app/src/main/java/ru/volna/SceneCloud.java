package ru.volna;

import android.content.SharedPreferences;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.json.JSONArray;
import okhttp3.*;
import ru.tools.FieldDialog;

/** Manual, two-way WebDAV sync. No background jobs or saved credentials. */
final class SceneCloud {
    static final int MAX=2<<20;
    static final MediaType JSON=MediaType.parse("application/json; charset=utf-8");
    final MixScenes scenes;
    final ProMixer host;
    final OkHttpClient http;
    String address="",login="";
    Call active;
    Map<String,String> beforeSync,afterSync;
    static final int PHONE=0,SERVER=1,BOTH=2;
    boolean canUndo(){return beforeSync!=null&&afterSync!=null&&active==null;}
    void restore(){
        if(!canUndo()||!current())return;
        if(!afterSync.equals(local())||beforeSync.size()>scenes.limit){changed();return;}
        SharedPreferences.Editor edit=scenes.storage.edit();
        for(String n:afterSync.keySet())if(!beforeSync.containsKey(n))edit.remove(MixScenes.PREFIX+n);
        for(Map.Entry<String,String> e:beforeSync.entrySet())edit.putString(MixScenes.PREFIX+e.getKey(),e.getValue());
        edit.apply();beforeSync=afterSync=null;host.drawPage();host.hint("Локальная библиотека восстановлена");
    }
    SceneCloud(MixScenes library){
        this(library,new OkHttpClient.Builder().callTimeout(20,TimeUnit.SECONDS)
            .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build());
    }
    SceneCloud(MixScenes library,OkHttpClient client){scenes=library;host=scenes.host;http=client;}
    void cancel(){if(active!=null){active.cancel();active=null;}}
    EditText entry(LinearLayout box,String hint,String value,int variation){
        EditText f=new EditText(host);f.setHint(hint);f.setText(value);f.setSingleLine();
        f.setInputType(InputType.TYPE_CLASS_TEXT|variation|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        f.setSaveEnabled(false);f.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        box.addView(f,LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT);return f;
    }
    void show(){
        if(active!=null){
            host.confirm("Прервать обмен?","Сервер уже мог принять запись. После остановки повторите сравнение.",this::cancel);return;
        }
        LinearLayout box=new LinearLayout(host);box.setOrientation(LinearLayout.VERTICAL);
        EditText url=entry(box,"https://…/mix.json",address,InputType.TYPE_TEXT_VARIATION_URI);
        EditText user=entry(box,"Имя пользователя",login,InputType.TYPE_TEXT_VARIATION_NORMAL);
        EditText password=entry(box,"Пароль приложения","",InputType.TYPE_TEXT_VARIATION_PASSWORD);
        new FieldDialog(host).setTitle("Сцены • WebDAV")
            .setMessage("Укажите полный адрес файла в существующей папке. Используйте свой доверенный сервер. Пароль не сохраняется. Сначала загрузим список для сравнения.")
            .setView(box).setPositiveButton("Сравнить",(d,i)->{
                try{
                    String u=url.getText().toString().trim(),name=user.getText().toString().trim();
                    Request request=request(u,name,password.getText().toString());
                    address=u;login=name;compare(request);
                }catch(IllegalArgumentException e){host.hint("Нужны HTTPS, путь к файлу .json и корректная пара логин / пароль");}
                finally{password.getText().clear();}
            }).setNegativeButton("Отмена",null).show();
    }
    static Request request(String s,String user,String password){
        HttpUrl url=HttpUrl.parse(s);
        if(url==null||!url.isHttps()||!url.username().isEmpty()||!url.password().isEmpty()||
            url.query()!=null||url.fragment()!=null||!url.encodedPath().toLowerCase(Locale.ROOT).endsWith(".json")
            ||user.contains(":")||user.isEmpty()!=password.isEmpty()||s.contains("\\")||s.matches("(?s).*[\\p{Cntrl}].*"))
            throw new IllegalArgumentException();
        Request.Builder b=new Request.Builder().url(url).header("Cache-Control","no-store, no-cache");
        if(!user.isEmpty())b.header("Authorization",Credentials.basic(user,password,java.nio.charset.StandardCharsets.UTF_8));
        return b.build();
    }
    static final class Remote {
        final Map<String,String> data;
        final String tag;
        final boolean missing;
        Remote(Map<String,String> data,String tag,boolean missing){
            this.data=data;this.tag=tag;this.missing=missing;
        }
        boolean safe(){return missing||tag!=null&&tag.matches("\"[!#-~]{1,256}\"");}
        Request put(Request get,Map<String,String> merged){
            if(!safe()||merged.isEmpty()||merged.size()>100)throw new IllegalArgumentException();
            JSONArray a=new JSONArray().put("AtlasMixLibrary/1");
            for(Map.Entry<String,String> e:merged.entrySet())a.put(new JSONArray().put(e.getKey()).put(e.getValue()));
            byte[] body=a.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            if(body.length>MAX)throw new IllegalArgumentException();
            return get.newBuilder().header(missing?"If-None-Match":"If-Match",missing?"*":tag)
                .put(RequestBody.create(JSON,body)).build();
        }
    }
    static Remote decode(Response response)throws Exception{
        if(response.code()==404)return new Remote(Collections.emptyMap(),null,true);
        if(response.code()!=200||response.body()==null)throw new IOException();
        return new Remote(MixScenes.parseLibrary(MixScenes.read(response.body().byteStream(),MAX)),response.header("ETag"),false);
    }
    Map<String,String> local(){
        LinkedHashMap<String,String> data=new LinkedHashMap<>();
        for(String n:scenes.names())data.put(n,scenes.storage.getString(MixScenes.PREFIX+n,""));
        return data;
    }
    static final class Plan {
        final Map<String,String> local;
        final Remote remote;
        final List<String> conflicts=new ArrayList<>();
        int download,upload;
        Plan(Map<String,String> a,Remote b){
            local=a;remote=b;
            for(String name:a.keySet()){
                if(!b.data.containsKey(name))upload++;
                else if(!a.get(name).equals(b.data.get(name)))conflicts.add(name);
            }
            for(String name:b.data.keySet())if(!a.containsKey(name))download++;
        }
        Map<String,String> resolve(int mode){
            if(mode!=BOTH)return merge(mode==SERVER);
            Map<String,String> all=merge(false);
            for(String name:conflicts){
                int i=1;
                while(true){
                    String suffix=" · сервер"+(i==1?"":" "+i);
                    int end=Math.min(name.length(),42-suffix.length());
                    if(end>0&&Character.isHighSurrogate(name.charAt(end-1)))end--;
                    String copy=MixState.name(name.substring(0,end)+suffix);
                    if(!all.containsKey(copy)){all.put(copy,remote.data.get(name));break;}
                    i++;
                }
            }
            return all;
        }
        Map<String,String> merge(boolean preferRemote){
            Map<String,String> all=new LinkedHashMap<>(preferRemote?local:remote.data);
            all.putAll(preferRemote?remote.data:local);return all;
        }
    }
    boolean current(){return host.active&&!host.isFinishing()&&!host.isDestroyed()&&!host.kids();}
    void compare(Request get){
        if(!current()||active!=null)return;
        Map<String,String> before=local();host.hint("Читаем библиотеку с сервера…");
        send(get,r->preview(get,new Plan(before,r)));
    }
    void preview(Request get,Plan p){
        if(!p.local.equals(local())){changed();return;}
        if(p.download+p.upload+p.conflicts.size()==0){host.hint(p.remote.missing?"Сначала сохраните сцену":"Библиотеки уже совпадают");return;}
        if(p.local.size()+p.download>scenes.limit){host.hint("Увеличьте лимит сцен. Объединение требует мест — "+(p.local.size()+p.download));return;}
        if(!p.remote.safe()){
            host.hint("Нет сильного ETag. Доступен только импорт без изменений на сервере.");
            scenes.merge(p.remote.data);return;
        }
        FieldDialog d=new FieldDialog(host).setTitle("Обмен сценами").setMessage(get.url().host()+
            (p.remote.missing?"\nБудет создан новый файл.":"")+"\nНовых на телефон — "+p.download+"\nНовых на сервер — "+p.upload+
            "\nСцены не удаляются. Передаются названия и параметры без аудиофайлов."+
            (p.conflicts.isEmpty()?"":"\n\nРазличаются настройки\n"+String.join(", ",p.conflicts)+"\nКакие версии сохранить на обеих сторонах?"));
        d.setNegativeButton("Отмена",null);
        if(p.conflicts.isEmpty())d.setPositiveButton("Объединить",(dialog,i)->apply(get,p,false));
        else d.setPositiveButton("Выбрать версии",(dialog,i)->host.choose("При совпадении имён",
            new String[]{"Оставить обе копии","Выбрать телефон","Выбрать сервер"},choice->{
                int mode=choice==0?BOTH:choice==1?PHONE:SERVER;
                Map<String,String> result=p.resolve(mode);
                if(result.size()>scenes.limit){host.hint("Для копий нужно мест — "+result.size()+". Измените лимит или выбор.");return;}
                String detail=mode==BOTH?"Версии сервера получат суффикс «· сервер».":mode==PHONE?
                    "Для всех конфликтов сохранятся версии телефона.":"Для всех конфликтов сохранятся версии сервера.";
                host.confirm("Синхронизировать "+result.size()+" сцен?",detail+"\n"+get.url().host(),()->apply(get,p,mode));
            }));
        d.show();
    }
    void changed(){host.hint("Библиотека изменилась. Сравните сцены заново.");}
    void apply(Request get,Plan plan,boolean preferRemote){
        apply(get,plan,preferRemote?SERVER:PHONE);
    }
    void apply(Request get,Plan plan,int mode){
        if(!current()||active!=null)return;
        Map<String,String> all=plan.resolve(mode);
        if(all.size()>scenes.limit||!plan.local.equals(local())){changed();return;}
        Runnable verify=()->send(get,r->{
            if(!r.data.equals(all)||all.size()>scenes.limit||!plan.local.equals(local())){changed();return;}
            SharedPreferences.Editor edit=scenes.storage.edit();
            for(Map.Entry<String,String> e:all.entrySet())edit.putString(MixScenes.PREFIX+e.getKey(),e.getValue());
            if(!plan.local.equals(all)){beforeSync=plan.local;afterSync=all;}
            edit.apply();host.drawPage();host.hint("Сверено сцен — "+all.size());
        });
        if(all.equals(plan.remote.data)){verify.run();return;}
        try{
            for(String data:all.values())MixState.decode(data);
            send(plan.remote.put(get,all),ignored->verify.run());
        }catch(Exception e){host.hint("Проверьте формат и размер библиотеки");}
    }
    void send(Request request,Consumer<Remote> then){
        if(!current()||active!=null)return;
        active=http.newCall(request);
        active.enqueue(new Callback(){
            void done(Call call,Remote r,String error){
                host.runOnUiThread(()->{
                    if(call!=active)return;
                    active=null;if(!current())return;
                    if(error!=null)host.hint(error);else then.accept(r);
                });
            }
            public void onFailure(Call c,IOException e){done(c,null,"Нет ответа WebDAV. Повторите сравнение.");}
            public void onResponse(Call c,Response res){
                try(Response r=res){
                    if(r.code()==401||r.code()==403){done(c,null,"В доступе отказано. Проверьте логин и права на файл.");return;}
                    if(r.code()==507){done(c,null,"Недостаточно места на сервере");return;}
                    if(r.code()==412||r.code()==409){done(c,null,"Конфликт на сервере. Сравните заново.");return;}
                    if("PUT".equals(request.method())){
                        if(r.code()==200||r.code()==201||r.code()==204){done(c,null,null);return;}
                    }else if(r.code()==200||r.code()==404){done(c,decode(r),null);return;}
                    done(c,null,"WebDAV • HTTP "+r.code()+". Проверьте адрес и права.");
                }catch(Exception e){done(c,null,"Нужна библиотека AtlasMixLibrary/1 до 2 МиБ");}
            }
        });
    }
}
