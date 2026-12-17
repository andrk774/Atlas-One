package ru.unity;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Ensure adding a backup after loading a build gives the same project
 * as opening the combined archive. Does not execute any input code. */
public final class SplitProjectCheck {
    public static void main(String[] args)throws Exception{
        File dir=new File(System.getProperty("java.io.tmpdir"));
        File zip=File.createTempFile("split-", ".zip",dir);
        try(Catalog main=new Catalog(dir);Catalog backup=new Catalog(dir)){
            main.local(new File("Atlas-Build-Demo.zip"));main.scan((a,b,c)->{});
            backup.local(new File("Atlas-Backup-Demo.zip"));
            main.backup(backup);
            ManagedBackend replay=(raw,op)->op==ManagedBackend.REFERENCES?
                "System.Runtime.dll".getBytes("UTF-8"):
                Files.readAllBytes(Paths.get("app/src/test/resources/Complex."+(op==1?"tsv":"ilspy.cs")));
            CSharpArchive output=new CSharpArchive(replay,main);
            output.project(zip,main.scripts);
            int count=0;
            try(ZipFile all=new ZipFile("Atlas-Project-Result.zip");ZipFile apart=new ZipFile(zip)){
                if(all.size()!=apart.size())throw new AssertionError("entries");
                for(ZipEntry e:Collections.list(all.entries())){
                    String key=e.getName();
                    if(key.equals("INDEX.tsv")||key.equals("README.txt"))continue;
                    if(!Arrays.equals(all.getInputStream(e).readAllBytes(),apart.getInputStream(apart.getEntry(key)).readAllBytes()))
                        throw new AssertionError(key);
                    count++;
                }
            }
            System.out.println("PASS build + separate backup: "+count+" files identical excluding order-sensitive INDEX.tsv and README.txt");
        }finally{Files.deleteIfExists(zip.toPath());}
    }
}
