package ru.reliz;
import android.content.Context;
import android.content.pm.*;
import android.os.Build;
import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Inspect the downloaded file before making it available to the package installer. */
final class ApkCompatibility {
    static void validate(File apk,Context context)throws Exception{
        PackageManager pm=context.getPackageManager();
        int flags=ru.paket.Main.flags();
        PackageInfo info=pm.getPackageArchiveInfo(apk.getPath(),flags);
        if(info==null||info.applicationInfo==null||info.packageName==null||info.packageName.isEmpty())
            throw new IOException("Не удалось разобрать манифест APK");
        try(ZipFile zip=new ZipFile(apk)){
            Set<String> abi=new HashSet<>();
            Enumeration<? extends ZipEntry> files=zip.entries();
            while(files.hasMoreElements()){
                String path=files.nextElement().getName();
                if(path.matches("lib/[^/]+/[^/]+\\.so"))abi.add(path.split("/")[1]);
            }
            compatible(abi,Arrays.asList(Build.SUPPORTED_ABIS),info.applicationInfo.minSdkVersion,Build.VERSION.SDK_INT);
        }
        Set<String> signed=ru.paket.Main.signers(info);
        if(signed.isEmpty())throw new IOException("Не удалось проверить подпись APK");
        try{
            PackageInfo installed=pm.getPackageInfo(info.packageName,flags);
            if(ru.paket.Main.version(installed)>ru.paket.Main.version(info))throw new IOException("Уже установлена более новая версия");
            if(!signed.equals(ru.paket.Main.signers(installed)))throw new IOException("Сертификат отличается. Проверьте смену ключа у разработчика перед обновлением.");
        }catch(PackageManager.NameNotFoundException absent){/* Android may restrict package visibility. */}
    }
    static void compatible(Set<String> apk,List<String> device,int min,int sdk)throws IOException{
        if(min>sdk)throw new IOException("Требуется Android API "+min);
        if(!apk.isEmpty()&&Collections.disjoint(apk,device))throw new IOException("В APK нет библиотек для этого процессора · "+apk);
    }
}
