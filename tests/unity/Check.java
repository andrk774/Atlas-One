package ru.unity;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public class Check{
    static File root;
    static int tests;
    static void verify(String name,int total)throws Exception{
        try(Catalog c=new Catalog(root)){
            c.local(new File(root,name));c.scan((i,n,f)->{});
            if(c.failed!=0||c.entries.size()!=total||c.unsupported!=0)
                throw new AssertionError(c.problems+" found="+c.entries.size()+" unsupported="+c.unsupported);
            for(Catalog.Entry e:c.entries){
                int[] actual=c.decode(e);
                byte[] ref=Files.readAllBytes(new File(root,e.tex.name+".rgba").toPath());
                int max=0;long sum=0;
                if(actual.length*4!=ref.length)throw new AssertionError("size");
                for(int p=0;p<actual.length;p++)for(int k=0;k<4;k++){
                    int diff=Math.abs(((actual[p]>>((2-k)*8&31))&255)-(ref[p*4+k]&255));
                    max=Math.max(max,diff);sum+=diff;
                }
                double mean=(double)sum/ref.length;
                System.out.println(name+" "+e.tex.version+" "+e.tex.details()+" max="+max+" mean="+mean);
                if(max>2 || mean>0.4)throw new AssertionError("pixel discrepancy in "+e.tex.name);
                tests++;
            }
        }
    }
    public static void main(String[] argv)throws Exception{
        root=new File(argv[0]);verify("UnityCache",28);verify("Atlas-UnityCache.zip",28);verify("inline.assets",7);verify("test.assets",7);
        System.out.println("PASS "+tests+" texture comparisons vs UnityPy");
    }
}
