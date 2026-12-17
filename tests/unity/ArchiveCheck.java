package ru.unity;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

public class ArchiveCheck {
    public static void main(String[] args)throws Exception{
        File directory=new File(System.getProperty("java.io.tmpdir"));
        try(Catalog c=new Catalog(directory)){
            c.local(new File("Atlas-CSharp-Demo.zip"));c.scan((a,b,d)->{});
            CSharpArchive archive=new CSharpArchive();
            File dst=new File("Atlas-CSharp-Result.zip");
            archive.write(dst,c.scripts);
            try(ZipFile zip=new ZipFile(dst)){
                Enumeration<? extends ZipEntry> entries=zip.entries();
                while(entries.hasMoreElements()){
                    ZipEntry e=entries.nextElement();
                    String path=e.getName();
                    try(InputStream in=zip.getInputStream(e)){
                        byte[] bytes=in.readAllBytes();
                        if(path.equals("README.txt"))System.out.println(new String(bytes,StandardCharsets.UTF_8));
                        if(path.contains("Assembly-CSharp.structure.cs.txt")){
                            Files.write(Paths.get("checks/Assembly-CSharp.structure.cs.txt"),bytes);
                            String txt=new String(bytes,StandardCharsets.UTF_8);
                            if(!txt.contains("System.Int32 Level(System.Int32 x, System.Int32 y);")||!txt.contains("System.String Title();"))throw new AssertionError(txt);
                        }
                        if(path.startsWith("embedded/")&&!Arrays.equals(bytes,Files.readAllBytes(Paths.get("tests/unity/Beacon.cs"))))
                            throw new AssertionError("Embedded source");
                    }
                }
            }
            if(archive.files!=2||archive.embedded!=2||archive.matched!=1||archive.missing!=0||archive.reports!=2||archive.errors!=0)
                throw new AssertionError("Counters");
            System.out.println("PASS archive");
        }
    }
}
