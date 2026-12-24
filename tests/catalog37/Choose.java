package ru.paket;
import java.nio.file.*;
public final class Choose {
    public static void main(String[] args)throws Exception{
        for(String name:Toc.simulation(args[1],args[2],args[3],33).choose(Files.readAllBytes(Paths.get(args[0]))))
            System.out.println(name);
    }
}
