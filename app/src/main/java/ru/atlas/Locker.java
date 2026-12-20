package ru.atlas;
import android.app.*;
import android.hardware.biometrics.BiometricPrompt;
import android.hardware.fingerprint.FingerprintManager;
import android.os.*;
import android.security.keystore.*;
import java.io.*;
import java.security.KeyStore;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

final class Locker {
    static final int MAX=8<<20;
    static final String ALIAS="atlas-private-v1";
    static void open(FilesActivity h,File source){
        File dir=new File(h.getNoBackupFilesDir(),"locker");
        if(!dir.isDirectory()&&!dir.mkdir()){h.toast("Папка недоступна");return;}
        if(source!=null){
            if(!source.isFile()||source.length()>MAX){h.toast("Выберите файл до 8 МиБ");return;}
            h.confirm("Зашифровать копию?",source.getName()+"\nОригинал останется на месте. Копия может стать недоступной после изменения биометрии или удаления приложения.","Далее",()->auth(h,dir,source,true));
            return;
        }
        File[] files=dir.listFiles(f->f.getName().endsWith(".enc"));
        if(files==null||files.length==0){h.toast("У файла до 8 МиБ нажмите ⋮ → Копия в защищённую папку");return;}
        Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());
        String[] labels=new String[files.length];
        for(int i=0;i<labels.length;i++)labels[i]="№ "+(i+1)+" • "+android.text.format.DateFormat.format("dd.MM.yyyy HH:mm:ss",files[i].lastModified())+" • "+Ops.size(files[i].length());
        h.choose("Зашифрованные копии",labels,i->auth(h,dir,files[i],false));
    }
    static void auth(FilesActivity h,File dir,File file,boolean encrypt){
        try{
            KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
            if(!ks.containsAlias(ALIAS)){
                if(!encrypt)throw new IOException("Ключ недоступен");
                KeyGenerator gen=KeyGenerator.getInstance("AES","AndroidKeyStore");
                gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(256).setBlockModes("GCM").setEncryptionPaddings("NoPadding").setUserAuthenticationRequired(true).build());
                gen.generateKey();
            }
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            if(encrypt)cipher.init(Cipher.ENCRYPT_MODE,ks.getKey(ALIAS,null));
            else{
                byte[] iv=new byte[12];try(DataInputStream in=new DataInputStream(new FileInputStream(file))){in.readFully(iv);}
                cipher.init(Cipher.DECRYPT_MODE,ks.getKey(ALIAS,null),new GCMParameterSpec(128,iv));
            }
            Runnable next=()->h.task("Защищённая папка",()->{
                ByteArrayOutputStream buffer=new ByteArrayOutputStream();
                if(encrypt)new DataOutputStream(buffer).writeUTF(file.getName());
                try(DataInputStream in=new DataInputStream(new FileInputStream(file))){
                    if(!encrypt)in.readFully(new byte[12]);
                    Ops.pipe(in,buffer,encrypt?MAX:MAX+1024);
                }
                byte[] result=cipher.doFinal(buffer.toByteArray());
                if(encrypt){
                    File tmp=File.createTempFile("copy",".part",dir);
                    try{
                        try(FileOutputStream out=new FileOutputStream(tmp)){out.write(cipher.getIV());out.write(result);}
                        Ops.move(tmp,Ops.child(dir,UUID.randomUUID()+".enc"));
                    }finally{tmp.delete();}
                    return null;
                }
                return result;
            },data->{
                if(encrypt){h.toast("Копия зашифрована");return;}
                try{
                    DataInputStream in=new DataInputStream(new ByteArrayInputStream(data));String name=Ops.name(in.readUTF());
                    h.choose(name,new String[]{"Извлечь в "+h.dir,"Удалить копию"},n->{
                        if(n==1){h.confirm("Удалить зашифрованную копию?",name,"Удалить",()->h.toast(file.delete()?"Удалено":"Ошибка удаления"));return;}
                        h.task("Извлечение",()->{
                            File dest=Ops.child(h.dir,name),tmp=File.createTempFile(".copy",".tmp",h.dir);
                            try{
                                try(FileOutputStream out=new FileOutputStream(tmp)){Ops.pipe(in,out,MAX);}
                                Ops.move(tmp,dest);
                            }finally{tmp.delete();Arrays.fill(data,(byte)0);}
                            return true;
                        },ok->h.go(h.dir));
                    });
                }catch(IOException ex){h.error(ex);}
            });
            CancellationSignal signal=new CancellationSignal();
            if(Build.VERSION.SDK_INT>=28){
                new BiometricPrompt.Builder(h).setTitle("Защищённая папка").setNegativeButton("Отмена",h.getMainExecutor(),(d,i)->signal.cancel()).build()
                    .authenticate(new BiometricPrompt.CryptoObject(cipher),signal,h.getMainExecutor(),new BiometricPrompt.AuthenticationCallback(){
                        public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r){if(!h.isDestroyed())next.run();}
                        public void onAuthenticationError(int e,CharSequence msg){h.toast(msg.toString());}
                    });
            }else{
                legacyFingerprint(h,cipher,next,signal);
            }
        }catch(Exception ex){h.toast("Нужна настроенная биометрия и действующий ключ Android Keystore");}
    }

    // API 26–27 only. BiometricPrompt is used from Android 9 onward.
    @SuppressWarnings("deprecation")
    private static void legacyFingerprint(FilesActivity h,Cipher cipher,Runnable next,CancellationSignal signal) {
                AlertDialog dialog=new ru.tools.FieldDialog(h).setTitle("Приложите палец к датчику").setNegativeButton("Отмена",null).show();
                dialog.setOnDismissListener(d->signal.cancel());
                h.getSystemService(FingerprintManager.class).authenticate(new FingerprintManager.CryptoObject(cipher),signal,0,new FingerprintManager.AuthenticationCallback(){
                    public void onAuthenticationSucceeded(FingerprintManager.AuthenticationResult r){dialog.dismiss();if(!h.isDestroyed())next.run();}
                    public void onAuthenticationError(int e,CharSequence msg){dialog.dismiss();h.toast(msg.toString());}
                },null);
    }
}
