package ru.atlas;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import java.util.*;
import java.util.zip.*;
import java.io.*;
import org.json.*;
import okhttp3.*;

final class StudioProjects {
    static String unpack(InputStream stream,boolean repo)throws Exception{
        JSONObject files=new JSONObject();
        int count=0,total=0,skip=0;
        try(ZipInputStream z=new ZipInputStream(stream)){
            for(ZipEntry e;(e=z.getNextEntry())!=null;){
                if(++count>600)throw new IOException("В архиве более 600 записей");
                String name=e.getName();
                if(repo)name=name.substring(name.indexOf('/')+1);
                byte[] data=Studio.read(z,2097152);
                if((total+=data.length)>8388608)throw new IOException("Распакованные файлы больше 8 МиБ");
                if(e.isDirectory())continue;
                if(name.equals("gradlew")||name.startsWith("gradle/wrapper/")||name.startsWith(".git/")||
                   !name.matches("[\\p{L}\\p{N}_. /-]{1,150}")||name.startsWith("/")||name.contains("..")||name.contains("//")){
                    skip++;continue;
                }
                if(files.has(name))throw new IOException("Повтор имени в архиве");
                try{files.put(name,Studio.decode(data));}catch(IOException ex){skip++;}
            }
        }
        if(files.length()==0)throw new IOException("Нет доступных файлов UTF-8");
        return new JSONObject().put("files",files).put("skip",skip).toString();
    }
    static String repo(OkHttpClient http,String slug,String branch,boolean github)throws Exception{
        if(!slug.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")||slug.contains("..")||!branch.matches("[a-zA-Z0-9_.-]{1,90}")||branch.contains(".."))
            throw new IOException("Укажите владелец/проект и имя ветки без /");
        String url=github?"https://codeload.github.com/"+slug+"/zip/refs/heads/"+branch:
            "https://gitlab.com/api/v4/projects/"+slug.replace("/","%2F")+"/repository/archive.zip?sha="+branch;
        try(Response response=http.newCall(new Request.Builder().url(url).build()).execute()){
            if(!response.isSuccessful())throw new IOException("HTTP "+response.code()+" · проверьте ветку и доступ");
            return unpack(new ByteArrayInputStream(Studio.read(response.body().byteStream(),4194304)),true);
        }
    }
    static final String PERMISSION="com.termux.permission.RUN_COMMAND";
    static void send(Studio a,byte[] zip,boolean build){send(a,zip,build,null);}
    static String command(boolean build,boolean sketch){
        String prefix="set -e; for dep in unzip base64 mktemp; do command -v \"$dep\" >/dev/null || { echo \"Нет инструмента $dep в Termux\" >&2; exit 127; }; done; cd \"$HOME\"; dir=$(mktemp -d \"$HOME/atlas-XXXXXXXX\"); cd \"$dir\"; "+
            "printf '%s' \"$1\" | base64 -d > project.zip; unzip -q project.zip -d src; cd src; pwd; ";
        if(sketch)return prefix+"command -v arduino-cli >/dev/null || { echo 'Установите arduino-cli и ядро платы' >&2; exit 127; }; "+
            "mkdir -p \"$dir/build\"; arduino-cli compile --fqbn \"$2\" --build-path \"$dir/build\" --output-dir \"$dir/result\" \"$3\"; "+
            "printf 'Файлы сборки • %s/result\\n' \"$dir\"";
        if(!build)return prefix+"exec bash -i";
        return prefix+"test -s gradlew && test -s gradle/wrapper/gradle-wrapper.jar || { echo 'Нет Gradle Wrapper в проекте' >&2; exit 2; }; "+
            "command -v java >/dev/null || { echo 'Установите JDK 17 в Termux' >&2; exit 127; }; "+
            "java -version; sdk=\"${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}\"; "+
            "if [ ! -f local.properties ] && [ ! -r \"$sdk/platforms/android-35/android.jar\" ]; then echo 'Нужен Android SDK 35. Проверьте ANDROID_HOME' >&2; exit 2; fi; "+
            "if command -v aapt2 >/dev/null; then sh gradlew --no-daemon \"-Pandroid.aapt2FromMavenOverride=$(command -v aapt2)\" :app:assembleDebug; else sh gradlew --no-daemon :app:assembleDebug; fi; "+
            "apk=\"$PWD/app/build/outputs/apk/debug/app-debug.apk\"; test -s \"$apk\" || { echo 'APK не найден' >&2; exit 1; }; printf 'APK • %s\\n' \"$apk\"";
    }
    static void send(Studio a,byte[] zip,boolean build,String board){
        boolean sketch=board!=null;
        if(build&&BuildReply.busy(a)){a.emit("error","Уже есть запрос. Откройте «Результат сборки» и проверьте его состояние.");return;}
        if(zip.length>88000){a.emit("error","Для передачи в Termux нужен ZIP до 88 КБ. Используйте обычный экспорт.");return;}
        if(a.getPackageManager().getLaunchIntentForPackage("com.termux")==null){a.emit("error","Сначала установите и откройте Termux.");return;}
        new ru.tools.FieldDialog(a).setTitle(sketch?"Проверить скетч в Termux?":build?"Собрать debug APK в Termux?":"Передать проект в Termux?")
        .setMessage("Termux установлен. RUN_COMMAND • "+(a.checkSelfPermission(PERMISSION)==PackageManager.PERMISSION_GRANTED?"разрешено":"нужно разрешение")+".\nПроект будет скопирован в новую папку Termux. Нужны bash, unzip, base64 и разрешённая интеграция RUN_COMMAND. "+
            (sketch?"Сборка для "+board+". Нужны arduino-cli и ядро платы. Запускайте только проверенные проекты. Прошивка платы не выполняется.":build?"Gradle выполнит скрипты проекта. Запускайте только собственный проверенный код. Нужны JDK 17, Android SDK 35 и совместимый aapt2.":"Откроется терминал в папке проекта."))
        .setNegativeButton("Отмена",null).setPositiveButton("Продолжить",(d,i)->{
            if(a.checkSelfPermission(PERMISSION)!=PackageManager.PERMISSION_GRANTED){
                a.requestPermissions(new String[]{PERMISSION},511);return;
            }
            if(build&&BuildReply.busy(a)){a.emit("error","Сборка уже запрошена");return;}
            String script=command(build,sketch);
            String encoded=Base64.getEncoder().encodeToString(zip);
            String[] args=sketch?new String[]{"-c",script,"atlas",encoded,board,"Sketch/Sketch.ino"}:new String[]{"-c",script,"atlas",encoded};
            Intent task=new Intent("com.termux.RUN_COMMAND").setClassName("com.termux","com.termux.app.RunCommandService")
                .putExtra("com.termux.RUN_COMMAND_PATH","/data/data/com.termux/files/usr/bin/bash")
                .putExtra("com.termux.RUN_COMMAND_ARGUMENTS",args)
                .putExtra("com.termux.RUN_COMMAND_BACKGROUND",build);
            try{
                if(build)task.putExtra("com.termux.RUN_COMMAND_PENDING_INTENT",BuildReply.register(a,sketch?"Arduino • "+board:"Gradle • debug"));
                if(a.startService(task)==null)throw new IllegalStateException();
                a.emit("info",build?"Запрос передан. Статус доступен в меню «Сборка».":"Запрос передан Termux. Проверьте результат в его терминале.");
            }catch(Exception e){if(build)BuildReply.reset(a);a.emit("error","Не удалось запустить сервис Termux. Проверьте разрешения.");}
        }).show();
    }
}
