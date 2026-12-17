package ru.unity;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static ru.unity.UnityFile.*;

/** A companion managed assembly can describe signatures absent from global metadata.
 * Match the assembly, declaring type's token and name, member token, name and arity.
 * Decline ambiguous images rather than relying on file or member order.
 */
final class SignatureMap {
    static final class Member {
        final int owner;
        final String[] parts;
        Member(int owner,String[] parts){this.owner=owner;this.parts=parts;}
    }
    final String assembly;
    private final Map<Integer,Member> rows=new LinkedHashMap<>();
    SignatureMap(String filename,byte[] raw)throws IOException{
        need(raw.length<=12*MB,"Слишком большая таблица сигнатур");
        try(BufferedReader r=new BufferedReader(new InputStreamReader(new ByteArrayInputStream(raw),StandardCharsets.UTF_8))){
            String head=r.readLine();
            need(head!=null&&head.startsWith("A\t")&&head.length()>2,"Не найдена сборка");
            assembly=head.substring(2)+".dll";
            need(assembly.equalsIgnoreCase(filename),"Имя файла не совпало с именем сборки");
            String line;int owner=0;
            while((line=r.readLine())!=null){
                check();need(rows.size()<150000,"Слишком много сигнатур");
                String[] p=line.split("\t",-1);
                need(p.length>=4&&(p.length&1)==0&&p.length<=1028,"Повреждена сигнатура");
                int token=Integer.parseInt(p[1]);
                int expected=p[0].equals("T")?2:p[0].equals("F")?4:p[0].equals("M")?6:0;
                need(expected>0&&(token>>>24)==expected&&(token&0xffffff)!=0,"Неверный токен");
                if(expected==2)owner=token;
                need(owner!=0&&rows.put(token,new Member(owner,p))==null,"Повтор сигнатуры");
            }
        }catch(NumberFormatException e){throw new IOException("Неверный токен",e);}
    }
    static SignatureMap find(List<Catalog.Source> sources,String name,ManagedBackend backend)throws IOException{
        if(backend==null)return null;
        Catalog.Source hit=null;
        for(Catalog.Source s:sources)if(baseName(s.path).equalsIgnoreCase(name)){
            need(hit==null,"Найдено несколько одноимённых DLL");hit=s;
        }
        return hit==null?null:new SignatureMap(name,backend.analyze(Managed.read(hit,16*MB),ManagedBackend.SIGNATURES));
    }
    int owner(int token,String ns,String name){
        Member m=rows.get(token);
        return m!=null&&m.parts[0].equals("T")&&m.parts[2].equals(name)&&m.parts[3].equals(ns)?token:0;
    }
    String[] match(int owner,int token,String name,int n){
        Member m=rows.get(token);
        if(owner==0||m==null||owner!=m.owner||!m.parts[2].equals(name))return null;
        if(n<0)return m.parts[0].equals("F")?m.parts:null;
        return m.parts[0].equals("M")&&m.parts.length==4+n*2?m.parts:null;
    }
    Il2CppIndex.Report tree()throws IOException{
        Il2CppIndex.Report out=new Il2CppIndex.Report();
        String type=null,ns=null;
        int begin=0;
        for(Member row:rows.values()){
            check();String[] f=row.parts;
            if(f[0].equals("T")){
                if(type!=null){
                    out.add("}\n");
                    out.parts.add(new Il2CppIndex.Part(ns,type,"Mono",begin,out.text.length()));
                }
                begin=out.text.length();type=f[2].equals("<Module>")?null:f[2];ns=f[3];
                if(type!=null)out.add((ns.isEmpty()?"":ns+".")+type+" {\n");
            }else if(type!=null){
                out.add("    "+f[3]+" "+f[2]);
                if(f[0].equals("M")){
                    out.add("(");
                    for(int k=4;k<f.length;k+=2)out.add((k==4?"":", ")+f[k]+" "+f[k+1]);
                    out.add(")");
                }
                out.add(";\n");
            }
        }
        if(type!=null){
            out.add("}\n");out.parts.add(new Il2CppIndex.Part(ns,type,"Mono",begin,out.text.length()));
        }
        return out;
    }
}
