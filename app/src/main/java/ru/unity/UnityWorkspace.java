package ru.unity;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import static ru.unity.UnityFile.*;

/** Restore original files only. Guessed code never enters the Unity import path. */
final class UnityWorkspace {
    interface Writer {void write(String name,byte[] bytes)throws IOException;}
    final CSharpStructure structure=new CSharpStructure();
    private final ProjectLayout layout;
    private final Writer writer;
    private final Map<String,String> byPath=new HashMap<>(),owners=new HashMap<>();
    private final Set<String> duplicate=new HashSet<>(),sources=new HashSet<>(),dirs=new HashSet<>();
    private final Map<String,Set<String>> references=new LinkedHashMap<>();
    private final Set<String> unscanned=new LinkedHashSet<>();
    private static final Pattern GUID=Pattern.compile("\\bguid:[ \\t]*([0-9a-fA-F]{32})\\b");
    private static final Pattern SELF=Pattern.compile("(?m)^guid:[ \\t]*([0-9a-fA-F]{32})[ \\t]*\\r?$");
    private static final Pattern ASSET=Pattern.compile(".*\\.(?:unity|prefab|asset|meta|anim|controller|overridecontroller|mat|mask|mixer|playable|physicmaterial|physicsmaterial2d|rendertexture|spriteatlas|lighting|terrainlayer|asmdef|asmref|shader|shadergraph|shadersubgraph|cginc|hlsl|compute|uss|uxml|inputactions|json|xml|yaml|yml|txt|csv|bytes|png|jpg|jpeg|tga|tif|tiff|psd|exr|hdr|bmp|svg|wav|ogg|mp3|aiff|flac|fbx|obj|mtl|dae|ttf|otf|mp4|webm|gltf|glb|resS|resource)$",Pattern.CASE_INSENSITIVE);
    private static final Pattern YAML=Pattern.compile(".*\\.(?:unity|prefab|asset|meta|anim|controller|overridecontroller|mat|mask|mixer|playable|spriteatlas|lighting|terrainlayer)$",Pattern.CASE_INSENSITIVE);
    int files,scenes,conflicts,links,missing,skipped,recovered,issues;
    private int linkCount,linkBudget=4*MB;
    boolean version,packages;
    UnityWorkspace(ProjectLayout layout,Writer writer){this.layout=layout;this.writer=writer;}
    static String relative(String raw){
        String[] s=raw.replace('\\','/').split("/",-1);
        int start=-1;
        for(int i=0;i<s.length-1;i++){
            if(s[i].equals("Assets")||s[i].equals("Packages")||s[i].equals("ProjectSettings")){start=i;break;}
            if(s[i].equals("Library")||s[i].equals("Temp")||s[i].equals("obj")||s[i].equals(".."))return null;
        }
        if(start<0)return null;
        StringBuilder path=new StringBuilder();
        for(int i=start;i<s.length;i++){
            String a=s[i];
            if(a.isEmpty()||a.startsWith(".")||a.endsWith(".")||!a.equals(a.trim())||
               a.getBytes(StandardCharsets.UTF_8).length>240||a.matches("(?i)(con|prn|aux|nul|com[1-9]|lpt[1-9])(\\..*)?")||
               a.matches(".*[\\p{Cntrl}\\p{Cf}:*?\"<>|].*")||a.contains("\n")||a.contains("\r"))return null;
            if(i!=start)path.append('/');
            path.append(a);
        }
        return path.length()<=480?path.toString():null;
    }
    static boolean accepts(String path){
        String name=relative(path);
        return name!=null&&ASSET.matcher(name).matches();
    }
    boolean containsSource(String sha){return sources.contains(sha);}
    private void index(String path,byte[] bytes)throws IOException{
        if(!YAML.matcher(path).matches())return;
        if(bytes.length>4*MB||bytes.length==0||bytes[0]==0){unscanned.add(path);return;}
        String text=new String(bytes,StandardCharsets.UTF_8);
        if(text.indexOf(0)>=0||text.indexOf('\ufffd')>=0){unscanned.add(path);return;}
        if(text.startsWith("\ufeff"))text=text.substring(1);
        String own=null;
        if(path.endsWith(".meta")){
            Matcher id=SELF.matcher(text);
            if(id.find()){
                own=id.group(1).toLowerCase(Locale.ROOT);
                if(owners.put(own,path.substring(0,path.length()-5))!=null)duplicate.add(own);
            }else unscanned.add(path);
        }
        Set<String> used=new LinkedHashSet<>();
        Matcher find=GUID.matcher(text);
        while(find.find()){
            String guid=find.group(1).toLowerCase(Locale.ROOT);
            if(guid.equals(own)||!used.add(guid))continue;
            need(++linkCount<=40000&&(linkBudget-=path.length()+96)>=0,"Слишком много связей Unity");
        }
        if(!used.isEmpty())references.put(path,used);
    }
    void copy(String relative,byte[] data,String sha,String status)throws IOException{
        if(relative==null)return;
        String key=relative.toLowerCase(Locale.ROOT),old=byPath.get(key);
        boolean conflict=old!=null||dirs.contains(key);
        for(int i=key.indexOf('/');i>0;i=key.indexOf('/',i+1))
            if(byPath.containsKey(key.substring(0,i)))conflict=true;
        if(sha.equals(old))return;
        if(conflict){
            String path="Conflicts/"+(++conflicts)+"/"+relative;
            writer.write(path,data);
            layout.record("Конфликт пути",relative,path,"SHA-256 "+sha);return;
        }
        String dest="UnityProject/"+relative;
        writer.write(dest,data);files++;
        layout.record(status,relative,dest,"SHA-256 "+sha);
        byPath.put(key,sha);
        for(int i=key.indexOf('/');i>0;i=key.indexOf('/',i+1))dirs.add(key.substring(0,i));
        if(key.endsWith(".cs")){sources.add(sha);recovered++;}
        if(key.endsWith(".unity"))scenes++;
        if(relative.equals("ProjectSettings/ProjectVersion.txt"))version=true;
        if(relative.equals("Packages/manifest.json"))packages=true;
        index(relative,data);
        structure.unity(relative,data);
    }
    void finish()throws IOException{
        StringBuilder report=new StringBuilder("\ufeffСтатус\tДокумент\tGUID\tНазначение\n");
        for(String src:unscanned)report.append("Не проверен\t").append(cell(src)).append("\t\t\n");
        for(String id:duplicate)report.append("Повтор GUID\t\t").append(id).append("\t\n");
        for(Map.Entry<String,Set<String>> entry:references.entrySet()){
            check();
            for(String id:entry.getValue()){
                String target=owners.get(id),status;
                if(id.matches("0000000000000000[0def]000000000000000"))status="Встроенный или пустой";
                else if(duplicate.contains(id)){status="Несколько .meta";missing++;}
                else if(target==null){status="Нет .meta";missing++;}
                else if(!byPath.containsKey(target.toLowerCase(Locale.ROOT))&&!dirs.contains(target.toLowerCase(Locale.ROOT))){
                    status="Нет файла";missing++;
                }else{status="Найден";links++;}
                report.append(status).append('\t').append(cell(entry.getKey())).append('\t').append(id)
                    .append('\t').append(target==null?"":cell(target)).append('\n');
                need(report.length()<=6*MB,"Слишком большой отчёт связей");
            }
        }
        skipped=unscanned.size();issues=duplicate.size();
        if(structure.available())writer.write("STRUCTURE.tsv",structure.report(owners,duplicate));
        writer.write("LINKS.tsv",report.toString().getBytes(StandardCharsets.UTF_8));
    }
    private static String cell(String s){return s.replaceAll("[\\p{Cntrl}\\p{Cf}\\p{Zl}\\p{Zp}]","_");}
    String summary(){
        return structure.summary()+"UnityProject — сохранённые оригиналы. Файлов "+files+", исходников "+recovered+", сцен "+scenes+
            ".\nProjectVersion.txt "+(version?"найден":"отсутствует")+", Packages/manifest.json "+(packages?"найден":"отсутствует")+
            ".\nLINKS.tsv — ссылки GUID в текстовых файлах. Найдено "+links+", без однозначной цели "+missing+
            ", повторов GUID "+issues+", не проверено документов "+skipped+".\nКонфликтов путей "+conflicts+
            ". Разные копии помещены в Conflicts. Непроверенные зависимости и скрипты изучите до открытия Unity.\n";
    }
}
