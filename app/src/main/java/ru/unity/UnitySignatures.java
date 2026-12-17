package ru.unity;

import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.nio.charset.StandardCharsets;
import static ru.unity.UnityFile.*;

/** Restrict overloaded symbols to a unique matching generated C++ prototype. */
final class UnitySignatures {
    private final Map<String,String> entries=new HashMap<>();
    private static final Pattern DECL=Pattern.compile(
        "(?m)^[ \\t]*(?:IL2CPP_EXTERN_C[ \\t]+)?IL2CPP_METHOD_ATTR[ \\t]+int32_t[ \\t]+"+
        "([A-Za-z_][A-Za-z_0-9]{1,153})_m([0-9a-fA-F]{40})[ \\t]*\\(([^()\\r\\n]{1,768})\\)[ \\t]*[;{]?[ \\t]*\\r?$");
    private static final Pattern PARAM=Pattern.compile("int32_t[ \\t]+[A-Za-z_][A-Za-z0-9_]*");
    private static final Pattern TRAIL=Pattern.compile("const[ \\t]+RuntimeMethod[ \\t]*\\*[ \\t]*method");
    void load(List<Catalog.Source> files)throws IOException{
        int left=32*MB;
        for(Catalog.Source f:files){
            check();
            byte[] bytes=Managed.read(f,Math.min(16*MB,left));left-=bytes.length;
            Matcher m=DECL.matcher(new String(bytes,StandardCharsets.UTF_8));
            while(m.find()){
                check();
                String[] args=m.group(3).split(",",-1);
                if(args.length>9||!TRAIL.matcher(args[args.length-1].trim()).matches())continue;
                int n=0;
                while(n<args.length-1&&PARAM.matcher(args[n].trim()).matches())n++;
                if(n!=args.length-1)continue;
                String k=m.group(1)+"/"+n,signature=m.group(1)+"_m"+m.group(2);
                String old=entries.get(k);
                need(entries.size()<32000,"Слишком много объявлений C++");
                entries.put(k,old==null||old.equals(signature)?signature:"");
            }
        }
    }
    String find(String name,int count){return entries.get(name+"/"+count);}
}
