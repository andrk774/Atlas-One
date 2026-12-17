package ru.paket;
import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
public class Check extends Activity {
    public void onCreate(Bundle state){super.onCreate(state);new Thread(this::probe).start();}
    private void probe(){
        try{
            Log.i("AtlasProbe","start API "+android.os.Build.VERSION.SDK_INT);
            File inFile=File.createTempFile("test",".apk",getCacheDir());
            try(InputStream in=getAssets().open("demo.bin");OutputStream out=new FileOutputStream(inFile)){
                byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);
            }
            ApkProject p=new ApkProject(new ApkIndex(inFile));
            String x=ManifestEditor.PATH;
            p.edit(x,p.text(x).replace("Demo","Новый заголовок").replace("original","changed").replace("versionCode=\"1\"","versionCode=\"2\""));
            Log.i("AtlasProbe","PASS manifest");
            String smali=p.code("classes.dex","demo.atlas.sample.Answer",false,getCacheDir());
            p.edit(smali,p.text(smali).replace("0x15","0x2a"));
            Log.i("AtlasProbe","PASS Smali");
            String name=p.code("classes.dex","demo.atlas.sample.Welcome",true,getCacheDir());
            p.edit(name,p.text(name).replace("First","Second"));
            Log.i("AtlasProbe","PASS Java");
            if(p.count()!=3)throw new IOException("Missing edit");
            File result=LocalSigner.build(p,getCacheDir());
            Files.copy(result.toPath(),new File(getExternalFilesDir(null),"edited.apk").toPath(),StandardCopyOption.REPLACE_EXISTING);
            Log.i("AtlasProbe","PASS signed and verified");
        }catch(Throwable e){Log.e("AtlasProbe","FAIL compiler",e);}
        Log.i("AtlasProbe","end");
    }
}
