package ru.paket;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public class PartsTest{
    InputStream pack(int second)throws Exception{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(bytes)){
            z.putNextEntry(new ZipEntry("base.apk"));z.write(1);
            if(second>0){z.putNextEntry(new ZipEntry("split.apk"));z.write(second);}
        }
        return new ByteArrayInputStream(bytes.toByteArray());
    }
    @Test public void changedAndMissingSplit()throws Exception{
        List<SplitSet.Part> expected=SplitSet.scan(pack(2),null,null,null);
        boolean[] selected={true,true};
        for(int change:new int[]{0,3}){
            IOException ex=assertThrows(IOException.class,()->SplitSet.scan(pack(change),expected,selected,i->new ByteArrayOutputStream()));
            assertTrue(ex.getMessage().contains("изменился"));
        }
    }
    @Test public void stopOnInterruptedWrite()throws Exception{
        List<SplitSet.Part> expected=SplitSet.scan(pack(2),null,null,null);
        assertThrows(InterruptedIOException.class,()->SplitSet.scan(pack(2),expected,new boolean[]{true,true},i->new OutputStream(){
            public void write(int n)throws IOException{throw new InterruptedIOException();}
        }));
    }
    @Test public void blockDowngradesButAllowSameVersionAndMajorUpgrade()throws Exception{
        Installer.checkVersion(57,57);
        Installer.checkVersion(57,58);
        Installer.checkVersion(57,1L<<32);
        IOException down=assertThrows(IOException.class,()->Installer.checkVersion(58,57));
        assertTrue(down.getMessage().contains("58"));
        assertTrue(down.getMessage().contains("57"));
        assertThrows(IOException.class,()->Installer.checkVersion(1L<<32,Integer.MAX_VALUE));
    }
    @Test public void signatureVerdicts(){
        assertFalse(ApkPart.compatible("Несовместимые подписи"));
        assertFalse(ApkPart.compatible("Нет подтверждённой смены ключа"));
        assertTrue(ApkPart.compatible("Подтверждена смена ключа"));
        assertTrue(ApkPart.compatible("Подпись совпадает"));
    }
}
