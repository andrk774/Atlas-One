package ru.unity;
import java.io.*;
import java.util.*;

public class ExportCheck {
    public static void main(String[] args)throws Exception{
        File dir=new File("checks");
        try(Catalog c=new Catalog(dir)){
            c.local(new File("app/src/test/resources/Export-Demo.zip"));c.scan((i,j,k)->{});
            System.out.println(c.counts+" scripts "+c.scripts.size());
            if(c.failed!=0||c.objects.size()!=4||c.scripts.size()!=2)throw new AssertionError(c.problems);
            for(Catalog.Source script:c.scripts)if(script.path.endsWith(".dll")){
                Managed mono=new Managed(Managed.read(script,16*UnityFile.MB));
                java.nio.file.Files.write(new File(dir,"Beacon.decompiled.cs").toPath(),mono.result());
                if(mono.translated!=3||mono.skipped!=0)throw new AssertionError(mono.translated+" "+mono.skipped);
            }
            for(Catalog.Asset a:c.objects){
                if(a.type==43){
                    Scene.Mesh mesh=new Scene.Mesh(c.bytes(a),a.version);
                    UnityExport.obj(mesh,new File(dir,"Prism.obj"));
                }else if(a.type==83){
                    UnityAudio sound=new UnityAudio(c.bytes(a));
                    System.out.println(sound.name+" "+sound.resource+" "+sound.at+" "+sound.length);
                    byte[] data=c.audioData(a,sound.resource,sound.at,sound.length);
                    sound.export(data,new File(dir,sound.name+".wav"),()->new FileInputStream("app/src/main/assets/lab/vorbis.bin"),cmd->{
                        List<String> command=new ArrayList<>();command.add("ffmpeg");Collections.addAll(command,cmd);
                        try{
                            if(new ProcessBuilder(command).inheritIO().start().waitFor()!=0)throw new IOException("ffmpeg failed");
                        }catch(InterruptedException e){throw new InterruptedIOException();}
                    });
                }
            }
        }
    }
}
