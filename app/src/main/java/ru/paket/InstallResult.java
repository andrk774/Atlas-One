package ru.paket;
import android.content.*;
import android.content.pm.PackageInstaller;
import android.widget.Toast;
import java.util.Date;
public class InstallResult extends BroadcastReceiver {
    static synchronized void log(Context c,String msg){
        SharedPreferences prefs=c.getSharedPreferences("journal",0);
        String text=new Date()+" • "+msg+"\n"+prefs.getString("log","");
        prefs.edit().putString("log",text.substring(0,Math.min(32000,text.length()))).apply();
    }
    static String tag(int id){return id<0?"":"Сеанс №"+id+" · ";}
    static String explain(int code){
        switch(code){
            case 0:return "Установлено";
            case 2:return "Установка заблокирована политикой устройства";
            case 3:return "Установка отменена";
            case 4:return "Неверный APK. Проверьте целостность и выбор модулей";
            case 5:return "Конфликт с установленным приложением. Сверьте версию и подпись";
            case 6:return "Недостаточно места. Освободите память";
            case 7:return "Несовместимо. Проверьте Android, процессор и комплект";
            case 8:return "Время ожидания истекло. Повторите установку";
            default:return "Сбой установки Android • "+code;
        }
    }
    public void onReceive(Context c,Intent i){
        int status=i.getIntExtra(PackageInstaller.EXTRA_STATUS,-999);
        String prefix=tag(i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID,-1));
        if(status==PackageInstaller.STATUS_PENDING_USER_ACTION){
            Intent confirm=androidx.core.content.IntentCompat.getParcelableExtra(i,Intent.EXTRA_INTENT,Intent.class);
            if(confirm!=null)try{c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));log(c,prefix+"Ожидаем подтверждения Android");return;}catch(Exception ignored){}
        }
        boolean promptFailed=status==PackageInstaller.STATUS_PENDING_USER_ACTION;
        if(promptFailed||status==PackageInstaller.STATUS_FAILURE_ABORTED){
            int id=i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID,-1);
            if(id>=0)try{
                PackageInstaller pi=c.getPackageManager().getPackageInstaller();
                PackageInstaller.SessionInfo info=pi.getSessionInfo(id);
                if(info!=null&&c.getPackageName().equals(info.getInstallerPackageName()))pi.abandonSession(id);
            }catch(RuntimeException ignored){ /* Android may have removed the session already. */ }
        }
        String msg=promptFailed?"Не удалось открыть подтверждение Android. Повторите установку.":explain(status);log(c,prefix+msg);Toast.makeText(c,msg,Toast.LENGTH_LONG).show();
    }
}
