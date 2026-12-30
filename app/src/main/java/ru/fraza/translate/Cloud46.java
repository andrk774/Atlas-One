package ru.fraza.translate;

import android.app.*;
import android.content.*;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.text.InputType;
import android.util.Base64;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import ru.tools.*;
import static ru.fraza.translate.CloudApi46.Options;

/**
 * No network is used by inventory, routing or configuration. The caller asks the
 * user before translate(). A settings revision binds that approval to one endpoint.
 */
public final class Cloud46 {
    private Cloud46(){}
    private static final String[] IDS={"google","yandex","microsoft","deepl","libre","model"};
    private static final String ALIAS="Atlas.Fraza.Providers.v1";
    private static final ExecutorService CONFIG=Executors.newSingleThreadExecutor();
    private static final String PREFS="atlas.translate.providers.v1";
    private static final Map<String,Account> CACHE=new HashMap<>();

    public static String label(String id){
        switch(id){
            case "google":return "Google Cloud Translation";
            case "yandex":return "Яндекс Переводчик API";
            case "microsoft":return "Microsoft Translator";
            case "deepl":return "DeepL API";
            case "libre":return "LibreTranslate";
            case "model":return "Своя модель · совместимый API";
            default:return "Неизвестный сервис";
        }
    }
    public static String canonical(String tag){return Catalog46.canonical(tag);}
    private static SharedPreferences prefs(Context c){return ru.atlas.one.LocalUsers.prefs(c,PREFS);}
    static final class Account {
        final Options options;
        final String revision,sealed,encoded;
        final long refreshed;
        final Catalog46 catalog;
        Account(Options options,String revision,String sealed,String encoded,long refreshed)throws Exception{
            this.options=options;this.revision=revision;this.sealed=sealed;this.encoded=encoded;this.refreshed=refreshed;
            catalog=encoded.isEmpty()?Catalog46.seed(options.id,options.modelLanguages):Catalog46.parse(options.id,encoded);
        }
        String open()throws IOException{
            if(sealed.isEmpty())return "";
            try{
                String[] parts=sealed.split(":");
                Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(Cipher.DECRYPT_MODE,secret(false),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
                cipher.updateAAD(options.binding().getBytes(StandardCharsets.UTF_8));
                return new String(cipher.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),StandardCharsets.UTF_8);
            }catch(Exception unavailable){throw new IOException("Ключ недоступен. Введите его заново в настройках сервиса");}
        }
    }
    private static SecretKey secret(boolean create)throws Exception{
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        if(store.containsAlias(ALIAS))return (SecretKey)store.getKey(ALIAS,null);
        if(!create)throw new IOException("Ключ не найден");
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }
    private static String protect(Options o,String key)throws Exception{
        if(key.isEmpty())return "";
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,secret(true));
        cipher.updateAAD(o.binding().getBytes(StandardCharsets.UTF_8));
        return Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+":"+
                Base64.encodeToString(cipher.doFinal(key.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
    }
    private static synchronized Account read(Context c,String id){
        SharedPreferences p=prefs(c);String key=id+".";String cache=ru.atlas.one.LocalUsers.session(c)+"."+id;
        String version=p.getString(key+"revision","");
        if(version.isEmpty()){CACHE.remove(cache);return null;}
        Account existing=CACHE.get(cache);
        if(existing!=null&&existing.revision.equals(version))return existing;
        try{
            Options options=new Options(id,p.getString(key+"base",""),p.getString(key+"extra",""),p.getString(key+"languages",""));
            Account account=new Account(options,version,p.getString(key+"key",""),p.getString(key+"encoded",""),p.getLong(key+"time",0L));
            CACHE.put(cache,account);return account;
        }catch(Exception invalid){return null;}
    }
    private static synchronized void write(Context c,String id,Account account,String guard)throws IOException{
        if(!ru.atlas.one.LocalUsers.session(c).equals(ru.atlas.one.LocalUsers.active(c))||!guard.equals(revision(c,id)))throw new IOException("Параметры изменились. Откройте настройки заново");
        String key=id+".";
        SharedPreferences.Editor e=prefs(c).edit();
        if(account==null){
            for(String suffix:new String[]{"revision","base","extra","languages","key","encoded","time"})e.remove(key+suffix);
        }else{
            Options o=account.options;
            e.putString(key+"revision",account.revision).putString(key+"base",o.base).putString(key+"extra",o.extra)
                    .putString(key+"languages",o.modelLanguages).putString(key+"key",account.sealed)
                    .putString(key+"encoded",account.encoded).putLong(key+"time",account.refreshed);
        }
        CACHE.remove(ru.atlas.one.LocalUsers.session(c)+"."+id);
        if(!e.commit())throw new IOException("Не удалось сохранить настройки");
    }
    static void save(Context c,Options o,String token,Account old,boolean clear)throws Exception{
        boolean binding=old!=null&&old.options.binding().equals(o.binding());
        boolean keep=!clear&&token.isEmpty()&&old!=null&&!old.sealed.isEmpty();
        if(keep&&!binding)throw new IOException("Для нового адреса или модели введите ключ заново либо отметьте удаление ключа");
        if(!keep)CloudApi46.validateKey(o,token);
        String encrypted=keep?old.sealed:protect(o,token);
        boolean copy=binding&&encrypted.equals(old.sealed)&&!o.id.equals("model");
        Account account=new Account(o,UUID.randomUUID().toString(),encrypted,copy?old.encoded:"",copy?old.refreshed:0L);
        write(c,o.id,account,old==null?"":old.revision);
    }
    static void remove(Context c,String id,String version)throws IOException{write(c,id,null,version);}
    public static String revision(Context c,String id){Account a=read(c,id);return a==null?"":a.revision;}
    // Stable order for automatic routing. A localhost process is still external
    // to this app and requires the same explicit approval as an Internet service.
    public static synchronized List<String> providers(Context c){
        List<String> out=new ArrayList<>();
        Map<String,Integer> priority=new HashMap<>();
        for(String id:IDS){
            Account a=read(c,id);if(a==null)continue;
            out.add(id);
            priority.put(id,a.options.base.startsWith("http://127.0.0.1:")?0:a.refreshed!=0?1:2);
        }
        out.sort(Comparator.comparingInt(priority::get));
        return out;
    }
    public static String destination(Context c,String id){
        Account a=read(c,id);return a==null?"":a.options.translationUrl();
    }
    public static Set<String> languages(Context c,String id){
        Account a=read(c,id);return a==null?Collections.emptySet():a.catalog.all();
    }
    public static Set<String> allLanguages(Context c){
        Set<String> out=new LinkedHashSet<>();
        for(String id:providers(c))out.addAll(languages(c,id));
        return Collections.unmodifiableSet(out);
    }
    public static boolean supports(Context c,String id,String from,String to){
        Account a=read(c,id);
        return a!=null&&a.catalog.supports(from,to);
    }
    public static String catalogInfo(Context c,String id){
        Account a=read(c,id);
        if(a==null)return "Не подключено";
        int size=a.catalog.all().size();
        if(id.equals("model"))return "Задано вручную · "+size;
        if(size==0)return "Нужно загрузить языки";
        if(a.refreshed==0L)return "Встроенный список · "+size+" · требует сверки";
        return "Языков "+size+" · "+android.text.format.DateFormat.getDateFormat(c).format(new Date(a.refreshed));
    }
    private static boolean current(Context c){
        return ru.atlas.one.LocalUsers.session(c).equals(ru.atlas.one.LocalUsers.active(c));
    }
    private static void requireCurrent(Context c)throws IOException{
        if(!current(c))throw new IOException("Пользователь изменился. Откройте переводчик заново");
    }
    private static void refresh(Context c,Account a)throws IOException{
        requireCurrent(c);
        if(!a.revision.equals(revision(c,a.options.id)))throw new IOException("Настройки уже изменены");
        try{
            String id=a.options.id;
            okhttp3.Request request=CloudApi46.catalog(a.options,a.open());
            requireCurrent(c);
            String json=CloudApi46.send(request);
            Catalog46 refreshed=Catalog46.parse(id,json);
            Account replacement=new Account(a.options,UUID.randomUUID().toString(),a.sealed,
                    refreshed.encode(id),System.currentTimeMillis());
            write(c,id,replacement,a.revision);
        }catch(IOException safe){throw safe;}
        catch(Exception malformed){throw new IOException("Сервис не вернул корректный список языков");}
    }
    /** Synchronous worker API. The UI owns the explicit approval of each batch. */
    public static String translate(Context c,String id,String from,String to,String text)throws Exception{
        return translate(c,id,from,to,text,revision(c,id));
    }
    public static String translate(Context c,String id,String from,String to,String text,String expectedRevision)throws Exception{
        Account a=read(c,id);
        if(a==null||!a.revision.equals(expectedRevision))throw new IOException("Изменился поставщик. Подтвердите перевод заново");
        if(!a.catalog.supports(from,to))throw new IOException("Пара не поддерживается. Обновите список языков");
        if(text==null||text.trim().isEmpty()||text.length()>10000)throw new IOException("Длина фрагмента от 1 до 10 000 символов");
        try{
            okhttp3.Request request=CloudApi46.translation(a.options,a.open(),a.catalog,from,to,text);
            requireCurrent(c);
            String json=CloudApi46.send(request);
            requireCurrent(c);
            return CloudApi46.parse(id,json);
        }catch(IOException safe){throw safe;}
        catch(Exception malformed){throw new IOException("Не удалось прочитать перевод. Проверьте параметры сервиса");}
    }

    public static void settings(Activity a,Runnable changed){
        String[] names=new String[IDS.length],desc=new String[IDS.length];
        for(int i=0;i<IDS.length;i++){
            names[i]=label(IDS[i]);desc[i]=catalogInfo(a,IDS[i]);
        }
        new FieldDialog(a).setTitle("Сервисы перевода")
                .setAdapter(new ChoiceList(names).captions(desc),(d,pos)->provider(a,IDS[pos],changed))
                .setNegativeButton("Закрыть",null).show();
    }
    private static void provider(Activity a,String id,Runnable changed){
        Account account=read(a,id);
        if(account==null){edit(a,id,null,changed);return;}
        boolean model=id.equals("model");
        String[] rows=model?new String[]{"Изменить подключение","Список языков","Удалить подключение"}:
            new String[]{"Изменить подключение","Список языков","Обновить языки","Удалить подключение"};
        String[] hints=model?new String[]{account.options.base,catalogInfo(a,id),"Удалить адрес и ключ с устройства"}:
            new String[]{account.options.base,catalogInfo(a,id),"Запросить список у сервиса","Удалить адрес, ключ и каталог с устройства"};
        new FieldDialog(a).setTitle(label(id)).setAdapter(new ChoiceList(rows).captions(hints),(d,index)->{
            if(index==0){edit(a,id,account,changed);return;}
            if(index==1){
                List<String> items=new ArrayList<>();
                for(String tag:account.catalog.all()){
                    String name=Locale.forLanguageTag(tag).getDisplayName(new Locale("ru"));
                    items.add((name.isEmpty()?tag:name)+"  ·  "+tag);
                }
                Collections.sort(items);
                FieldDialog dialog=new FieldDialog(a).setTitle(catalogInfo(a,id));
                if(items.isEmpty())dialog.setMessage("Сначала запросите список языков у сервера.");
                else dialog.setItems(items.toArray(new String[0]),null);
                dialog.setNegativeButton("Назад",(x,n)->provider(a,id,changed)).show();return;
            }
            if(index==rows.length-1){
                new FieldDialog(a).setTitle("Отключить сервис?")
                        .setMessage(label(id)+" будет исключён из автоматического выбора. Данные подключения на этом устройстве будут удалены.")
                        .setNegativeButton("Отмена",null)
                        .setPositiveButton("Удалить",(x,n)->perform(a,()->remove(a,id,account.revision),
                                "Сервис отключён",changed)).show();return;
            }
            requestLanguages(a,account,changed);
        }).setNegativeButton("К списку",(d,i)->settings(a,changed)).show();
    }
    private static void requestLanguages(Activity a,Account account,Runnable changed){
        new FieldDialog(a).setTitle("Обновить языки?")
                .setMessage("Запросить список у "+account.options.base+"? Будут использованы данные авторизации, если они нужны. Текст для перевода не отправляется. При ошибке останется прежний список.")
                .setNegativeButton("Отмена",null)
                .setPositiveButton("Обновить",(x,n)->perform(a,()->refresh(a,account),
                        "Список обновлён",changed)).show();
    }
    private interface Command{void run()throws Exception;}
    private static void perform(Activity a,Command command,String success,Runnable changed){
        Toast.makeText(a,"Выполняется…",Toast.LENGTH_SHORT).show();
        CONFIG.execute(()->{
            String problem;
            try{requireCurrent(a);command.run();problem=null;}
            catch(IOException ex){problem=ex.getMessage()==null?"Не удалось выполнить запрос":ex.getMessage();}
            catch(Exception ex){problem="Проверьте настройки и доступность хранилища ключей Android";}
            String result=problem;
            a.runOnUiThread(()->{
                if(a.isDestroyed()||a.isFinishing()||!current(a))return;
                Toast.makeText(a,result==null?success:result,Toast.LENGTH_LONG).show();
                if(result==null&&changed!=null)changed.run();
            });
        });
    }
    private static EditText field(LinearLayout box,String title,String value,String hint,boolean secret){
        EditText field=new EditText(box.getContext());
        field.setSingleLine();field.setSaveEnabled(false);field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        field.setInputType(InputType.TYPE_CLASS_TEXT|(secret?InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
        field.setHint(hint);field.setText(value);
        Fields.label(field,title);box.addView(field,-1,-2);
        return field;
    }
    private static void edit(Activity a,String id,Account old,Runnable changed){
        Context light=Fields.light(a);
        LinearLayout box=Fields.body(light);
        boolean model=id.equals("model"),custom=model||id.equals("libre"),deep=id.equals("deepl");
        String base=old!=null?old.options.base:custom?"":new Options(id,"",id.equals("yandex")?"default":"","").base;
        String extra=old==null?"":old.options.extra;
        String langs=old==null?"ru en":old.options.modelLanguages;
        box.addView(Fields.note(light,"Сохранение не отправляет текст. Сервис появится в списке выбора. Стоимость зависит от вашего тарифа."));
        CheckBox pro=new CheckBox(light);
        if(deep){
            pro.setText("Тариф DeepL API Pro");pro.setChecked(base.equals(CloudApi46.DEEPL));box.addView(pro);
            TextView url=Fields.note(light,base);box.addView(url);
            pro.setOnCheckedChangeListener((b,yes)->url.setText(yes?CloudApi46.DEEPL:CloudApi46.FREE));
        }else if(!custom)box.addView(Fields.note(light,base));
        EditText endpoint=custom?field(box,"Базовый адрес",base,model?"https://example.org/v1":"https://example.org",false):null;
        if(custom)box.addView(Fields.note(light,model?"Для API, совместимого с OpenAI. Укажите адрес до /chat/completions. Для локального сервера можно ввести http://127.0.0.1:8080/v1.":"Укажите адрес до /translate. Пары и направления нужно загрузить с вашего сервера."));
        EditText config=model?field(box,"ID модели",extra,"Имя из настроек сервера",false)
                :id.equals("yandex")?field(box,"ID каталога",extra,"folderId",false)
                :id.equals("microsoft")?field(box,"Регион Azure",extra,"Пусто для глобального ресурса",false):null;
        EditText languages=model?field(box,"Коды языков",langs,"ru en de pt-BR",false):null;
        if(model)box.addView(Fields.note(light,"Укажите через пробел только языки, для которых модель переводит в обе стороны. Этот список задаёте вы, проверка на сервере не выполняется."));
        boolean stored=old!=null&&!old.sealed.isEmpty();
        EditText key=field(box,custom?"Ключ API, если нужен":"Ключ API","",stored?"Пусто — оставить сохранённый":"Введите ключ",true);
        CheckBox clear=new CheckBox(light);
        if(stored&&custom){clear.setText("Убрать старый ключ");box.addView(clear);}
        if(stored)box.addView(Fields.note(light,"При смене адреса, региона или модели введите ключ заново."));
        AlertDialog dialog=new FieldDialog(a).setTitle(label(id)).setView(box).setNegativeButton("Отмена",null)
                .setPositiveButton("Сохранить",null).create();
        if(dialog.getWindow()!=null)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.setOnDismissListener(d->key.getText().clear());
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            Options o;
            String token=key.getText().toString().trim();
            boolean drop=clear.isChecked();
            try{
                String address=custom?endpoint.getText().toString().trim():deep&&pro.isChecked()?CloudApi46.DEEPL:"";
                o=new Options(id,address,config==null?"":config.getText().toString().trim(),
                        languages==null?"":languages.getText().toString().trim());
                if(!stored||drop||!token.isEmpty())CloudApi46.validateKey(o,token);
                if(stored&&!drop&&token.isEmpty()&&!old.options.binding().equals(o.binding())){
                    key.setError("Введите ключ для нового подключения");return;
                }
            }catch(IllegalArgumentException invalid){Toast.makeText(a,invalid.getMessage(),Toast.LENGTH_LONG).show();return;}
            key.getText().clear();
            dialog.dismiss();
            perform(a,()->save(a,o,token,old,drop),"Параметры сохранены",()->{
                if(changed!=null)changed.run();
                Account account=read(a,id);
                if(!model&&account!=null&&account.refreshed==0L&&a.hasWindowFocus()&&!a.isFinishing())
                    requestLanguages(a,account,changed);
            });
        });
    }
}
