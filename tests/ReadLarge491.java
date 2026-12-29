package ru.paket;
import java.io.File;
import java.nio.file.Files;
import java.util.Locale;

/** Exercise the app's actual reader against a completed local build, with a 128 MiB heap. */
public final class ReadLarge491 {
    public static void main(String[] args)throws Exception{
        File file=new File(args[0]);
        String expected=Files.readString(new File(args[1]).toPath()).trim().split("\\s+")[0];
        if(file.length()<=0||file.length()>ApkSize.MAX)throw new AssertionError("size");
        ArchiveMetrics metrics=new ArchiveMetrics();
        long start=System.nanoTime();
        metrics.read(file);
        if(!expected.equals(metrics.sha)||metrics.size!=file.length()||metrics.dex.isEmpty()||
                metrics.unknownDex!=0||metrics.classes<=0||!metrics.resources.containsKey("assets/neural48/nmt.atlas48"))
            throw new AssertionError(metrics.summary());
        System.out.println(metrics.summary());
        System.out.printf(Locale.ROOT,"Verified with heap limit %d, elapsed %.2f s%n",
                Runtime.getRuntime().maxMemory(),(System.nanoTime()-start)/1e9);
    }
}
