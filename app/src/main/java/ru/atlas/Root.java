package ru.atlas;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;

final class Root {
    // No user-defined commands. Use Android's system utilities and quote each path as a single argument.
    static String path(File file)throws IOException{
        String p=file.getAbsolutePath();
        if(!p.startsWith("/")||p.contains("/../")||p.endsWith("/..")||p.indexOf('\0')>=0||p.matches("(?s)^/(proc|sys|dev)(/.*)?$"))
            throw new IOException("Служебная файловая система недоступна");
        return "'"+p.replace("'","'\\''")+"'";
    }
    static void run(String command,OutputStream out,long max,int seconds)throws IOException{
        Process p;
        try{p=new ProcessBuilder("su","-c",command).redirectError(new File("/dev/null")).start();}
        catch(IOException e){throw new IOException("su не найден. Требуется устройство с настроенным root");}
        ScheduledExecutorService guard=Executors.newSingleThreadScheduledExecutor();
        guard.schedule(()->p.destroyForcibly(),seconds,TimeUnit.SECONDS);
        try(InputStream in=p.getInputStream()){
            p.getOutputStream().close();Ops.pipe(in,out,max);
            if(!p.waitFor(5,TimeUnit.SECONDS)||p.exitValue()!=0)throw new IOException("Нет разрешения root или каталог недоступен");
        }catch(InterruptedException e){throw new InterruptedIOException("Отменено");}
        finally{guard.shutdownNow();p.destroy();}
    }
    static void verify()throws IOException{
        ByteArrayOutputStream result=new ByteArrayOutputStream();run("/system/bin/id -u",result,64,60);
        if(!result.toString("UTF-8").trim().equals("0"))throw new IOException("Root не предоставлен");
    }
    static List<File> list(File dir,Set<String> folders)throws IOException{
        String arg=path(dir);
        String find="/system/bin/find "+arg+" -mindepth 1 -maxdepth 1 ";
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        run("[ -d "+arg+" ] && [ ! -L "+arg+" ] && "+find+"-type d -print0 && printf '\\000' && "+find+"-type f -print0",out,8000000,45);
        boolean folder=true;List<File> result=new ArrayList<>();
        for(String value:out.toString("UTF-8").split("\0",-1)){
            if(value.isEmpty()){folder=false;continue;}
            File f=new File(value);if(!dir.equals(f.getParentFile()))continue;
            if(folder)folders.add(f.getPath());result.add(f);
        }
        return result;
    }
    static void export(File src,File dst)throws IOException{
        String target=path(src);
        File temp=File.createTempFile(".root-",".part",dst.getParentFile());
        try{
            try(OutputStream out=new FileOutputStream(temp)){
                run("[ -f "+target+" ] && [ ! -L "+target+" ] && /system/bin/cat "+target,out,
                    Math.max(0,temp.getUsableSpace()-(16L<<20)),300);
            }
            Ops.move(temp,dst);
        }finally{temp.delete();}
    }
}
