package ru.unity;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Replay the two verified .NET outputs against the Android Java export layer. */
public final class TypesCheck {
    public static void main(String[] args)throws Exception{
        byte[] dll=Files.readAllBytes(Paths.get("app/src/test/resources/Complex.dll"));
        byte[] signatures=Files.readAllBytes(Paths.get("checks/Complex.tsv"));
        byte[] source=Files.readAllBytes(Paths.get("checks/Complex.ilspy.cs"));
        ManagedBackend playback=(raw,op)->{
            if(!Arrays.equals(raw,dll))throw new AssertionError("not our fixture");
            if(op==ManagedBackend.REFERENCES)return "System.Runtime.dll".getBytes(UTF_8);
            return op==ManagedBackend.SIGNATURES?signatures:source;
        };
        try(Catalog c=new Catalog(new File(System.getProperty("java.io.tmpdir")))){
            c.local(new File("Atlas-Types-Demo.zip"));c.scan((a,b,d)->{});
            File output=new File("Atlas-Types-Result.zip");
            CSharpArchive archive=new CSharpArchive(playback);
            archive.write(output,c.scripts);
            if(archive.full!=1||archive.signatureCount!=10||archive.unresolved!=0||archive.errors!=0)
                throw new AssertionError("wrong counters");
            try(ZipFile zip=new ZipFile(output)){
                if(zip.size()!=3)throw new AssertionError();
                for(ZipEntry e:Collections.list(zip.entries())){
                    byte[] raw=zip.getInputStream(e).readAllBytes();
                    if(e.getName().endsWith(".ilspy.cs")){
                        if(!Arrays.equals(source,raw))throw new AssertionError("code changed");
                    }else{
                        System.out.println(new String(raw,UTF_8));
                        if(e.getName().endsWith(".structure.cs.txt"))Files.write(Paths.get("checks/Complex.structure.cs.txt"),raw);
                    }
                }
            }
        }
        System.out.println("PASS export, .NET outputs replayed on host.");
    }
}
