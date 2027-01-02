package ru.paket;

import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import java.security.MessageDigest;

/** Reports read only the APK chosen by the user. */
final class ApkReview {
    private static final Pattern ARG=Pattern.compile("%(?:(\\d{1,5})\\$)?([-#+ 0,(<]*)\\d*(?:\\.\\d+)?([tT]?[a-zA-Z%])");
    static List<String> args(String str){
        Matcher m=ARG.matcher(str);List<String> result=new ArrayList<>();
        int next=1,last=0;
        while(m.find()){
            String type=m.group(3);
            if(type.equals("n")||type.equals("%"))continue;
            last=m.group(1)!=null?Integer.parseInt(m.group(1)):m.group(2).contains("<")?last:next++;
            result.add(last+":"+type);
        }
        Collections.sort(result);return result;
    }
    static String pseudo(String s){
        StringBuilder result=new StringBuilder("⟦");result.append(s);
        for(int i=0;i<Math.ceil(s.codePointCount(0,s.length())*.3);i++)result.append('·');
        return result.append("⟧").toString();
    }
    static final String[] labels={"Код DEX","Библиотеки","Ресурсы","Прочее"};
    static long[][] components(File file)throws IOException{
        long[][] sums=new long[4][2];
        try(ZipFile zip=new ZipFile(file)){
            Enumeration<? extends ZipEntry> entries=zip.entries();
            while(entries.hasMoreElements()){
                ZipEntry e=entries.nextElement();String n=e.getName();
                int group=n.endsWith(".dex")?0:n.startsWith("lib/")?1:n.startsWith("res/")||n.startsWith("assets/")||n.equals("resources.arsc")?2:3;
                sums[group][0]=Math.addExact(sums[group][0],e.getCompressedSize());
                sums[group][1]=Math.addExact(sums[group][1],e.getSize());
            }
        }
        return sums;
    }
    static String growth(SortedMap<Long,long[][]> releases){
        StringBuilder text=new StringBuilder("Изменение размера разделов в ZIP, байты. Версии расположены по versionCode.");
        long[][] previous=null;long version=0;
        for(Map.Entry<Long,long[][]> release:releases.entrySet()){
            long[][] next=release.getValue();
            if(previous!=null){
                text.append("\n\n").append(version).append(" → ").append(release.getKey());
                long largest=0;String name="";
                for(int i=0;i<labels.length;i++){
                    long delta=next[i][0]-previous[i][0];
                    text.append("\n").append(labels[i]).append(" • ").append(delta>0?"+":"").append(delta);
                    if(delta>largest){largest=delta;name=labels[i];}
                }
                text.append(largest==0?"\nРоста нет":"\nНаибольший рост • "+name+" на "+largest+" Б");
            }
            version=release.getKey();previous=next;
        }
        return text.toString();
    }
    static String sizeReport(File file)throws IOException{
        long[][] sums=components(file);
        StringBuilder result=new StringBuilder("В архиве / после распаковки · байты\n");
        long packed=0,raw=0;
        for(int i=0;i<4;i++){
            result.append("\n").append(labels[i]).append("  ·  ").append(sums[i][0]).append(" / ").append(sums[i][1]);
            packed+=sums[i][0];raw+=sums[i][1];
        }
        return result+"\n\nДанные  ·  "+packed+" / "+raw+"\nСтруктура ZIP и подпись  ·  "+(file.length()-packed)+"\nФайл  ·  "+file.length();
    }
    static String locales(ApkIndex apk)throws IOException{
        ResourceStrings strings=new ResourceStrings(apk.bytes("resources.arsc",24*1048576));
        Map<String,Map<String,Boolean>> table=new TreeMap<>();
        for(String key:strings.slots.keySet()){
            int at=key.lastIndexOf("  ["),end=key.indexOf("]",at);
            if(at<0||end<0)continue;
            String lang=key.substring(at+3,end);
            table.computeIfAbsent(lang,k->new HashMap<>()).put(key.substring(0,at),!strings.text(key).trim().isEmpty());
        }
        Map<String,Boolean> base=table.get("default");
        if(base==null)return "Базовые строки недоступны";
        StringBuilder report=new StringBuilder("Читаемые простые строки  ·  "+base.size()+"\nДля каждого языка указано количество заполненных, пустых и отсутствующих строк.\n");
        for(Map.Entry<String,Map<String,Boolean>> lang:table.entrySet()){
            int hit=0,empty=0;
            for(String key:base.keySet()){
                Boolean value=lang.getValue().get(key);if(value==null)continue;
                if(value)hit++;else empty++;
            }
            report.append("\n").append(lang.getKey()).append("  ·  ").append(hit).append(" / ").append(empty).append(" / ").append(base.size()-hit-empty);
        }
        return report+"\n\nВ скомпилированном APK сведения о запрете перевода могут отсутствовать. Составные и стилизованные строки исключены.";
    }
    static String buildCard(File file)throws Exception{
        StringBuilder digest=new StringBuilder();
        for(byte b:ApkPart.digest(file))digest.append(String.format(Locale.ROOT,"%02x",b&255));
        return "Входной APK • SHA-256\n"+digest+"\n\nСреда Android API "+android.os.Build.VERSION.SDK_INT+
                "\nПриложение «Атлас One» 0.49.18-b32-preview\nРежим • локальная сборка копии\n"+
                "Janino 3.1.12 • Java 8 • dx 14.0.0_r21, DEX minSdk 23\n"+
                "smali 2.5.2 • JADX 1.4.7 • apksig 8.7.3\n"+
                "ZIP • сжатие 4, выравнивание библиотек 16384 Б\nПодпись копии • v2 и v3, minSdk 26\n\n"+LocalSigner.details();
    }
    static String partial(String code){
        return code.replace("/* JADX ERROR:", "/* Неполный разбор метода. Сверьте со Smali.\nJADX ERROR:")
            .replace("/* JADX WARNING:", "/* Предупреждение JADX. Сверьте со Smali.\nJADX WARNING:");
    }
}
