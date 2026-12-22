package ru.unity;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static ru.unity.UnityFile.*;

/** Portable names for a review archive. No project is opened or executed. */
final class ProjectLayout {
    private final Set<String> paths=new HashSet<>();
    private final StringBuilder index=new StringBuilder("\ufeffСтатус\tВходной документ\tРезультат\tКонтрольная сумма\tТела методов\n");
    private static String component(String name){
        String s=name.replaceAll("[^\\p{L}\\p{N} ._-]","_").trim().replaceAll("^\\.+|[. ]+$","");
        if(s.length()>64)s=s.substring(0,64).replaceAll("[. ]+$","");
        if(s.isEmpty()||s.matches("(?i)(con|prn|aux|nul|com[1-9]|lpt[1-9])(\\..*)?"))s="_"+s;
        return s;
    }
    static String folder(String relative,boolean embedded){
        String[] parts=relative.replace('\\','/').split("/",-1);
        int start=-1;
        for(int i=0;i<parts.length-1;i++)
            if(parts[i].equalsIgnoreCase("Assets")||parts[i].equalsIgnoreCase("Packages")){start=i;break;}
        // Never include build machine absolute paths from a PDB.
        if(start==-1&&embedded)return "Sources/Embedded/";
        StringBuilder path=new StringBuilder(embedded?"Sources/Embedded/":"Sources/Local/");
        for(int i=Math.max(start,0);i<parts.length-1;i++){
            String part=parts[i];
            if(part.equals(".")||part.equals("..")||part.isEmpty()||i>32||path.length()>300)
                return embedded?"Sources/Embedded/Other/":"Sources/Local/Other/";
            path.append(component(part)).append('/');
        }
        return path.toString();
    }
    String unique(String directory,String stem,String ext){
        String prefix=directory+component(stem),trial=prefix+ext;
        int next=paths.size();
        while(!paths.add(trial.toLowerCase(Locale.ROOT)))trial=prefix+"_"+(++next)+ext;
        return trial;
    }
    String path(String area,String name,String stem,String ext,int id){
        if(area.equals("files")||area.equals("embedded"))return unique(folder(name,area.equals("embedded")),stem,ext);
        if(area.equals("il2cpp"))return unique("Analysis/IL2CPP/"+id+"/",stem,ext);
        return unique(area.equals("ilspy")?"Analysis/ILSpy/":"Analysis/Basic/",stem,ext);
    }
    String declaration(int id,Il2CppIndex.Part part){
        String ns=part.namespace.isEmpty()?"Global":component(part.namespace);
        return unique("Analysis/IL2CPP/"+id+"/Types/"+ns+"/",part.type,".cs.txt");
    }
    static String cell(String v){
        String text=v.replaceAll("[\\p{Cntrl}\\p{Cf}\\p{Zl}\\p{Zp}]"," ").trim();
        return !text.isEmpty()&&"=+-@".indexOf(text.charAt(0))>=0?"'"+text:text;
    }
    void record(String status,String origin,String dest,String sum)throws IOException{
        need(index.length()<6*MB,"Слишком большой отчёт проекта");
        String bodies=!dest.endsWith(".cs")?"Не применимо":status.contains("Каркас")||status.contains("Схема")?"Заглушки без логики":
            status.contains("ARM64")?"Оценки, не оригинал":status.contains("Декомпиляция")?"Реконструкция, возможны заглушки":
            status.contains("PDB")||status.contains("Копия")||status.contains("Оригинал")?"По содержимому исходного документа":"Сгенерировано или не определено";
        index.append(cell(status)).append('\t').append(cell(origin)).append('\t').append(cell(dest)).append('\t').append(cell(sum)).append('\t').append(bodies).append('\n');
    }
    byte[] bytes(){return index.toString().getBytes(StandardCharsets.UTF_8);}
    static String status(String area){
        switch(area){
            case "files":return "Копия файла";
            case "embedded":return "Вложение PDB проверено";
            case "ilspy":return "Декомпиляция ILSpy";
            case "il2cpp":return "Схема IL2CPP";
            default:return "Базовая декомпиляция";
        }
    }
}
