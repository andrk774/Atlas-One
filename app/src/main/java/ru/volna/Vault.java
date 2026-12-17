package ru.volna;

import android.app.*;
import android.content.*;
import android.hardware.biometrics.BiometricPrompt;
import android.os.*;
import android.util.Base64;
import android.widget.*;
import java.util.*;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.json.*;

final class Vault {
    static void open(Home h){unlock(h,null);}
    static void add(Home h,Playlist.Item x){unlock(h,x);}
    static void unlock(Home h,Playlist.Item add){
        EditText pin=new EditText(h);pin.setInputType(18);ru.tools.Fields.label(pin,"PIN");pin.setHint("6–12 цифр");
        boolean fresh=!h.prefs().contains("vault");
        new ru.tools.FieldDialog(h).setTitle(fresh?"Создать PIN":"Скрытая медиатека")
            .setMessage(fresh?"Шифруется список ссылок. Сами файлы остаются на устройстве. Восстановление PIN невозможно.":"Введите PIN медиатеки")
            .setView(pin).setPositiveButton("ОК",(d,i)->{
                String code=pin.getText().toString();
                if(!code.matches("[0-9]{6,12}")){h.hint("Введите 6–12 цифр");return;}
                new Thread(()->{
                    try{
                        String[] data=h.prefs().getString("vault","").split(":");
                        byte[] salt=new byte[16];
                        if(fresh)new SecureRandom().nextBytes(salt);else salt=Base64.decode(data[0],2);
                        SecretKeySpec key=new SecretKeySpec(Family.hash(code,salt),"AES");
                        JSONArray rows;
                        if(fresh)rows=new JSONArray();
                        else{
                            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
                            c.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,Base64.decode(data[1],2)));
                            rows=new JSONArray(new String(c.doFinal(Base64.decode(data[2],2)),"UTF-8"));
                        }
                        String prefix=Base64.encodeToString(salt,2);
                        h.runOnUiThread(()->{
                            if(h.isDestroyed()||h.kids())return;
                            Runnable next=()->display(h,rows,key,prefix,add);
                            if(h.flag("bio"))biometric(h,next);else next.run();
                        });
                    }catch(Exception ex){h.runOnUiThread(()->h.hint("Неверный PIN или список повреждён"));}
                }).start();
            }).setNegativeButton("Отмена",null).show();
    }
    static void biometric(Home h,Runnable next){
        if(Build.VERSION.SDK_INT<28){h.hint("Требуется Android 9 и биометрия");return;}
        new BiometricPrompt.Builder(h).setTitle("Подтвердите доступ").setNegativeButton("Отмена",h.getMainExecutor(),(d,i)->{}).build()
            .authenticate(new CancellationSignal(),h.getMainExecutor(),new BiometricPrompt.AuthenticationCallback(){
                public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r){if(!h.isDestroyed()&&!h.kids())next.run();}
                public void onAuthenticationError(int n,CharSequence s){h.hint(s.toString());}
            });
    }
    static void display(Home h,JSONArray rows,SecretKeySpec key,String prefix,Playlist.Item add){
        try{
            if(add!=null)rows.put(new JSONArray().put(add.title).put(add.url));
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key);
            h.prefs().edit().putString("vault",prefix+":"+Base64.encodeToString(c.getIV(),2)+":"+Base64.encodeToString(c.doFinal(rows.toString().getBytes("UTF-8")),2)).apply();
            String[] names=new String[rows.length()+2];names[0]="+ Добавить файл";names[1]=h.option("bio","Биометрия после PIN");
            for(int n=0;n<rows.length();n++)names[n+2]=rows.getJSONArray(n).getString(0);
            h.choose("Скрытая медиатека",names,i->{
                if(i==0)h.pick(7);
                else if(i==1){
                    if(h.flag("bio"))h.prefs().edit().putBoolean("bio",false).apply();
                    else biometric(h,()->{h.prefs().edit().putBoolean("bio",true).apply();h.hint("Биометрия включена");});
                }else h.choose(names[i],new String[]{"Открыть","Убрать из списка"},n->{
                    if(n==0)h.startActivity(new Intent(h,Player.class).putExtra("private",true).putExtra("url",rows.optJSONArray(i-2).optString(1)).putExtra("title",names[i]));
                    else{rows.remove(i-2);display(h,rows,key,prefix,null);}
                });
            });
        }catch(Exception e){h.hint("Не удалось сохранить медиатеку");}
    }
}
