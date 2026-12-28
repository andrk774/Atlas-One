package ru.tools;
import org.junit.Test;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.CancellationException;
import static org.junit.Assert.*;
public class ModelInstallTest {
    @Test public void replacesOnlyCompleteCopy()throws Exception {
        Path dir=Files.createTempDirectory("model-install");File file=dir.resolve("model.litertlm").toFile();
        Files.write(file.toPath(),new byte[]{9});
        assertThrows(IOException.class,()->ModelInstall.copy(new ByteArrayInputStream(new byte[]{1}),file,2,()->false,n->{}));
        assertArrayEquals(new byte[]{9},Files.readAllBytes(file.toPath()));
        assertThrows(CancellationException.class,()->ModelInstall.copy(new ByteArrayInputStream(new byte[]{1}),file,1,()->true,n->{}));
        assertArrayEquals(new byte[]{9},Files.readAllBytes(file.toPath()));
        ModelInstall.copy(new ByteArrayInputStream(new byte[]{1,2}),file,2,()->false,n->{});
        assertArrayEquals(new byte[]{1,2},Files.readAllBytes(file.toPath()));
        assertFalse(dir.resolve("model.litertlm.part").toFile().exists());
        Files.delete(file.toPath());Files.delete(dir);
    }
    @Test public void checksStorageAndMemory()throws Exception {
        ModelInstall.preflight(10,ModelInstall.RESERVE+10,ModelInstall.RESERVE,false);
        assertThrows(IOException.class,()->ModelInstall.preflight(-1,Long.MAX_VALUE,Long.MAX_VALUE,false));
        assertThrows(IOException.class,()->ModelInstall.preflight(10,10,Long.MAX_VALUE,false));
        assertThrows(IOException.class,()->ModelInstall.preflight(10,Long.MAX_VALUE,Long.MAX_VALUE,true));
    }
}
