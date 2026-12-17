package ru.unity;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import static ru.unity.UnityFile.*;

interface ManagedBackend {
    int CODE=0, SIGNATURES=1, WITH_REFS=2, REFERENCES=3;
    byte[] analyze(byte[] data,int operation)throws IOException;
    default byte[] code(byte[] raw,List<Catalog.Source> files)throws IOException{
        if(files.size()<2)return analyze(raw,CODE);
        String requests=new String(analyze(raw,REFERENCES),StandardCharsets.UTF_8);
        need(requests.length()<262144,"Слишком много зависимостей");
        Set<String> names=new HashSet<>(Arrays.asList(requests.toLowerCase(Locale.ROOT).split("\n")));
        Map<String,Catalog.Source> unique=new LinkedHashMap<>();
        for(Catalog.Source source:files){
            String leaf=baseName(source.path).toLowerCase(Locale.ROOT);
            if(!leaf.endsWith(".dll")||!names.contains(leaf))continue;
            if(unique.containsKey(leaf))unique.put(leaf,null);else unique.put(leaf,source);
        }
        if(unique.isEmpty())return analyze(raw,CODE);
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(buffer);
        out.writeInt(raw.length);out.write(raw);
        int seen=0;
        for(Catalog.Source source:unique.values()){
            check();if(source==null)continue;
            int remaining=32*MB-buffer.size()-4;
            if(remaining<=0||++seen>48)break;
            byte[] dependency;
            try{dependency=Managed.read(source,Math.min(remaining,16*MB));}
            catch(InterruptedIOException e){throw e;}
            catch(IOException e){continue;}
            if(dependency.length==0)continue;
            out.writeInt(dependency.length);out.write(dependency);
        }
        return analyze(buffer.toByteArray(),WITH_REFS);
    }
}
