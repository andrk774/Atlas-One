package ru.paket;
import org.junit.Test;
import java.io.*;
import java.nio.*;
import java.util.zip.*;
import static org.junit.Assert.*;
public class ArchiveMetricsTest {
    private ArchiveMetrics fixture(String resource,boolean valid)throws Exception{
        File file=File.createTempFile("sample-", ".apk");
        try{
            byte[] dex=new byte[160];
            ByteBuffer b=ByteBuffer.wrap(dex).order(ByteOrder.LITTLE_ENDIAN);
            b.put(new byte[]{100,101,120,10,48,51,57,0});
            b.putInt(32,160).putInt(36,112).putInt(40,0x12345678);
            b.putInt(88,2).putInt(92,112).putInt(96,1).putInt(100,valid?128:144);
            try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(file))){
                out.putNextEntry(new ZipEntry("classes2.dex"));out.write(dex);
                out.putNextEntry(new ZipEntry("assets/name"));out.write(resource.getBytes("UTF-8"));
                out.putNextEntry(new ZipEntry("lib/arm64-v8a/libdemo.so"));out.write(23);
            }
            ArchiveMetrics r=new ArchiveMetrics();r.read(file);return r;
        }finally{file.delete();}
    }
    @Test public void changedEntries()throws Exception{
        ArchiveMetrics a=fixture("abc",true),b=fixture("def",false);
        assertEquals(1,a.classes);assertEquals(2,a.methods);assertEquals(1,b.unknownDex);
        assertEquals(0,b.classes);assertNotEquals(a.sha,b.sha);
        String report=a.changes(b);
        assertTrue(report.contains("≈ classes2.dex"));assertTrue(report.contains("≈ assets/name"));
        assertFalse(report.contains("≈ lib/"));
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",a.resources.get("assets/name"));
    }
    @Test public void sameContents()throws Exception{
        assertFalse(fixture("original",true).changes(fixture("original",true)).contains("≈ "));
    }

    @Test public void keepsLongOffsetsAndReservesInstallationSpace(){
        long full=2700234448L,free=2*full+(32L<<20);
        assertEquals(full,ApkSize.staging(free,true));
        assertEquals(full-1,ApkSize.staging(free-1,true));
        assertEquals(full,ApkSize.staging(full+(32L<<20),false));
        assertEquals(3L<<30,ApkSize.staging(Long.MAX_VALUE,false));
        assertEquals(0,ApkSize.staging(1,true));
    }
}
