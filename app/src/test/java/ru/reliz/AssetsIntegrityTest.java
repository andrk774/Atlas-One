package ru.reliz;

import java.io.*;
import java.nio.file.Files;
import static org.junit.Assert.*;
import org.junit.Test;

public class AssetsIntegrityTest {
    @Test public void exactManifestNameAndConflictingChecksums()throws Exception{
        String sha=String.join("",java.util.Collections.nCopies(64,"a"));
        String text=sha+"  alpha.apk\n"+sha+" *alpha.apk";
        assertEquals(sha,Assets.published(text,"alpha.apk"));
        assertThrows(IOException.class,()->Assets.published(text,"pha.apk"));
        assertThrows(IOException.class,()->Assets.published(text+"\n"+sha.replace('a','b')+"  alpha.apk","alpha.apk"));
    }
    @Test public void changedByteDiscardsDownloadedApk()throws Exception{
        File apk=File.createTempFile("download",".apk");
        String sha="ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
        try{
            Files.write(apk.toPath(),new byte[]{97,98,99});Assets.verify(apk,sha);
            Files.write(apk.toPath(),new byte[]{97,98,98});
            assertThrows(IOException.class,()->Assets.verify(apk,sha));
            assertFalse(apk.exists());
        }finally{apk.delete();}
    }
}
