package ru.torrent;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.libtorrent4j.*;

public class Transfers {
    static void check(boolean truth,String message){if(!truth)throw new AssertionError(message);}
    static void waitComplete(Engine e)throws Exception{
        for(int i=0;i<120;i++){if(e.poll().done)return;Thread.sleep(100);}
        throw new AssertionError("seed failed");
    }
    public static void main(String[] argv)throws Exception{
        File root=new File(argv[0]);int port=Integer.parseInt(argv[1]);
        File base=new File(root,"seed");
        byte[] data=Files.readAllBytes(new File(root,"both.torrent").toPath());
        Engine.Meta m=Engine.parse(null,data);
        byte[] content=new byte[1200000];new Random(45).nextBytes(content);
        byte[] created=TorrentMaker.make("проба.mp4",new ByteArrayInputStream(content));
        File user=new File(root,"user");user.mkdirs();Files.write(new File(user,"проба.mp4").toPath(),content);
        Engine.Meta handmade=Engine.parse(null,created);
        check(handmade.bytes==content.length,"length");
        try(Engine validator=new Engine()){
            validator.start(handmade,user,Loopback.local(0),"",false,true);waitComplete(validator);
            System.out.println("PASS created torrent verified all pieces and entered seeding state");
        }
        try(Engine limit=new Engine()){
            limit.cap=10;
            try{limit.start(Engine.parse(null,data),new File(root,"limited"),Loopback.local(0),"",false,false);throw new AssertionError("cap");}
            catch(IOException expected){check(expected.getMessage().contains("RSS"),"rss limit");}
            System.out.println("PASS RSS size limit refused before payload");
        }
        try(Engine seed=new Engine();Engine one=new Engine();Engine two=new Engine()){
            seed.start(m,base,Loopback.local(port),"",false,true);waitComplete(seed);
            File a=new File(root,"a"),b=new File(root,"b");
            one.start(Engine.parse(null,data),a,Loopback.local(0),"10",true,false);
            two.start(Engine.parse("magnet:?xt=urn:btih:"+m.id,null),b,Loopback.local(0),"01",false,false);
            one.limits(310000,170000);check(one.handle.getDownloadLimit()==310000&&one.handle.getUploadLimit()==170000,"rate");
            one.limits(0,0);check(one.handle.getDownloadLimit()<=0&&one.handle.getUploadLimit()<=0,"reset");
            System.out.println("PASS handle limits and reset");
            boolean read=false;
            for(int i=0;i<260;i++){
                Engine.Stats x=one.poll(),y=two.poll();
                if(i%10==0){
                    if(!x.done)one.handle.swig().connect_peer(new TcpEndpoint("127.0.0.1",port).swig());
                    if(!y.done)two.handle.swig().connect_peer(new TcpEndpoint("127.0.0.1",port).swig());
                    System.out.println(x.caption+" "+x.have+"/"+x.total+"   "+y.caption+" "+y.have+"/"+y.total);
                }
                if(one.ready(0))read=true;
                if(x.done&&y.done)break;
                Thread.sleep(100);
            }
            check(one.poll().done&&two.poll().done&&read,"complete");
            check(one.poll().total==524288&&two.poll().total==524288,"wanted bytes");
            check(!one.ready(45)&&!two.ready(6),"unselected pieces not received");
            check(one.handle.filePriority(1)==Priority.IGNORE&&two.handle.filePriority(0)==Priority.IGNORE,"skipped");
            check(Arrays.equals(Files.readAllBytes(new File(base,"Album/A.mp4").toPath()),Files.readAllBytes(new File(a,"Album/A.mp4").toPath())),"A");
            check(Arrays.equals(Files.readAllBytes(new File(base,"Album/B.bin").toPath()),Files.readAllBytes(new File(b,"Album/B.bin").toPath())),"B");
            System.out.println("PASS two concurrent receivers, disjoint file selection over torrent and magnet, data identical");
        }
    }
}
