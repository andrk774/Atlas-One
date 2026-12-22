package ru.atlas;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
import java.io.*;
import java.nio.file.Files;
import java.util.zip.*;

public class MediaIntegrityTest {
    @Test public void projectReferencesAreRelative(){
        Map<String,String> files=new HashMap<>();
        files.put("web/index.html","<script src='app.js'></script><link href='../css/main.css'><img src='https://test.invalid/x'>");
        files.put("web/app.js","");
        assertEquals(Collections.singletonList("css/main.css"),Studio.missingLocal(files));
    }
    @Test public void selectableRenameDoesNotRenumberOrOverwrite()throws Exception{
        File dir=Files.createTempDirectory("rename").toFile();
        try{
            List<File> files=new ArrayList<>();
            for(int i=0;i<100;i++)files.add(Files.createFile(new File(dir,i+".txt").toPath()).toFile());
            Map<File,File> plan=Changes.candidates(files,"item#",false,new ArrayList<>());
            plan.remove(files.get(42));Changes.rename(plan);
            assertTrue(files.get(42).isFile());assertTrue(new File(dir,"item100.txt").isFile());
            assertFalse(new File(dir,"item043.txt").exists());
            Map<File,File> collision=Changes.candidates(Arrays.asList(Ops.list(dir)),"same",false,new ArrayList<>());
            assertThrows(IOException.class,()->Changes.validate(collision));
        }finally{Ops.discard(dir);}
    }
    @Test public void collectionsReadCurrentMetadata()throws Exception{
        File pdf=File.createTempFile("recent",".PDF");
        try{
            FilesActivity.Filter filter=new FilesActivity.Filter("pdf 5 30");
            assertFalse(filter.matches(pdf,System.currentTimeMillis()));
            try(RandomAccessFile f=new RandomAccessFile(pdf,"rw")){f.setLength((5L<<20)+1);}
            assertTrue(filter.matches(pdf,System.currentTimeMillis()));
            assertFalse(filter.matches(pdf,System.currentTimeMillis()+31*86400000L));
        }finally{pdf.delete();}
    }
    @Test public void unknownSizesAreSeparate()throws Exception{
        String details=Packs.estimate(Arrays.asList(new Packs.Entry("a",false,10),new Packs.Entry("b",false,-1),new Packs.Entry("dir",true,0)),null,500);
        assertTrue(details.contains("10 Б")&&details.contains("Без размера • 1")&&details.contains("500 Б"));
    }
    @Test public void corruptedZipNamesEntryAndChecksNext()throws Exception{
        File dir=Files.createTempDirectory("archive").toFile(),zip=new File(dir,"sample.zip");
        try{
            try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(zip))){
                for(String name:new String[]{"first","second"}){
                    ZipEntry entry=new ZipEntry(name);entry.setMethod(ZipEntry.STORED);
                    byte[] bytes=name.getBytes("UTF-8");CRC32 crc=new CRC32();crc.update(bytes);
                    entry.setSize(bytes.length);entry.setCrc(crc.getValue());out.putNextEntry(entry);out.write(bytes);out.closeEntry();
                }
            }
            try(RandomAccessFile f=new RandomAccessFile(zip,"rw")){f.seek(35);f.write('X');}
            List<String> checked=new ArrayList<>();
            IOException ex=assertThrows(IOException.class,()->Packs.verify(zip,null,checked::add));
            assertTrue(ex.getMessage(),ex.getMessage().contains("first"));
            assertTrue(checked.contains("second"));assertEquals(1,Ops.list(dir).length);
        }finally{Ops.discard(dir);}
    }
}
