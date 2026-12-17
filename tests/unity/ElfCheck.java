package ru.unity;
import java.io.*;
import java.nio.file.*;
public class ElfCheck {
    public static void main(String[] args)throws Exception{
        File temp=new File(System.getProperty("java.io.tmpdir"));
        for(String abi:new String[]{"arm64-v8a","armeabi-v7a","x86","x86_64"}){
            try(Catalog c=new Catalog(temp)){
                c.local(new File("app/src/test/resources/Types-"+abi+".zip"));
                c.scan((i,j,k)->{});
                Il2CppIndex index=new Il2CppIndex(Managed.read(c.scripts.get(0),UnityFile.MB));
                index.attach(c);
                if(index.note!=null)throw new AssertionError(index.note);
                Il2CppIndex.Report r=index.declarations(index.assemblies.get(0));
                String s=r.text.toString();System.out.println(abi+" "+s);
                if(!s.contains("System.Int32[,] Grid;")||!s.contains("Example<System.String, System.Int32[]> Holder;")||
                   !s.contains("System.Int32& value")||!s.contains("U Echo(U item)")||r.fromElf!=10||r.unknown!=0)
                    throw new AssertionError("ELF type resolution");
                if(abi.equals("arm64-v8a")){
                    Files.write(Paths.get("checks/Example.structure.cs.txt"),r.bytes());
                    CSharpArchive archive=new CSharpArchive(null,c);
                    archive.write(new File("Atlas-ELF-Result.zip"),c.scripts);
                    if(archive.fromElf!=10||archive.errors!=0||archive.unresolved!=0)throw new AssertionError("export");
                }
            }
        }
        System.out.println("PASS 4 ELF architectures, 10 positions each, no managed assembly.");
    }
}
