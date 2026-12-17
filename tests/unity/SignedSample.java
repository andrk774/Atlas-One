package ru.unity;

import java.io.File;
import java.nio.file.Files;
import java.util.TreeSet;

/** Smoke test on the real release APK which embeds Prism.assets as a demonstration. */
public final class SignedSample {
    public static void main(String[] args) throws Exception {
        File temp=Files.createTempDirectory("atlas-prism").toFile();
        try(Catalog c=new Catalog(temp)){
            c.local(new File(args[0]));
            c.scan((n,total,textures)->{});
            System.out.println("APK "+c.apk+", runtime: "+c.backend()+", resource versions: "+c.versions);
            System.out.println("Types: "+c.counts+", read errors: "+c.failed);
            TreeSet<String> names=new TreeSet<>();
            for(Catalog.Asset asset:c.objects)if(asset.source.path.equals("assets/lab/Prism.assets"))names.add(asset.label());
            if(!c.apk||!names.contains("Mesh")||!names.contains("AnimationClip")||c.il2cpp||c.mono)throw new AssertionError(names);
            System.out.println("PASS embedded Prism, no inferred Unity runtime for the Android viewer");
        }finally{Files.delete(temp.toPath());}
    }
}
