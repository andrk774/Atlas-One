package ru.tools;

import java.io.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;

/** Imports an explicitly selected model, never activates an incomplete copy. */
final class ModelInstall {
    static final long MAX_BYTES=8L*1024*1024*1024;
    static final long RESERVE=256L*1024*1024;
    static void preflight(long size,long disk,long availableRam,boolean lowMemory)throws IOException {
        if(size<=0||size>MAX_BYTES)throw new IOException("Нужен известный размер модели от 1 байта до 8 ГиБ");
        if(disk<size+RESERVE)throw new IOException("Не хватает места для копии и резерва 256 МиБ");
        if(lowMemory||availableRam<RESERVE)throw new IOException("Android сообщает о нехватке оперативной памяти");
    }
    static void copy(InputStream source,File destination,long size,BooleanSupplier cancelled,LongConsumer progress)throws IOException {
        if(size<=0||size>MAX_BYTES)throw new IOException("Неверный размер модели");
        File part=new File(destination.getParentFile(),destination.getName()+".part");
        File guard=new File(destination.getParentFile(),destination.getName()+".install.lock");
        // Keep the lock inode: deleting it could let two processes lock different files.
        // Android releases this OS lock when the process dies; stale .part is then safe to replace.
        try(RandomAccessFile lockFile=new RandomAccessFile(guard,"rw");FileChannel channel=lockFile.getChannel();FileLock held=lock(channel)) {
            if(cancelled.getAsBoolean())throw new CancellationException("Установка отменена");
            copyLocked(source,destination,part,size,cancelled,progress);
        }
    }
    private static FileLock lock(FileChannel channel)throws IOException {
        try {
            FileLock held=channel.tryLock();
            if(held==null)throw new IOException("Установка уже выполняется");
            return held;
        } catch(OverlappingFileLockException busy) {throw new IOException("Установка уже выполняется",busy);}
    }
    static void discardPartial(File destination)throws IOException {
        File guard=new File(destination.getParentFile(),destination.getName()+".install.lock");
        try(RandomAccessFile lockFile=new RandomAccessFile(guard,"rw");FileChannel channel=lockFile.getChannel();FileLock held=lock(channel)) {
            Files.deleteIfExists(new File(destination.getParentFile(),destination.getName()+".part").toPath());
        }
    }
    private static void copyLocked(InputStream source,File destination,File part,long size,BooleanSupplier cancelled,LongConsumer progress)throws IOException {
        boolean activated=false;
        try {
            try(OutputStream out=new FileOutputStream(part)) {
                byte[] buffer=new byte[65536];long total=0;int count;
                while(true) {
                    if(cancelled.getAsBoolean())throw new CancellationException("Установка отменена");
                    count=source.read(buffer);if(count==-1)break;
                    if(cancelled.getAsBoolean())throw new CancellationException("Установка отменена");
                    total+=count;if(total>size)throw new IOException("Размер модели отличается от заявленного");
                    out.write(buffer,0,count);progress.accept(total);
                }
                if(total!=size)throw new IOException("Файл получен не полностью");
            }
            if(cancelled.getAsBoolean())throw new CancellationException("Установка отменена");
            Files.move(part.toPath(),destination.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            activated=true;
        } finally { if(!activated)Files.deleteIfExists(part.toPath()); }
    }
}
