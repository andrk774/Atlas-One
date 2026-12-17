package ru.unity;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;

public final class ReportCheck {
    public static void main(String[] args) throws Exception {
        try (Catalog c = new Catalog(new File(System.getProperty("java.io.tmpdir")))) {
            c.local(new File(args[0]));
            c.scan((i,j,k)->{});
            if(c.scripts.size()!=8) throw new AssertionError("scripts "+c.scripts.size());
            for(Catalog.Source s:c.scripts) {
                System.out.println(s.path);
                byte[] bytes = Managed.read(s,16*UnityFile.MB);
                if (s.path.endsWith("global-metadata.dat")) {
                    Il2CppIndex idx = new Il2CppIndex(bytes);
                    Il2CppIndex.Report r = idx.report(idx.assemblies.get(0));
                    if(r.fields!=1||r.methods!=3) throw new AssertionError();
                    Files.write(Paths.get("checks/il2cpp.txt"), r.bytes());
                } else if (s.path.endsWith("RangeRoslyn.pdb")) {
                    PortableSources p = new PortableSources(bytes);
                    if(!p.reference(0).matches(Files.readAllBytes(Paths.get("tests/unity/RangeMath.cs"))))
                        throw new AssertionError("PDB");
                } else if (s.path.endsWith(".dll")&&!s.path.endsWith("Embedded.dll")) {
                    Managed m = new Managed(bytes);
                    String n = s.path.endsWith("RangeMath.dll")?"RangeMath":"Beacon";
                    if(!Arrays.equals(m.result(),Files.readAllBytes(Paths.get("checks",n+".decompiled.cs"))))
                        throw new AssertionError(n);
                }
            }
        }
        System.out.println("PASS demo ZIP");
    }
}
