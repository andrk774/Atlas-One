package ru.reliz;
import java.util.Locale;

/** Filename hint only. No automatic download or installation. */
public final class AbiChoice {
    private AbiChoice(){}
    public static int rank(String name,String[] supported){
        String s=name.toLowerCase(Locale.ROOT).replace('_','-');
        if(!s.endsWith(".apk"))return 100;
        if(s.matches(".*\\b(universal|all|noarch)\\b.*"))return 10;
        String arch=s.matches(".*\\b(arm64(-v8a)?|aarch64)\\b.*")?"arm64-v8a":
            s.matches(".*\\b(x86-64|amd64|x64)\\b.*")?"x86_64":
            s.matches(".*\\b(armeabi-v7a|armv7a?|arm32)\\b.*")?"armeabi-v7a":
            s.matches(".*\\bx86\\b.*")?"x86":null;
        if(arch==null)return 20;
        for(int i=0;i<supported.length;i++)if(arch.equals(supported[i]))return i;
        return 30;
    }
}
