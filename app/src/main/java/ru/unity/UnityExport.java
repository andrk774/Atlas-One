package ru.unity;

import java.io.*;
import java.nio.charset.StandardCharsets;
import static ru.unity.UnityFile.*;

/** Only cache files with generated paths are written before the system picker. */
final class UnityExport {
    interface Writer { void write(File path)throws IOException; }
    final String title,mime;
    final File file;
    UnityExport(File dir,String stem,String ext,String mime,Writer writer)throws IOException{
        title=safe(stem)+ext;
        this.mime=mime;
        file=File.createTempFile("atlas-unity-",ext,dir);
        boolean complete=false;
        try{
            writer.write(file);
            check();
            need(file.length()>0,"В результате нет данных");
            complete=true;
        }finally{if(!complete)file.delete();}
    }
    static String safe(String name){
        String stem=name.replaceAll("[^\\p{L}\\p{N}_-]+","_");
        if(stem.isEmpty())return "Atlas";
        int end=Math.min(72,stem.length());
        if(Character.isHighSurrogate(stem.charAt(end-1)))end--;
        return stem.substring(0,end);
    }
    static void obj(Scene.Mesh mesh,File file)throws IOException{
        try(BufferedWriter out=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file),StandardCharsets.UTF_8))){
            out.write("# Atlas One | Unity local space converted to right-handed XYZ\no "+safe(mesh.name)+"\n");
            for(int i=0;i<mesh.positions.length;i+=3){
                if(i%3072==0)check();
                out.write("v "+(-mesh.positions[i])+" "+mesh.positions[i+1]+" "+mesh.positions[i+2]+"\n");
            }
            int start=0,group=0;
            for(int count:mesh.groupLengths){
                out.write("g part_"+(++group)+"\n");
                for(int i=start;i<start+count;i+=3){
                    if(i%3072==0)check();
                    // Mirroring X reverses orientation. Swap the last two indices.
                    out.write("f "+(mesh.indices[i]+1)+" "+(mesh.indices[i+2]+1)+" "+(mesh.indices[i+1]+1)+"\n");
                }
                start+=count;
            }
        }
    }
}
