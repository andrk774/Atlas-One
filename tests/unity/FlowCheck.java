package ru.unity;
import java.io.*;
import java.nio.file.*;
public class FlowCheck {
    public static void main(String[] args)throws Exception{
        for(String path:args){
            Managed m=new Managed(Files.readAllBytes(Paths.get(path)));
            String name=new File(path).getName().replace(".dll",".decompiled.cs");
            Files.write(Paths.get("checks",name),m.result());
            System.out.println(name+" restored="+m.translated+" skipped="+m.skipped);
        }
    }
}
