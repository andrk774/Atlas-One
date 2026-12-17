package ru.unity;
import java.nio.file.*;
import java.util.Arrays;
public class SourcesCheck {
    public static void main(String[] args)throws Exception{
        byte[] ref=Files.readAllBytes(Paths.get("tests/unity/Beacon.cs"));
        for(String file:args){
            byte[] raw=Files.readAllBytes(Paths.get(file));
            if(file.endsWith(".dll"))raw=PortableSources.insideDll(raw);
            PortableSources sources=new PortableSources(raw);
            if(!sources.names.get(0).equals("Beacon.cs")||!Arrays.equals(ref,sources.extract(0)))throw new AssertionError();
            System.out.println("PASS "+Paths.get(file).getFileName()+" => Beacon.cs, "+ref.length+" bytes identical");
        }
    }
}
