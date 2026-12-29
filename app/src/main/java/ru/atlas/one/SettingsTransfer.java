package ru.atlas.one;

import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.json.JSONObject;

/** A portable, password-protected allowlist. Never serialize account or connection preferences. */
public final class SettingsTransfer extends SheetPage {
    static final int LIMIT=65536;
    static final String HOME="atlas.one.launcher", RULES="atlas.rules";
    private EditText password;
    private CheckBox home,rules;
    private CheckBox include(String label){
        CheckBox b=new CheckBox(this);b.setText(label);b.setTextColor(0xff24364a);
        b.setChecked(true);b.setMinHeight(dp(48));page.addView(b);return b;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        showPage("Копия настроек","AES-256-GCM · Пароль от 12 символов. Сохраните его отдельно. В копию не входят аккаунты, ключи, журнал и файлы.");
        home=include("Оформление и расположение плиток");
        rules=include("Сценарии и расписания");
        password=new EditText(this);
        password.setHint("Пароль архива");password.setTextColor(0xff202938);password.setHintTextColor(0xff52627d);
        password.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        password.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        password.setSaveEnabled(false);password.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        ru.tools.Fields.paper(password);
        page.addView(password);
        action("Что потребуется на другом устройстве",()->new ru.tools.FieldDialog(this).setTitle("Перед переносом").setMessage(LocalHealth.portability(this)).setPositiveButton("Готово",null).show());
        action("Создать копию",()->pick(true));
        action("Восстановить выбранное",()->confirm("Заменить настройки?","В выбранных разделах будут заменены настройки из копии. Восстановленные расписания могут запускаться в фоне.",()->pick(false)));
    }
    void pick(boolean saving){
        if(password.length()<12||!home.isChecked()&&!rules.isChecked()){status.setText("Укажите пароль и выберите данные");return;}
        Intent intent=new Intent(saving?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
                .setType(saving?"application/octet-stream":"*/*").addCategory(Intent.CATEGORY_OPENABLE);
        if(saving)intent.putExtra(Intent.EXTRA_TITLE,"Atlas-settings.atlas");
        startActivityForResult(intent,saving?1:2);
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null||code!=1&&code!=2)return;
        if(password.length()<12){status.setText("Введите пароль и повторите выбор файла");return;}
        boolean desktop=home.isChecked(),automation=rules.isChecked();
        char[] pass=new char[password.length()];
        password.getText().getChars(0,pass.length,pass,0);password.setText("");
        Uri dest=data.getData();
        final JSONObject[] pending=new JSONObject[2];
        work(()->{
            try{
                if(code==1){
                    byte[] plain=exportData(this,desktop,automation).toString().getBytes(StandardCharsets.UTF_8);
                    byte[] sealed=crypt(true,plain,pass);
                    RestoreTrial.requireEmpty(getContentResolver(),dest);
                    try(OutputStream out=getContentResolver().openOutputStream(dest,"wt")){
                        if(out==null)throw new IOException("Не удалось создать файл");
                        out.write(sealed);
                    }
                    return "Зашифрованная копия сохранена";
                }
                byte[] bytes;
                try(InputStream in=getContentResolver().openInputStream(dest)){
                    if(in==null)throw new IOException("Файл недоступен");
                    ByteArrayOutputStream buf=new ByteArrayOutputStream();
                    byte[] block=new byte[4096];int n;
                    while((n=in.read(block))!=-1){if(n+buf.size()>LIMIT)throw new IOException("Слишком большой архив");buf.write(block,0,n);}
                    bytes=buf.toByteArray();
                }
                byte[] plain=crypt(false,bytes,pass);
                try{
                    JSONObject source=new JSONObject(new String(plain,StandardCharsets.UTF_8));
                    JSONObject before=exportData(this,desktop,automation);
                    String preview=preview(before,source,desktop,automation);
                    pending[0]=source;pending[1]=before;
                    return preview;
                }finally{Arrays.fill(plain,(byte)0);}
            }catch(GeneralSecurityException ex){throw new IOException("Не удалось проверить пароль или целостность архива");}
            finally{Arrays.fill(pass,'\0');}
        },message->{
            if(pending[0]==null){status.setText(message);return;}
            status.setText("Изменения ещё не применены");
            confirm("Что изменится при восстановлении",message,()->work(()->{
                applyIfUnchanged(this,pending[1],pending[0],desktop,automation);
                return "Восстановлено. Откройте сценарии и рабочий стол заново.";
            },status::setText));
        });
    }
    static String preview(Context c,JSONObject source,boolean home,boolean rules)throws Exception{
        return preview(exportData(c,home,rules),source,home,rules);
    }
    private static String preview(JSONObject old,JSONObject source,boolean home,boolean rules)throws Exception{
        StringBuilder out=new StringBuilder();
        for(String name:new String[]{HOME,RULES}){
            boolean desk=name.equals(HOME);
            if(!source.has(name))continue;
            out.append(desk?"Рабочий стол":"Сценарии");
            if(!(desk?home:rules)){out.append(" • пропущено\n");continue;}
            JSONObject before=old.getJSONObject(name),after=source.getJSONObject(name);
            if(!desk)validateRules(after);
            if(desk&&!hasVisibleSection(after))throw new IOException("В профиле скрыты все разделы");
            SortedSet<String> add=new TreeSet<>(),replace=new TreeSet<>(),remove=new TreeSet<>();
            int same=0;
            for(Iterator<String> it=after.keys();it.hasNext();){
                String key=it.next();
                if(!valid(key,after.get(key),desk))throw new IOException("Копия содержит недопустимые параметры");
                if(!before.has(key))add.add(key);
                else if(Objects.equals(before.get(key),after.get(key)))same++;
                else replace.add(key);
            }
            for(Iterator<String> it=before.keys();it.hasNext();){
                String key=it.next();
                if(!after.has(key)&&(desk?desktopKey(key):key.matches(Sequences.KEY)))remove.add(key);
            }
            changes(out,"Добавить",add);
            changes(out,"Заменить",replace);
            changes(out,"Удалить",remove);
            out.append("\nБез изменений • ").append(same).append("\n\n");
        }
        if(out.length()==0)throw new IOException("Нет настроек для переноса");
        return out+"Отсутствующие параметры выбранных разделов будут сброшены. Активные сценарии возобновятся.";
    }
    private static void changes(StringBuilder out,String label,SortedSet<String> keys){
        out.append("\n").append(label).append(" • ").append(keys.size());
        if(!keys.isEmpty())out.append("\n").append(String.join(", ",keys));
    }
    static byte[] crypt(boolean save,byte[] input,char[] pass)throws GeneralSecurityException{
        byte[] header=new byte[32];
        if(save){
            if(input.length>LIMIT-48)throw new GeneralSecurityException();
            new SecureRandom().nextBytes(header);
            header[0]='A';header[1]='T';header[2]='L';header[3]=1;
        }else{
            if(input.length<48||input.length>LIMIT||input[0]!='A'||input[1]!='T'||input[2]!='L'||input[3]!=1)throw new GeneralSecurityException();
            System.arraycopy(input,0,header,0,32);
        }
        PBEKeySpec params=new PBEKeySpec(pass,Arrays.copyOfRange(header,4,20),600000,256);
        try{
            byte[] key=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(params).getEncoded();
            try{
                Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(save?Cipher.ENCRYPT_MODE:Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,header,20,12));
                cipher.updateAAD(header);
                if(!save)return cipher.doFinal(input,32,input.length-32);
                byte[] encrypted=cipher.doFinal(input),result=Arrays.copyOf(header,32+encrypted.length);
                System.arraycopy(encrypted,0,result,32,encrypted.length);return result;
            }finally{Arrays.fill(key,(byte)0);}
        }finally{params.clearPassword();}
    }
    static boolean ruleHistory(String k){return k.matches("(?:exclude|versions)[.][0-9]{1,2}");}
    static boolean desktopKey(String key){
        return RuleJob.allowed(key)||key.matches("layout[.](active|lock|[012])");
    }
    static JSONObject exportData(Context c,boolean home,boolean rules)throws Exception{
        JSONObject root=new JSONObject();
        for(String name:new String[]{HOME,RULES}){
            if(!(name.equals(HOME)?home:rules))continue;
            JSONObject data=new JSONObject();
            for(Map.Entry<String,?> entry:c.getSharedPreferences(name,0).getAll().entrySet()){
                String k=entry.getKey();
                if(name.equals(HOME)?desktopKey(k):k.matches(Sequences.KEY))data.put(k,entry.getValue());
            }
            root.put(name,data);
        }
        return root;
    }
    static boolean hasVisibleSection(JSONObject data){
        for(Section s:Section.values())if(!Boolean.TRUE.equals(data.opt("hide."+s.name())))return true;
        return false;
    }
    static boolean valid(String key,Object value,boolean home){
        if(!home){
            return Sequences.valid(key,value);
        }
        if(key.equals("layout.lock"))return value instanceof Boolean;
        if(key.equals("layout.active"))return value instanceof Integer&&(Integer)value>=0&&(Integer)value<3;
        if(key.matches("layout[.][012]")){
            if(!(value instanceof String)||value.toString().length()>24000)return false;
            try{
                JSONObject o=new JSONObject(value.toString());
                for(Iterator<String> it=o.keys();it.hasNext();){
                    String k=it.next();
                    if(!RuleJob.allowed(k)||!valid(k,o.get(k),true))return false;
                }
                return hasVisibleSection(o);
            }catch(Exception bad){return false;}
        }
        if(!RuleJob.allowed(key))return false;
        if(key.equals("theme"))return Arrays.asList("Светлая","Тёмная","AMOLED","Системная","Сумерки").contains(value);
        if(key.equals("order")){
            if(!(value instanceof String)||value.toString().length()>1024)return false;
            if(value.equals(""))return true;
            Set<Section> seen=new HashSet<>();
            for(String name:value.toString().split(",",-1))try{if(!seen.add(Section.valueOf(name)))return false;}catch(IllegalArgumentException ex){return false;}
            return true;
        }
        if(key.contains(".")){
            try{Section.valueOf(key.substring(key.indexOf('.')+1));}catch(IllegalArgumentException ex){return false;}
            if(key.startsWith("pin.")||key.startsWith("hide."))return value instanceof Boolean;
        }
        if(key.startsWith("folder.")){
            if(!(value instanceof String))return false;
            String folder=(String)value;
            return !folder.isEmpty()&&folder.length()<=32&&folder.equals(folder.trim())&&
                folder.chars().noneMatch(Character::isISOControl);
        }
        if(key.equals("accentSeed")||key.startsWith("color."))return value instanceof Integer&&((Integer)value>>>24)==255;
        return value instanceof Integer&&(Integer)value>=0&&(Integer)value<=(key.equals("columns")?6:key.equals("accent")?5:key.equals("motion")?2:3);
    }
    private static void validateRules(JSONObject group)throws IOException{
        for(int slot=0;slot<Sequences.MAX;slot++){
            if(group.has("rule"+slot)&&group.has("draft"+slot))
                throw new IOException("У сценария одновременно заданы активная версия и черновик");
            if(group.has("room"+slot)){
                int id=group.optInt("rule"+slot,group.optInt("draft"+slot,-1));
                if(id<0||id/100%10!=3||id%100!=Section.LIGHT.ordinal())throw new IOException("Недопустимая привязка комнаты");
            }
            if(!group.has("extra"+slot)&&!group.has("any"+slot))continue;
            int code=group.optInt("rule"+slot,group.optInt("draft"+slot,-1));
            if(code<0||!RuleFile.validGroup(code,group.optString("extra"+slot,""),group.optBoolean("any"+slot,false)))
                throw new IOException("Неверная группа условий сценария");
        }
    }
    // Identical key lists can hide a changed value. Compare only the selected,
    // restorable fields, regardless of JSON order or unrelated background logs.
    static synchronized void applyIfUnchanged(Context c,JSONObject before,JSONObject source,boolean home,boolean rules)throws Exception{
        JSONObject current=exportData(c,home,rules);
        for(String group:new String[]{HOME,RULES}){
            if(!current.has(group)||!source.has(group))continue;
            JSONObject previous=before.getJSONObject(group),now=current.getJSONObject(group);
            boolean same=previous.length()==now.length();
            for(Iterator<String> it=previous.keys();same&&it.hasNext();){
                String key=it.next();
                same=Objects.equals(previous.get(key),now.opt(key));
            }
            if(!same)throw new IOException("Настройки изменились. Проверьте копию заново.");
        }
        apply(c,source,home,rules);
    }
    static synchronized void apply(Context c,JSONObject root,boolean home,boolean rules)throws Exception{
        List<SharedPreferences.Editor> edits=new ArrayList<>(),undo=new ArrayList<>();
        for(String name:new String[]{HOME,RULES}){
            boolean desktop=HOME.equals(name);
            if(!(desktop?home:rules)||!root.has(name))continue;
            SharedPreferences db=c.getSharedPreferences(name,0);
            SharedPreferences.Editor edit=db.edit();if(desktop)LayoutProfiles.clear(edit);JSONObject group=root.getJSONObject(name);
            if(desktop){
                if(!hasVisibleSection(group))throw new IOException("В профиле скрыты все разделы");
            }else validateRules(group);
            for(String key:db.getAll().keySet())if(desktop?desktopKey(key):key.matches(Sequences.KEY)||ruleHistory(key))edit.remove(key);
            for(Iterator<String> it=group.keys();it.hasNext();){
                String k=it.next();Object v=group.get(k);
                if(!valid(k,v,desktop))throw new IOException("Некорректные настройки");
                if(v instanceof Integer)edit.putInt(k,(Integer)v);
                else if(v instanceof Boolean)edit.putBoolean(k,(Boolean)v);
                else edit.putString(k,(String)v);
            }
            SharedPreferences.Editor restore=db.edit();
            for(Iterator<String> it=group.keys();it.hasNext();)restore.remove(it.next());
            for(Map.Entry<String,?> old:db.getAll().entrySet()){
                String k=old.getKey();Object v=old.getValue();
                if(!(desktop?desktopKey(k)||k.equals("layout.undo")||k.startsWith("layout.history."):k.matches(Sequences.KEY)||ruleHistory(k)))continue;
                if(v instanceof Integer)restore.putInt(k,(Integer)v);
                else if(v instanceof Boolean)restore.putBoolean(k,(Boolean)v);
                else if(v instanceof String)restore.putString(k,(String)v);
                else if(v instanceof Set<?>)restore.putStringSet(k,db.getStringSet(k,null));
            }
            edits.add(edit);undo.add(restore);
        }
        if(edits.isEmpty())throw new IOException("Выбранных разделов в файле нет");
        for(int i=0;i<edits.size();i++)if(!edits.get(i).commit()){
            boolean ok=true;
            for(int j=i;j>=0;j--)ok&=undo.get(j).commit();
            throw new IOException(ok?"Ошибка записи. Изменения отменены":"Ошибка диска. Проверьте настройки");
        }
        if(rules&&root.has(RULES)){
            SharedPreferences.Editor runtime=c.getSharedPreferences(RULES,0).edit();
            for(int slot=0;slot<Sequences.MAX;slot++)RuleJob.clearState(runtime,slot);
            runtime.apply();
            RuleJob.recover(c);
        }
    }
}
