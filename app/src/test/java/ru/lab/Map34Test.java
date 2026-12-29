package ru.lab;
import java.io.*;
import java.util.zip.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class Map34Test {
    @Test public void cyclesWithoutExecution()throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(ZipOutputStream zip=new ZipOutputStream(out)){
            for(int i=0;i<3;i++){
                zip.putNextEntry(new ZipEntry("m"+i+".py"));
                zip.write(("import m"+(i+1)%3+"\nraise Exception()\n").getBytes("UTF-8"));zip.closeEntry();
            }
        }
        assertEquals(3,LocalMap.imports(new ByteArrayInputStream(out.toByteArray())).split("ЦИКЛ",-1).length-1);
    }
    @Test public void declarationsOnly(){
        String diff=LocalMap.compare("public void F(int size) {}\npublic int X { get; set; }\npublic void Same() {}",
            "public void F(long size) {}\npublic int X { get; private set; }\npublic void Same() {}");
        assertTrue(diff.contains("int size")&&diff.contains("long size")&&diff.contains("private set"));assertFalse(diff.contains("Same"));
    }

    @Test public void relativePackageImports()throws Exception{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(bytes)){
            String[] paths={"pkg/__init__.py","pkg/child.py","pkg/sub/other.py"};
            String[] code={"from . import child","from .sub.other import value","from .. import child as alias"};
            for(int i=0;i<paths.length;i++){
                z.putNextEntry(new ZipEntry(paths[i]));z.write(code[i].getBytes("UTF-8"));z.closeEntry();
            }
        }
        String report=LocalMap.imports(new ByteArrayInputStream(bytes.toByteArray()));
        assertTrue(report.contains("\npkg\n  → pkg.child\n"));
        assertEquals(2,report.split("ЦИКЛ",-1).length-1);
    }
}
