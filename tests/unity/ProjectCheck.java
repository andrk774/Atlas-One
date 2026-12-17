package ru.unity;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static java.nio.charset.StandardCharsets.UTF_8;

public final class ProjectCheck {
    public static void main(String[] args)throws Exception{
        for(int v:new int[]{29,31}){
            File sample=new File("app/src/test/resources/Project"+v+".zip");
            try(Catalog c=new Catalog(new File(System.getProperty("java.io.tmpdir")))){
                c.local(sample);c.scan((a,b,d)->{});
                Il2CppIndex index=new Il2CppIndex(Managed.read(c.scripts.get(0),UnityFile.MB));
                index.attach(c);
                Il2CppIndex.Report r=index.declarations(index.assemblies.get(0));
                System.out.println(r.text);
                String text=r.text.toString();
                for(String s:new String[]{"class Counter : Atlas.Sample.BaseCounter, Atlas.Sample.IReadable","System.Int32 Value { get; set; }",
                  "enum Level : System.Int32","Below = -1,","Normal = 0,","Max = 120,","return y + x;","return 42;"})
                    if(!text.contains(s))throw new AssertionError(s);
                if(r.calls!=1||r.loops!=1||r.constructors!=1||r.renames!=1||r.hints!=11||r.properties!=1||r.bases!=1||r.contracts!=1||r.enums!=1||r.values!=3||r.parts.size()!=4)throw new AssertionError();
                if(v==31)Files.write(Paths.get("checks/Studio.structure.cs.txt"),r.bytes());
                ManagedBackend replay=(raw,op)->{
                    if(op==ManagedBackend.REFERENCES)return "System.Runtime.dll".getBytes(UTF_8);
                    return Files.readAllBytes(Paths.get("app/src/test/resources/Complex."+(op==1?"tsv":"ilspy.cs")));
                };
                CSharpArchive bag=new CSharpArchive(replay,c);
                File archive=new File("Atlas-Project-Result.zip");
                bag.project(archive,c.scripts);
                if(bag.matched!=1||bag.classes!=7||bag.embedded!=1||bag.hints!=11||bag.errors!=0)
                    throw new AssertionError("archive errors="+bag.errors+" classes="+bag.classes);
                try(ZipFile zip=new ZipFile(archive)){
                    for(ZipEntry e:Collections.list(zip.entries()))System.out.println(e.getName());
                    if(zip.getEntry("Sources/Local/Assets/Scripts/RangeMath.cs")==null||zip.getEntry("Sources/Embedded/Beacon.cs")==null)throw new AssertionError("path");
                }
            }
        }
        System.out.println("PASS synthetic v29/v31, ARM64 expression estimates, project and PDB match");
    }
}
