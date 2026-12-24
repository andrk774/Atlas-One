package ru.atlas.one;

import android.app.*;
import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import android.view.WindowManager;
import android.widget.*;
import java.security.KeyStore;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;
import ru.tools.*;

final class Vault {
    final Hub h;
    static final String ALIAS="atlas_password_v1";
    Vault(Hub h){this.h=h;}
    void unlock(){
        KeyguardManager k=h.getSystemService(KeyguardManager.class);
        if(!k.isDeviceSecure()){h.message("Установите PIN или пароль блокировки экрана");return;}
        if(android.os.Build.VERSION.SDK_INT>=30){
            android.os.CancellationSignal pending=new android.os.CancellationSignal();
            request=pending;
            try{
                new android.hardware.biometrics.BiometricPrompt.Builder(h)
                    .setTitle("Доступ к локальным паролям")
                    .setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                    .build().authenticate(pending,h.getMainExecutor(),new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback(){
                        @Override public void onAuthenticationSucceeded(android.hardware.biometrics.BiometricPrompt.AuthenticationResult result){
                            if(pending==request&&!h.isFinishing()&&!h.isDestroyed()){request=null;list();}
                        }
                        @Override public void onAuthenticationError(int code,CharSequence message){
                            if(pending==request){request=null;h.message(message.toString());}
                        }
                    });
            }catch(RuntimeException error){request=null;h.message("Подтверждение владельца недоступно");}
            return;
        }
        legacyUnlock(k);
    }
    private android.os.CancellationSignal request;
    @SuppressWarnings("deprecation") // Android 8–10 credential prompt.
    private void legacyUnlock(KeyguardManager k){
        Intent intent=k.createConfirmDeviceCredentialIntent("Атлас One","Доступ к локальным паролям");
        if(intent!=null)h.startActivityForResult(intent,95);else h.message("Подтверждение владельца недоступно");
    }
    SharedPreferences prefs(){return h.getSharedPreferences(ALIAS,0);}
    private SecretKey key(boolean create)throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias(ALIAS)){
            if(!create)throw new Hub.UserError("Ключ этой записи недоступен");
            KeyGenerator g=KeyGenerator.getInstance("AES","AndroidKeyStore");
            KeyGenParameterSpec.Builder spec=new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes("GCM").setEncryptionPaddings("NoPadding").setKeySize(256).setUserAuthenticationRequired(true);
            if(android.os.Build.VERSION.SDK_INT>=30)spec.setUserAuthenticationParameters(90,KeyProperties.AUTH_DEVICE_CREDENTIAL);
            else legacyUnlockWindow(spec);
            g.init(spec.build());return g.generateKey();
        }
        return (SecretKey)ks.getKey(ALIAS,null);
    }
    String save(String id,String name,String login,String secret)throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key(true));c.updateAAD(id.getBytes("UTF-8"));
        byte[] enc=c.doFinal(new JSONObject().put("name",name).put("login",login).put("value",secret).toString().getBytes("UTF-8"));
        String value=Base64.encodeToString(c.getIV(),2)+"."+Base64.encodeToString(enc,2);
        if(!prefs().edit().putString(id,value).commit())throw new Hub.UserError("Не удалось сохранить запись");
        return id;
    }
    JSONObject read(String id)throws Exception{
        String[] parts=prefs().getString(id,"").split("[.]");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,Base64.decode(parts[0],2)));
        c.updateAAD(id.getBytes("UTF-8"));
        return new JSONObject(new String(c.doFinal(Base64.decode(parts[1],2)),"UTF-8"));
    }
    private AlertDialog active;
    private final android.os.Handler timer=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable lock=this::hide;
    private void show(AlertDialog d){
        if(h.isFinishing()||h.isDestroyed()||!h.getWindow().getDecorView().isShown())return;
        active=d;d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        d.setOnDismissListener(closed->{
            if(active==d){active=null;timer.removeCallbacks(lock);}
        });
        d.show();timer.removeCallbacks(lock);timer.postDelayed(lock,60000);
    }
    private long generation;
    void hide(){timer.removeCallbacks(lock);generation++;if(request!=null){android.os.CancellationSignal old=request;request=null;old.cancel();}if(active!=null)active.dismiss();active=null;}
    void list(){
        long ticket=++generation;
        h.run(()->{
            Map<String,String> titles=new LinkedHashMap<>();
            for(String id:prefs().getAll().keySet())titles.put(id,read(id).getString("name"));
            return titles;
        },items->{
            if(ticket!=generation)return;

            List<String> ids=new ArrayList<>(items.keySet());List<String> names=new ArrayList<>(items.values());names.add(0,"＋ Добавить запись");
            show(new FieldDialog(h).setTitle("Локальные пароли").setItems(names.toArray(new String[0]),(d,i)->{
                if(i==0)edit(UUID.randomUUID().toString(),new JSONObject());
                else{String id=ids.get(i-1);h.run(()->read(id),v->{if(ticket==generation)edit(id,v);});}
            }).setNegativeButton("Заблокировать",(d,i)->hide()).create());
        });
    }
    private void edit(String id,JSONObject data){
        LinearLayout box=Fields.body(h);
        EditText name=h.entry(box,"Название","Сервис",false),user=h.entry(box,"Логин","Пользователь",false),password=h.entry(box,"Пароль","Секрет",true);
        box.setSaveFromParentEnabled(false);
        box.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        name.setSaveEnabled(false);user.setSaveEnabled(false);password.setSaveEnabled(false);
        name.setText(data.optString("name"));user.setText(data.optString("login"));password.setText(data.optString("value"));
        CheckBox visible=new CheckBox(Fields.light(h));visible.setText("Показать пароль");
        visible.setOnCheckedChangeListener((v,on)->password.setTransformationMethod(on?null:android.text.method.PasswordTransformationMethod.getInstance()));
        box.addView(visible);box.addView(Fields.note(h,"Только на этом устройстве. При удалении приложения или сбросе защиты записи могут быть утрачены."));
        AlertDialog.Builder b=new FieldDialog(h).setTitle("Запись").setView(box).setPositiveButton("Сохранить",(d,k)->{
            String n=name.getText().toString().trim(),u=user.getText().toString(),s=password.getText().toString();
            if(n.isEmpty()||s.isEmpty()){h.message("Укажите название и пароль");return;}
            h.run(()->save(id,n,u,s),v->h.message("Запись зашифрована"));
        }).setNegativeButton("Отмена",null);
        if(data.has("name"))b.setNeutralButton("Удалить",(d,k)->show(new FieldDialog(h).setTitle("Удалить запись?").setPositiveButton("Удалить",(x,i)->prefs().edit().remove(id).apply()).setNegativeButton("Отмена",null).create()));
        AlertDialog form=b.create();
        box.addOnAttachStateChangeListener(new android.view.View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(android.view.View view){}
            public void onViewDetachedFromWindow(android.view.View view){
                visible.setChecked(false);
                password.getText().clear();user.getText().clear();name.getText().clear();
            }
        });
        show(form);
    }

    @SuppressWarnings("deprecation") // Only available API for duration-limited keys below 30.
    private static void legacyUnlockWindow(KeyGenParameterSpec.Builder spec){
        spec.setUserAuthenticationValidityDurationSeconds(90);
    }
}
