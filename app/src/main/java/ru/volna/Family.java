package ru.volna;

import android.app.*;
import android.widget.*;
import android.text.*;
import android.util.Base64;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.security.*;

final class Family {
    static byte[] hash(String digits,byte[] salt)throws Exception{
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(new PBEKeySpec(digits.toCharArray(),salt,60000,256)).getEncoded();
    }
    static void prompt(Home h){
        boolean locked=h.kids();
        if(!locked&&h.stars.isEmpty()){h.hint("Сначала добавьте разрешённые каналы или файлы в избранное");return;}
        EditText input=new EditText(h);ru.tools.Fields.label(input,"PIN");input.setHint("4–6 цифр");
        input.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        AlertDialog d=new ru.tools.FieldDialog(h).setTitle(locked?"Выход из детского режима":"Детский режим")
            .setMessage(locked?"Введите PIN":"Будет доступно только избранное. Проверьте его состав и задайте PIN из 4–6 цифр.")
            .setView(input).setPositiveButton(locked?"Выйти":"Включить",null).setNegativeButton("Отмена",null).show();
        d.getButton(-1).setOnClickListener(v->{
            String digits=input.getText().toString();
            if(!digits.matches("[0-9]{4,6}")){input.setError("Нужно 4–6 цифр");return;}
            if(h.prefs().getLong("retry",0)>System.currentTimeMillis()){input.setError("Повторите через 30 секунд");return;}
            try{
                if(locked){
                    String[] parts=h.prefs().getString("pin","").split(":");
                    if(!MessageDigest.isEqual(hash(digits,Base64.decode(parts[0],0)),Base64.decode(parts[1],0))){
                        int n=h.prefs().getInt("failed",0)+1;
                        h.prefs().edit().putInt("failed",n).putLong("retry",n%5==0?System.currentTimeMillis()+30000:0).apply();
                        input.setText("");input.setError("Неверный PIN");return;
                    }
                    h.prefs().edit().remove("pin").remove("failed").remove("retry").apply();
                }else{
                    byte[] salt=new byte[16];new SecureRandom().nextBytes(salt);
                    h.prefs().edit().putString("pin",Base64.encodeToString(salt,2)+":"+Base64.encodeToString(hash(digits,salt),2)).apply();
                }
                d.dismiss();h.recreate();
            }catch(Exception e){h.hint("Не удалось проверить PIN");}
        });
    }
}
