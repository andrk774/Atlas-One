package ru.unity;

import android.app.*;
import android.os.Bundle;
import java.util.*;
import java.io.*;
import java.nio.*;
import java.nio.file.Files;
import java.util.zip.ZipFile;
import com.antonkarpenko.ffmpegkit.*;

/** Android instrumentation for Atlas One, installed only on the disposable test device. */
public final class OnDevice extends Instrumentation {
    public void onCreate(Bundle args){super.onCreate(args);start();}
    private byte[] fixture(String name)throws IOException{
        try(InputStream in=getContext().getAssets().open(name); ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[8192];int n;while((n=in.read(b))>0)out.write(b,0,n);
            return out.toByteArray();
        }
    }
    private void want(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    // Run with the optional test-only video fixtures from tests/device/fixtures24.sh.
    private void release24(Bundle result,File dir)throws Exception{
        if(Arrays.asList(getContext().getAssets().list("")).contains("kadr-sound.mp4")){
            java.lang.reflect.Method check=Class.forName("ru.kadr.RecordingCheck")
                .getDeclaredMethod("inspect",File.class,boolean.class);
            check.setAccessible(true);
            File clip=File.createTempFile("trial-",".mp4",dir);
            try{
                for(String key:new String[]{"sound","silent","short","broken"}){
                    byte[] input=key.equals("broken")?new byte[]{1,2,3}:fixture("kadr-"+key+".mp4");
                    Files.write(clip.toPath(),input);
                    String warning=(String)check.invoke(null,clip,true);
                    result.putString("MP4-"+key,warning.isEmpty()?"OK":warning);
                    if(key.equals("sound"))want(warning.isEmpty(),"valid video "+warning);
                    if(key.equals("silent")){
                        want(warning.contains("Нет звуковой"),"absent audio");
                        want("".equals(check.invoke(null,clip,false)),"silent mode");
                    }
                    if(key.equals("short"))want(warning.contains("отличается"),"A/V duration");
                    if(key.equals("broken"))want(!warning.isEmpty(),"invalid MP4");
                }
            }finally{clip.delete();}
        }
        try(InputStream in=getTargetContext().getAssets().open("vision/detect.tflite")){
            ByteBuffer model=ByteBuffer.allocateDirect(4183312).order(ByteOrder.nativeOrder());
            byte[] bytes=new byte[32768];int n;
            while((n=in.read(bytes))>0)model.put(bytes,0,n);model.rewind();
            try(org.tensorflow.lite.Interpreter t=new org.tensorflow.lite.Interpreter(model,
                    new org.tensorflow.lite.Interpreter.Options().setNumThreads(1).setUseXNNPACK(false))){
                Map<Integer,Object> outputs=new HashMap<>();
                outputs.put(0,new float[1][10][4]);outputs.put(1,new float[1][10]);
                outputs.put(2,new float[1][10]);outputs.put(3,new float[1]);
                t.runForMultipleInputsOutputs(new Object[]{ByteBuffer.allocateDirect(270000)},outputs);
                result.putString("LiteRT","PASS synthetic input");
            }
        }
    }
    public void onStart(){
        Bundle result=new Bundle();
        File dir=getTargetContext().getCacheDir();
        try{
            release24(result,dir);
            File zip=File.createTempFile("qa-unity-", ".zip",dir);
            try(Catalog c=new Catalog(dir)){
                Files.write(zip.toPath(),fixture("Export-Demo.zip"));c.local(zip);c.scan((i,j,k)->{});
                want(c.failed==0&&c.objects.size()==4,"scan");
                for(Catalog.Asset asset:c.objects){
                    if(asset.type==43){
                        Scene.Mesh m=new Scene.Mesh(c.bytes(asset),asset.version);
                        File obj=File.createTempFile("qa-test-",".obj",dir);
                        try{
                            UnityExport.obj(m,obj);
                            List<String> lines=Files.readAllLines(obj.toPath());
                            int v=0,f=0;
                            for(String s:lines){if(s.startsWith("v "))v++;if(s.startsWith("f "))f++;}
                            want(v==22&&f==40,"mesh");
                            result.putString("OBJ",v+" vertices, "+f+" faces");
                        }finally{obj.delete();}
                    }
                    if(asset.type==83){
                        UnityAudio sound=new UnityAudio(c.bytes(asset));
                        byte[] audio=c.audioData(asset,sound.resource,sound.at,sound.length);
                        File wav=File.createTempFile("qa-test-",".wav",dir);
                        try{
                            sound.export(audio,wav,()->getTargetContext().getAssets().open("lab/vorbis.bin"),cmd->{
                                FFmpegSession job=FFmpegKit.executeWithArguments(cmd);
                                if(!ReturnCode.isSuccess(job.getReturnCode()))throw new IOException(job.getAllLogsAsString());
                            });
                            byte[] data=Files.readAllBytes(wav.toPath());
                            want(data.length==88244&&data[0]=='R',"wave");
                            ByteBuffer b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
                            b.position(44);double sum=0,energy=0;
                            for(int t=0;t<44100;t++){
                                int ref=(int)(14000*Math.sin(2*Math.PI*440*t/44100));
                                double diff=b.getShort()-ref;sum+=diff*diff;energy+=ref*ref;
                            }
                            double rms=Math.sqrt(sum/energy);
                            want(rms<0.04,"RMS "+rms);result.putString(sound.name,"44100 frames, relative RMS "+rms);
                        }finally{wav.delete();}
                    }
                }
                Managed m=new Managed(Managed.read(c.scripts.get(0),16*UnityFile.MB));
                want(m.translated==3&&m.skipped==0,"Mono");
                result.putString("Mono","3 of 3 methods");
                byte[] raw=Managed.read(c.scripts.get(1),UnityFile.MB);
                for(byte[] pdb:new byte[][]{fixture("Beacon.pdb"),PortableSources.insideDll(fixture("Embedded.dll"))})
                    want(Arrays.equals(raw,new PortableSources(pdb).extract(0)),"embedded source");
                result.putString("CSharp","both PDB variants byte identical");
                for(String compiler:new String[]{"RangeMath.dll","RangeRoslyn.dll"}){
                    Managed flow=new Managed(fixture(compiler));
                    want(flow.translated==8&&flow.skipped==0,compiler);
                    result.putString(compiler,"8 restored, 0 skipped");
                }
                PortableSources refs=new PortableSources(fixture("RangeRoslyn.pdb"));
                byte[] user=fixture("RangeMath.cs");
                want(refs.reference(0).matches(user),"document hash");user[0]^=1;
                want(!refs.reference(0).matches(user),"modified document");
                result.putString("PDB","matched original, rejected altered copy");
                for(String version:new String[]{"29","31"}){
                    Il2CppIndex index=new Il2CppIndex(fixture(version+"/global-metadata.dat"));
                    Il2CppIndex.Report report=index.report(index.assemblies.get(0));
                    want(report.fields==1&&report.methods==3&&report.text.toString().contains("Sign(value)"),"IL2CPP");
                    String decl=index.declarations(index.assemblies.get(0)).text.toString();
                    want(decl.contains("System.Int32 Level(System.Int32 x, System.Int32 y);")&&decl.contains("System.String Title();"),"IL2CPP types");
                    result.putString("Metadata"+version,"synthetic tables, 1 field, 3 methods");
                }
            }finally{zip.delete();}
            File samples=File.createTempFile("recovery-",".zip",dir);
            File output=File.createTempFile("saved-",".zip",dir);
            try(Catalog c=new Catalog(dir)){
                Files.write(samples.toPath(),fixture("Recovery.zip"));
                c.local(samples);c.scan((i,j,k)->{});
                CSharpArchive bag=new CSharpArchive();bag.write(output,c.scripts);
                want(bag.files==2&&bag.embedded==2&&bag.matched==1&&bag.missing==0&&bag.errors==0,"sources");
                want(bag.reports==2&&bag.assemblies==3&&bag.translated==14&&bag.skipped==0,"coverage");
                try(ZipFile z=new ZipFile(output)){
                    want(z.size()==10&&z.getEntry("README.txt")!=null,"ZIP entries");
                    want(z.getEntry("il2cpp/8/Assembly-CSharp.structure.cs.txt")!=null,"IL2CPP declarations");
                    want(z.getEntry("embedded/5/Beacon.cs").getSize()==278,"PDB output");
                }
                result.putString("CSharpZip","10 entries, 2 local sources, 2 embedded, 1 match, 3 decompiled, 2 structure reports, 0 errors");
            }finally{samples.delete();output.delete();}
            File archive=File.createTempFile("qa-user-",".apk",dir);
            try{
                for(boolean unity:new boolean[]{false,true}){
                    try(java.util.zip.ZipOutputStream out=new java.util.zip.ZipOutputStream(new FileOutputStream(archive))){
                        out.putNextEntry(new java.util.zip.ZipEntry("assets/debug/Assembly-CSharp.dll"));
                        out.write(fixture("RangeMath.dll"));out.closeEntry();
                        if(unity){
                            out.putNextEntry(new java.util.zip.ZipEntry("assets/bin/Data/Managed/Metadata/global-metadata.dat"));
                            out.write(fixture("31/global-metadata.dat"));out.closeEntry();
                        }
                    }
                    try(Catalog catalog=new Catalog(dir)){
                        catalog.local(archive);
                        boolean rejected=false;
                        try{catalog.scan((i,j,k)->{});}
                        catch(IOException e){
                            if(unity||!e.getMessage().contains("Unity"))throw e;
                            rejected=true;
                        }
                        want(rejected!=unity,"Unity recognition");
                        if(unity)want(catalog.scripts.size()==2,"extra DLL folder");
                    }
                }
                result.putString("Recognition","metadata + debug DLL accepted, unrelated APK with same DLL rejected");
            }finally{archive.delete();}
            for(String abi:new String[]{"arm64-v8a","armeabi-v7a","x86","x86_64"}){
                File example=File.createTempFile("elf-",".zip",dir);
                File outputElf=File.createTempFile("table-",".zip",dir);
                try(Catalog c=new Catalog(dir)){
                    Files.write(example.toPath(),fixture("Types-"+abi+".zip"));
                    c.local(example);c.scan((i,j,k)->{});
                    Il2CppIndex ii=new Il2CppIndex(Managed.read(c.scripts.get(0),UnityFile.MB));
                    ii.attach(c);
                    Il2CppIndex.Report report=ii.declarations(ii.assemblies.get(0));
                    want(report.fromElf==10&&report.unknown==0,"ELF "+abi+" "+ii.note);
                    want(report.text.toString().contains("Example<System.String, System.Int32[]> Holder;"),"ELF generic");
                    CSharpArchive bag=new CSharpArchive(null,c);
                    bag.write(outputElf,c.scripts);
                    want(bag.errors==0&&bag.fromElf==10,"ELF ZIP");
                    result.putString("ELF-"+abi,"10 positions incl. nested generic, matrix and ref, no DLL");
                    if(abi.equals("arm64-v8a"))result.putString("ElfZIP",android.util.Base64.encodeToString(Files.readAllBytes(outputElf.toPath()),android.util.Base64.NO_WRAP));
                }finally{example.delete();outputElf.delete();}
            }
            try(MonoClient client=new MonoClient(getTargetContext())){
                byte[] dll=fixture("Complex.dll");
                String source=new String(client.analyze(dll,ManagedBackend.CODE),"UTF-8");
                for(String s:new String[]{"await Task.Yield()", "public U Echo<U>", "Dictionary<string, List<T[]>>", "catch (DivideByZeroException)", "catch (ArgumentException)","ref int value"})
                    want(source.contains(s),"ILSpy missing "+s);
                result.putString("ILSpy","async/await, generics, ref, both catch blocks, "+source.length()+" chars");
                for(String v:new String[]{"RangeMath.dll","RangeRoslyn.dll"}){
                    String outputCode=new String(client.analyze(fixture(v),ManagedBackend.CODE),"UTF-8");
                    want(outputCode.contains("int Clamp(")&&outputCode.contains("int Sum(")&&outputCode.contains("int Category("),v+" ILSpy");
                    result.putString("ILSpy-"+v,"Clamp, Sum, Category found");
                }
                try{client.analyze(new byte[90],ManagedBackend.CODE);throw new AssertionError("invalid PE accepted");}
                catch(IOException bad){want(bad.getMessage().startsWith("BadImageFormatException ")||bad.getMessage().startsWith("MetadataFileNotSupportedException "),bad.getMessage());}
                result.putString("InvalidPE","rejected");
                SignatureMap map=new SignatureMap("Complex.dll",client.analyze(dll,ManagedBackend.SIGNATURES));
                for(String v:new String[]{"29","31"}){
                    Il2CppIndex ii=new Il2CppIndex(fixture("complex"+v+"/global-metadata.dat"));
                    Il2CppIndex.Assembly image=ii.assemblies.get(0);
                    Il2CppIndex.Report rep=ii.declarations(image,map);
                    want(ii.declarations(image).unknown==10&&rep.unknown==0&&rep.supplemented==10,"supplement");
                    want(rep.text.toString().contains("System.Int32[,] Grid")&&rep.text.toString().contains("System.Int32& value"),"types");
                    result.putString("Types"+v,"2 fields, 5 parameters, 3 returns from companion DLL, 0 unknown");
                }
                Il2CppIndex.Report monoTree=map.tree();
                want(monoTree.parts.size()==2&&monoTree.text.toString().contains("Total(System.Int32& value"),"Mono type tree");
                result.putString("MonoTree","Complex and generated nested type");
                for(String version:new String[]{"29","31"}){
                    File src=File.createTempFile("proj-src-",".zip",dir);
                    File dst=File.createTempFile("proj-out-",".zip",dir);
                    try(Catalog c=new Catalog(dir)){
                        Files.write(src.toPath(),fixture("Project"+version+".zip"));
                        c.local(src);c.scan((a,b,x)->{});
                        CSharpArchive project=new CSharpArchive(client,c);project.project(dst,c.scripts);
                        want(project.full==1&&project.errors==0&&project.classes==7&&project.bases==1&&
                             project.properties==1&&project.enums==1&&project.values==3&&project.contracts==1,"type model");
                        want(project.matched==1&&project.embedded==1&&project.unresolved==0&&project.hints==11&&project.calls==1&&project.loops==1&&project.names==1&&project.constructors==1&&project.vectors==12,"project content");
                        try(ZipFile bag=new ZipFile(dst)){
                            want(project.workspace.files==11&&project.workspace.links==2&&project.workspace.missing==0&&
                                project.workspace.version&&project.workspace.packages&&project.workspace.scenes==1,"Unity backup");
                            want(bag.getEntry("UnityProject/Assets/Scenes/Room.unity")!=null&&
                                bag.getEntry("Analysis/ARM64/Module1.cs")!=null&&bag.getEntry("LINKS.tsv")!=null&&bag.getEntry("Review/Atlas.Review.sln")!=null&&bag.getEntry("Review/Atlas.Review.csproj")!=null&&bag.getEntry("Analysis/Contracts/Module1.cs")!=null,"0.23 output");
                            want(bag.getEntry("INDEX.tsv")!=null&&bag.getEntry("Sources/Embedded/Beacon.cs")!=null,"project layout");
                            want(bag.getEntry("Sources/Local/Assets/Scripts/RangeMath.cs")!=null,"project path");
                            boolean ok=false;
                            for(java.util.zip.ZipEntry e:Collections.list(bag.entries())){
                                if(!e.getName().endsWith("/Counter.cs.txt"))continue;
                                try(DataInputStream in=new DataInputStream(bag.getInputStream(e))){
                                    byte[] part=new byte[(int)e.getSize()];in.readFully(part);
                                    String text=new String(part,"UTF-8");
                                    ok=text.contains("BaseCounter, Atlas.Sample.IReadable")&&text.contains("Value { get; set; }")&&
                                       text.contains("return y + x;")&&text.contains("return 42;");
                                }
                            }
                            want(ok,"Counter declaration");
                        }
                        result.putString("Project"+version,"PASS 7 types, base + interface, property, 3 enum values, 11 methods including counted loop and method call, 12 vectors, 11 files, 2 GUID links, 1 PDB match, 1 embedded, 1 DLL");
                        if(version.equals("31"))result.putString("ProjectZIP",android.util.Base64.encodeToString(Files.readAllBytes(dst.toPath()),android.util.Base64.NO_WRAP));
                    }finally{src.delete();dst.delete();}
                }
                File sample=File.createTempFile("types-",".zip",dir);
                File saved=File.createTempFile("results-",".zip",dir);
                try(Catalog c=new Catalog(dir)){
                    Files.write(sample.toPath(),fixture("Types.zip"));c.local(sample);c.scan((i,j,k)->{});
                    CSharpArchive bag=new CSharpArchive(client);bag.write(saved,c.scripts);
                    want(bag.full==1&&bag.signatureCount==10&&bag.unresolved==0&&bag.errors==0,"archive signatures");
                    result.putString("ILSpyZIP","1 DLL, 10 signatures, 0 errors");
                    result.putString("DemoZIP",android.util.Base64.encodeToString(Files.readAllBytes(saved.toPath()),android.util.Base64.NO_WRAP));
                }finally{sample.delete();saved.delete();}
            }
            result.putString("status","PASS");finish(Activity.RESULT_OK,result);
        }catch(Throwable e){
            result.putString("error",android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,result);
        }
    }
}
