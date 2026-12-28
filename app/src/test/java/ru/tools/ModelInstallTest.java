package ru.tools;
import org.junit.Test;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.CancellationException;
import static org.junit.Assert.*;
public class ModelInstallTest {
    @Test public void alreadyCancelledImportDoesNotReadProvider()throws Exception {
        Path dir=Files.createTempDirectory("model-cancel-before-read");File file=dir.resolve("model.litertlm").toFile();
        InputStream source=new InputStream(){public int read(){throw new AssertionError("Cancelled import read the provider");}};
        try {
            assertThrows(CancellationException.class,()->ModelInstall.copy(source,file,1,()->true,n->{}));
            assertFalse(file.exists());assertFalse(dir.resolve("model.litertlm.part").toFile().exists());
        } finally {Files.deleteIfExists(dir.resolve("model.litertlm.part"));Files.deleteIfExists(dir.resolve("model.litertlm.install.lock"));Files.delete(dir);}
    }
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
        Files.delete(file.toPath());Files.delete(dir.resolve("model.litertlm.install.lock"));Files.delete(dir);
    }
    @Test public void restartsOrphanedPartialAfterProcessExit()throws Exception {
        Path dir=Files.createTempDirectory("model-orphaned");File target=dir.resolve("model.litertlm").toFile();
        Path part=dir.resolve("model.litertlm.part");Files.write(part,new byte[]{7,8});
        ModelInstall.copy(new ByteArrayInputStream(new byte[]{1,2,3}),target,3,()->false,n->{});
        assertArrayEquals(new byte[]{1,2,3},Files.readAllBytes(target.toPath()));assertFalse(Files.exists(part));
        Files.delete(target.toPath());Files.delete(dir.resolve("model.litertlm.install.lock"));Files.delete(dir);
    }
    @Test public void concurrentImportCannotTruncateActivePartial()throws Exception {
        Path dir=Files.createTempDirectory("model-locked");File target=dir.resolve("model.litertlm").toFile();
        Path part=dir.resolve("model.litertlm.part"),guard=dir.resolve("model.litertlm.install.lock");Files.write(part,new byte[]{7,8});
        try(RandomAccessFile holder=new RandomAccessFile(guard.toFile(),"rw");java.nio.channels.FileLock held=holder.getChannel().lock()) {
            assertThrows(IOException.class,()->ModelInstall.copy(new ByteArrayInputStream(new byte[]{1}),target,1,()->false,n->{}));
            assertThrows(IOException.class,()->ModelInstall.discardPartial(target));
            assertArrayEquals(new byte[]{7,8},Files.readAllBytes(part));assertFalse(target.exists());
        }
        ModelInstall.discardPartial(target);assertFalse(Files.exists(part));Files.delete(guard);Files.delete(dir);
    }
    @Test public void checksStorageAndMemory()throws Exception {
        ModelInstall.preflight(10,ModelInstall.RESERVE+10,ModelInstall.RESERVE,false);
        assertThrows(IOException.class,()->ModelInstall.preflight(-1,Long.MAX_VALUE,Long.MAX_VALUE,false));
        assertThrows(IOException.class,()->ModelInstall.preflight(10,10,Long.MAX_VALUE,false));
        assertThrows(IOException.class,()->ModelInstall.preflight(10,Long.MAX_VALUE,Long.MAX_VALUE,true));
    }
}
