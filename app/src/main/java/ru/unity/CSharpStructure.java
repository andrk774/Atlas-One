package ru.unity;

import android.util.JsonReader;
import android.util.JsonToken;
import android.util.Xml;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import static ru.unity.UnityFile.*;

/** Resolve only literal references inside the selected files. Never invoke MSBuild,
 * import another document, or follow a path from an input file on disk. */
final class CSharpStructure {
    private static final int MAX_DESCRIPTOR=2*MB;
    private static final class Module {
        String name,reference;
        final List<String> dependencies=new ArrayList<>();
    }
    private static final class Edge {
        final String from,kind,to;
        Edge(String from,String kind,String to){this.from=from;this.kind=kind;this.to=to;}
    }
    private final Map<String,Module> modules=new LinkedHashMap<>();
    private final Map<String,String> directories=new HashMap<>(),names=new HashMap<>(),saved=new LinkedHashMap<>();
    private final Set<String> scripts=new LinkedHashSet<>(),local=new LinkedHashSet<>();
    private final Map<String,String> projects=new HashMap<>();
    private final List<Edge> edges=new ArrayList<>();
    private final StringBuilder rows=new StringBuilder("\ufeffДокумент\tСвязь\tУказано\tЦель в архиве\tСтатус\n");
    private int budget=4*MB;
    int definitions,descriptors,resolved,unresolved,estimated;
    boolean available(){return descriptors>0||!modules.isEmpty();}
    private static void unique(Map<String,String> map,String key,String path){
        map.merge(key,path,(a,b)->"");
    }
    void source(String name,String path){
        unique(saved,name,path);local.add(name);
    }
    private String take(String text)throws IOException{
        need(text!=null&&!text.isEmpty()&&text.length()<=1024&&(budget-=text.length()+64)>0,"Лимит ссылок проекта");
        return text;
    }
    private static String text(byte[] raw)throws IOException{
        need(raw.length<=MAX_DESCRIPTOR,"Размер описания превышает 2 МиБ");
        boolean wide=raw.length>=2&&((raw[0]&255)==254&&(raw[1]&255)==255||(raw[0]&255)==255&&(raw[1]&255)==254);
        String text=new String(raw,wide?StandardCharsets.UTF_16:StandardCharsets.UTF_8);
        need(text.indexOf(0)<0&&text.indexOf('\ufffd')<0,"Неизвестная кодировка");
        return text.startsWith("\ufeff")?text.substring(1):text;
    }
    private static String string(JsonReader r)throws IOException{
        need(r.peek()==JsonToken.STRING,"Требуется строка");
        return r.nextString();
    }
    void unity(String path,byte[] bytes)throws IOException{
        String p=path.toLowerCase(Locale.ROOT);
        if(p.endsWith(".cs")){scripts.add(path);return;}
        boolean definition=p.endsWith(".asmdef");
        if(!definition&&!p.endsWith(".asmref"))return;
        unique(directories,Catalog.group(path),path);
        Module m=new Module();modules.put(path,m);
        try(JsonReader r=new JsonReader(new StringReader(text(bytes)))){
            r.beginObject();
            while(r.hasNext()){
                String key=r.nextName();
                if(definition&&key.equals("name"))m.name=take(string(r));
                else if(!definition&&key.equals("reference"))m.reference=take(string(r));
                else if(definition&&key.equals("references")){
                    r.beginArray();
                    while(r.hasNext())m.dependencies.add(take(string(r)));
                    r.endArray();
                }else r.skipValue();
            }
            r.endObject();
            need(r.peek()==JsonToken.END_DOCUMENT&&(definition?m.name!=null:m.reference!=null),"Описание сборки неполное");
            if(definition){unique(names,m.name,path);definitions++;}
        }catch(IOException|IllegalStateException e){
            modules.put(path,new Module());
            record(path,"Описание сборки","","","Ошибка формата");
        }
    }
    private void edge(String from,String kind,String to)throws IOException{
        edges.add(new Edge(from,kind,take(to)));
    }
    void descriptor(String source,String destination,byte[] raw)throws IOException{
        descriptors++;
        unique(saved,source,destination);
        String lower=source.toLowerCase(Locale.ROOT);
        if(lower.endsWith(".csproj"))unique(projects,Catalog.group(source),source);
        int start=edges.size();
        try{
            String data=text(raw);
            if(lower.endsWith(".sln")){
                try(BufferedReader reader=new BufferedReader(new StringReader(data))){
                    String line;
                    while((line=reader.readLine())!=null){
                        if(!line.trim().startsWith("Project("))continue;
                        String[] fields=line.split("\"",8);
                        if(fields.length>=6&&fields[5].toLowerCase(Locale.ROOT).endsWith(".csproj"))
                            edge(source,"Проект решения",fields[5]);
                    }
                }
                return;
            }
            need(!data.contains("<!DOCTYPE")&&!data.contains("<!ENTITY"),"DTD и внешние сущности отключены");
            XmlPullParser xml=Xml.newPullParser();
            xml.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
            xml.setInput(new StringReader(data));
            while(true){
                int token=xml.nextToken();
                if(token==XmlPullParser.END_DOCUMENT)break;
                need(token!=XmlPullParser.DOCDECL&&xml.getDepth()<=64,"Неподдерживаемое описание XML");
                if(token!=XmlPullParser.START_TAG)continue;
                String tag=xml.getName();
                if(xml.getDepth()==1)need(tag.equals(lower.endsWith(".slnx")?"Solution":"Project"),"Неизвестный корневой элемент");
                boolean solution=lower.endsWith(".slnx")&&"Project".equals(tag);
                if(!solution&&!"Compile".equals(tag)&&!"ProjectReference".equals(tag))continue;
                String value=xml.getAttributeValue(null,solution?"Path":"Include");
                if(value!=null)edge(source,solution?"Проект решения":tag,value);
            }
        }catch(IOException|IllegalStateException|XmlPullParserException e){
            edges.subList(start,edges.size()).clear();
            record(source,"Описание проекта","","","Ошибка формата или лимит");
        }
    }
    static String target(String from,String value){
        String relative=value.replace('\\','/');
        if(relative.startsWith("/")||relative.contains(":")||relative.contains("$(")||
           relative.contains("*")||relative.contains("?")||relative.contains(";"))return null;
        ArrayList<String> parts=new ArrayList<>();
        for(String part:(Catalog.group(from)+relative).split("/")){
            if(part.isEmpty()||part.equals("."))continue;
            if(part.equals("..")){
                if(parts.isEmpty())return null;
                parts.remove(parts.size()-1);
            }else parts.add(part);
        }
        return String.join("/",parts);
    }
    private static String nearest(Map<String,String> roots,String source){
        int i=source.length();
        while(true){
            i=source.lastIndexOf('/',i-1);
            String found=roots.get(source.substring(0,i+1));
            if(found!=null||i<0)return found;
        }
    }
    private String assembly(String key,Map<String,String> owners,Set<String> duplicates){
        String path;
        if(key.startsWith("GUID:")){
            String id=key.substring(5).toLowerCase(Locale.ROOT);
            path=duplicates.contains(id)?null:owners.get(id);
        }else path=names.get(key);
        Module module=modules.get(path);
        return module!=null&&module.name!=null?"UnityProject/"+path:null;
    }
    private void record(String from,String kind,String to,String dest,String status)throws IOException{
        check();
        if(dest==null||dest.isEmpty()){unresolved++;dest="";}
        else if(status!=null)estimated++;
        else resolved++;
        if(status==null)status=dest.isEmpty()?"Нет однозначной цели":"Найден";
        rows.append(ProjectLayout.cell(from)).append('\t').append(kind).append('\t').append(ProjectLayout.cell(to))
            .append('\t').append(ProjectLayout.cell(dest)).append('\t').append(status).append('\n');
        need(rows.length()<=6*MB,"Слишком много связей C#");
    }
    byte[] report(Map<String,String> owners,Set<String> duplicates)throws IOException{
        Set<String> listed=new HashSet<>();
        for(Edge e:edges){
            String path=target(e.from,e.to);
            if(path!=null&&e.kind.equals("Compile"))listed.add(path);
            record(e.from,e.kind,e.to,saved.get(path),path==null?"Динамический или внешний путь":null);
        }
        for(String source:local)if(!listed.contains(source)){
            String project=nearest(projects,source);
            if(project!=null)record(source,"Проект",project,saved.get(project),
                project.isEmpty()?"Несколько проектов":"По папке · проверить");
        }
        for(Map.Entry<String,Module> item:modules.entrySet()){
            Module m=item.getValue();
            if(m.reference!=null)record(item.getKey(),"asmref",m.reference,assembly(m.reference,owners,duplicates),null);
            if(m.name!=null)record(item.getKey(),"asmdef",m.name,assembly(m.name,owners,duplicates),null);
            for(String key:m.dependencies)record(item.getKey(),"Зависимость",key,assembly(key,owners,duplicates),null);
        }
        for(String path:scripts){
            String descriptor=nearest(directories,path);
            if(descriptor==null)continue;
            Module m=modules.get(descriptor);
            String ref=m==null?null:m.reference!=null?m.reference:m.name;
            record(path,"Сборка Unity",ref==null?"":ref,ref==null?null:assembly(ref,owners,duplicates),null);
        }
        return rows.toString().getBytes(StandardCharsets.UTF_8);
    }
    String summary(){
        if(!available())return "";
        return "STRUCTURE.tsv — связи .sln, .slnx, .csproj и сборок Unity. Найдено "+resolved+
            ", без цели "+unresolved+", оценок по папке "+estimated+". Описания решений и проектов сохранены как .txt. "+
            "Учитываются буквальные пути, имена и GUID. Условия, шаблоны и импорты MSBuild не вычисляются.\n";
    }
}
