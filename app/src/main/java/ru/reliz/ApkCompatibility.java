package ru.reliz;
import android.content.Context;
import android.content.pm.*;
import android.os.Build;
import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Inspect the downloaded file before making it available to the package installer. */
final class ApkCompatibility {
    static final class Checked {
        final String identity,report;
        final long version;
        Checked(String identity,long version,String report){this.identity=identity;this.version=version;this.report=report;}
        void verify(String pinned,long minimum)throws IOException{
            if(!pinned.isEmpty()&&!identity.equals(pinned))
                throw new IOException("Пакет или подпись отличаются от подтверждённых для этого источника. Проверьте правило подписки.");
            if(!pinned.isEmpty()&&version<minimum)throw new IOException("Код версии ниже уже подтверждённого • "+minimum);
        }
    }
    static String validate(File apk,Context context)throws Exception{return inspect(apk,context).report;}
    static Checked inspect(File apk,Context context)throws Exception{
        PackageManager pm=context.getPackageManager();
        int flags=ru.paket.Main.flags();
        PackageInfo info=pm.getPackageArchiveInfo(apk.getPath(),flags);
        if(info==null||info.applicationInfo==null||info.packageName==null||info.packageName.isEmpty())
            throw new IOException("Не удалось разобрать манифест APK");
        Set<String> abi=new TreeSet<>();
        try(ZipFile zip=new ZipFile(apk)){
            Enumeration<? extends ZipEntry> files=zip.entries();
            while(files.hasMoreElements()){
                String path=files.nextElement().getName();
                if(path.matches("lib/[^/]+/[^/]+\\.so"))abi.add(path.split("/")[1]);
            }
            compatible(abi,Arrays.asList(Build.SUPPORTED_ABIS),info.applicationInfo.minSdkVersion,Build.VERSION.SDK_INT);
        }
        Set<String> signed=ru.paket.Main.signers(info);
        if(signed.isEmpty())throw new IOException("Не удалось проверить подпись APK");
        String reason="Установленная версия отсутствует или скрыта Android";
        try{
            PackageInfo installed=pm.getPackageInfo(info.packageName,flags);
            if(ru.paket.Main.version(installed)>ru.paket.Main.version(info))throw new IOException("Понижение версии запрещено. Установлен код "+ru.paket.Main.version(installed)+", выбран "+ru.paket.Main.version(info));
            if(!signed.equals(ru.paket.Main.signers(installed)))throw new IOException("Обновление заблокировано из-за несовпадения сертификата. Сверьте источник приложения.");
            reason="Сертификат совпадает с установленной версией";
        }catch(PackageManager.NameNotFoundException absent){/* Android may restrict package visibility. */}
        return new Checked(info.packageName+" "+new TreeSet<>(signed),ru.paket.Main.version(info),
            info.packageName+" • код "+ru.paket.Main.version(info)+"\nAndroid API "+Build.VERSION.SDK_INT+" • требуется "+info.applicationInfo.minSdkVersion+
            "\nУстройство • "+Arrays.toString(Build.SUPPORTED_ABIS)+"\nВ APK • "+(abi.isEmpty()?"нет нативных библиотек":abi)+
            "\n"+reason+"\nSHA-256 сертификата • "+signed);
    }
    static void compatible(Set<String> apk,List<String> device,int min,int sdk)throws IOException{
        if(min>sdk)throw new IOException("Требуется Android API "+min+", на устройстве API "+sdk);
        if(!apk.isEmpty()&&Collections.disjoint(apk,device))throw new IOException("Несовместимый процессор. В APK • "+apk+"\nУстройство поддерживает • "+device);
    }
}
