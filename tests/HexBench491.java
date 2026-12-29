package ru.atlas;
import java.io.*;
import java.nio.file.*;
import java.lang.management.ManagementFactory;
import java.util.*;

/** Local JDK microbenchmark of the 64 KiB editor, with an independent round trip. */
public final class HexBench491 {
    static String previous(File f)throws IOException{
        StringBuilder s=new StringBuilder();
        for(byte b:Files.readAllBytes(f.toPath()))s.append(String.format(Locale.ROOT,"%02X ",b&255));
        return s.toString();
    }
    public static void main(String[] args)throws Exception{
        com.sun.management.ThreadMXBean mx=ManagementFactory.getPlatformMXBean(com.sun.management.ThreadMXBean.class);
        long thread=Thread.currentThread().threadId();
        byte[] input=new byte[65536];
        new Random(491).nextBytes(input);
        Path file=Files.createTempFile("atlas-benchmark-",".bin");
        try{
            Files.write(file,input);
            String expected=previous(file.toFile());
            if(!Arrays.equals(input,Tools.hexBytes(expected)))throw new AssertionError("round trip");
            long[][] cpu=new long[2][11],allocated=new long[2][11];
            for(int i=-5;i<11;i++)for(int t=0;t<2;t++){
                int mode=(i+t)&1;
                long mem=mx.getThreadAllocatedBytes(thread),start=mx.getCurrentThreadCpuTime();
                String text=mode==0?previous(file.toFile()):Tools.hexString(file.toFile());
                long elapsed=mx.getCurrentThreadCpuTime()-start,bytes=mx.getThreadAllocatedBytes(thread)-mem;
                if(!expected.equals(text))throw new AssertionError("changed output");
                if(i>=0){cpu[mode][i]=elapsed;allocated[mode][i]=bytes;}
            }
            System.out.println("version\tmedian_thread_cpu_ms\tmedian_allocated_bytes\tinput_bytes\truns");
            for(int mode=0;mode<=1;mode++){
                Arrays.sort(cpu[mode]);Arrays.sort(allocated[mode]);
                System.out.printf(Locale.ROOT,"%s\t%.3f\t%d\t%d\t11%n",mode==0?"0.49":"0.49.1",
                        cpu[mode][5]/1e6,allocated[mode][5],input.length);
            }
        }finally{Files.deleteIfExists(file);}
    }
}
