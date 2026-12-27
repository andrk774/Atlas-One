package ru.tools;

import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import org.json.*;
import ru.atlas.one.StudioJava;
import static ru.tools.AiNet.require;
import static ru.tools.AiMemory.*;

final class StudioProject {
    static final String DEMO="Sum.java", EXAMPLES="[[[2,3],5], [[-4,4],0], [[7,-2],5], [[0,0],0]]";
    static final String CODE="public class Sum {\n    public static int add(int a, int b) {\n        return a - b;\n    }\n}\n";
    static final class Change {
        final String file,before,after,note;
        Change(String name,String a,String b,String why){file=name;before=a;after=b;note=why;}
        String preview(){
            int left=0,end=before.length(),next=after.length();
            while(left<end&&left<next&&before.charAt(left)==after.charAt(left))left++;
            while(end>left&&next>left&&before.charAt(end-1)==after.charAt(next-1)){end--;next--;}
            int start=before.lastIndexOf('\n',left-1)+1;
            int line=1;for(int i=0;i<start;i++)if(before.charAt(i)=='\n')line++;
            int extra=before.indexOf('\n',end);
            extra=(extra<0?before.length():extra)-end;
            return "Строка "+line+"\n− "+before.substring(start,end+extra).replace("\n","\n− ")+"\n+ "+after.substring(start,next+extra).replace("\n","\n+ ");
        }
    }
    final LinkedHashMap<String,String> originals=new LinkedHashMap<>(),files=new LinkedHashMap<>();
    final ArrayDeque<Change> undo=new ArrayDeque<>();
    final ArrayList<String> log=new ArrayList<>();
    String name,goal="",method="",cases="";
    boolean unsaved;
    StudioProject(Map<String,String> imported)throws Exception{
        require(!imported.isEmpty(),"Нет исходников");
        for(String n:imported.keySet())validatePath(n);
        files.putAll(imported);originals.putAll(imported);name=files.keySet().iterator().next();
    }
    static StudioProject example(){
        try{
            StudioProject p=new StudioProject(Collections.singletonMap(DEMO,CODE));
            p.goal="Исправить сложение двух чисел";p.method="add";p.cases=EXAMPLES;
            return p;
        }catch(Exception impossible){throw new AssertionError(impossible);}
    }
    static void validatePath(String path)throws AiNet.Problem{
        require(path.length()<=250&&!path.matches("(?s).*[\\p{Cntrl}:\\\\].*"),"Проверьте имя файла");
        for(String part:path.split("/",-1))require(!part.isEmpty()&&!part.equals(".")&&!part.equals("..")&&!part.equalsIgnoreCase(".git"),"Недопустимый путь");
    }
    String code(){return files.get(name);}
    int changed(){
        int count=0;for(String n:files.keySet())if(!files.get(n).equals(originals.get(n)))count++;
        return count;
    }
    void event(String text){if(log.size()==25)log.remove(0);log.add(clip(text,2500));}
    void apply(Change c)throws Exception{
        require(c.file.equals(name)&&code().equals(c.before),"Файл изменился. Повторите проверку.");
        require(c.after.length()<=60000&&!c.after.equals(c.before),"Нет изменений или превышен предел редактора");
        int size=0;
        for(String n:files.keySet())size+=bytes(n.equals(name)?c.after:files.get(n)).length;
        require(size<=AiDeveloper.MAX_PROJECT,"Рабочая копия превышает 6 МиБ");
        if(undo.size()==16)undo.removeFirst();
        undo.addLast(c);files.put(name,c.after);unsaved=true;event("Применено · "+name+"\n"+c.note);
    }
    void select(String path){
        if(!name.equals(path)){name=path;method="";cases="";}
    }
    void rollback(){
        if(undo.isEmpty())return;
        Change c=undo.removeLast();select(c.file);files.put(name,c.before);unsaved=true;event("Отмена · "+name);
    }
    byte[] exportFiles()throws Exception{
        ByteArrayOutputStream dest=new ByteArrayOutputStream();
        try(ZipOutputStream zip=new ZipOutputStream(dest)){
            for(Map.Entry<String,String> entry:files.entrySet()){
                validatePath(entry.getKey());zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(bytes(entry.getValue()));zip.closeEntry();
            }
        }
        return dest.toByteArray();
    }
    static final class Review {
        String text;
        Change change;
    }
    static StudioJava.Result test(String code,String fn,String data)throws AiNet.Problem{
        try{return StudioJava.run(code,fn,data);}
        catch(org.json.JSONException e){throw new AiNet.Problem("Пример для двух чисел — [[[2,3],5]]");}
        catch(Exception|StackOverflowError e){throw new AiNet.Problem("Java · "+clip(String.valueOf(e.getMessage()),320));}
    }
    static final Pattern SIMPLE=Pattern.compile("(?m)^([ \\t]*return[ \\t]+[a-zA-Z_]\\w*[ \\t]*)([-+*/%])([ \\t]*[a-zA-Z_]\\w*[ \\t]*;[ \\t]*)(?=\\r?$)");
    static Review inspect(String name,String code,String method,String cases)throws Exception {
        require(!code.trim().isEmpty(),"Добавьте код");
        AiDeveloper audit=new AiDeveloper();audit.add(name,code);
        Review out=new Review();
        out.text=audit.report();
        if(method.isEmpty()&&cases.isEmpty()){
            String cleaned=AiDeveloper.tidy(code);
            if(cleaned.length()<=60000&&!cleaned.equals(code))out.change=new Change(name,code,cleaned,"Удаление пробелов в конце строк. Проверьте литералы.");
            return out;
        }
        StudioJava.Result r=test(code,method,cases);
        out.text="Пройдено "+r.passed+" из "+r.total+"\n"+r.report+"\n"+out.text;
        if(r.success())return out;
        Matcher op=SIMPLE.matcher(code);
        if(!op.find()||r.total<2)return out;
        int pos=op.start(2);
        if(op.find())return out;
        for(char candidate:"+-*/%".toCharArray()){
            if(candidate==code.charAt(pos))continue;
            String next=code.substring(0,pos)+candidate+code.substring(pos+1);
            StudioJava.Result checked;
            try{checked=test(next,method,cases);}catch(AiNet.Problem incompatible){continue;}
            if(!checked.success())continue;
            if(out.change!=null){out.change=null;out.text="Несколько операций подходят. Добавьте тесты.\n"+out.text;return out;}
            out.change=new Change(name,code,next,"Подбор операции · "+r.passed+" из "+r.total+" → "+checked.passed+" из "+checked.total+"\n"+checked.report);
        }
        return out;
    }
}
