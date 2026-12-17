package ru.torrent;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
import org.libtorrent4j.*;
public class Loopback {
    static SettingsPack local(int port){
        SettingsPack cfg=Engine.defaults();cfg.setEnableDht(false);cfg.setDhtBootstrapNodes("");
        cfg.setBoolean(org.libtorrent4j.swig.settings_pack.bool_types.allow_multiple_connections_per_ip.swigValue(),true);
        cfg.setInteger(org.libtorrent4j.swig.settings_pack.int_types.min_reconnect_time.swigValue(),1);
        cfg.listenInterfaces("127.0.0.1:"+port);return cfg;
    }
    public static void main(String[] args)throws Exception{
        File dir=new File(args[0]),source=new File(dir,"seed");
        byte[] raw=Files.readAllBytes(new File(dir,"test.torrent").toPath());
        Engine.Meta spec=Engine.parse(null,raw);
        System.out.println("Local sample: "+spec.id+" "+spec.name+" "+spec.bytes);
        int port=Integer.parseInt(args[1]);
        try(Engine seed=new Engine()){
            seed.start(spec,source,local(port));
            for(int i=0;i<100&&!seed.poll().done;i++){if(i%10==0){TorrentStatus s=seed.handle.status(true);System.out.println(s.state()+" flags="+s.flags().to_int()+" pause="+s.flags().and_(TorrentFlags.PAUSED).non_zero()+" progress="+s.progress()+" "+s.totalWantedDone()+" "+s.totalWanted()+" "+s.isSeeding()+" "+s.isFinished()+" "+s.hasMetadata());} Thread.sleep(100);}
            if(!seed.poll().done)throw new IOException("seed failed");
            for(String mode:new String[]{"torrent","magnet","resume"}){
                String url="magnet:?xt=urn:btih:"+spec.id+"&dn=Atlas";
                Engine.Meta item=!mode.equals("magnet")?Engine.parse(null,raw):Engine.parse(url,null);
                File output=new File(dir,mode);
                if(mode.equals("resume")){
                    Files.createDirectories(output.toPath());
                    byte[] part=Arrays.copyOf(Files.readAllBytes(new File(source,spec.name).toPath()),524288);
                    Files.write(new File(output,spec.name).toPath(),part);
                    try(Engine check=new Engine()){
                        check.start(Engine.parse(null,raw),output,local(0));
                        for(int n=0;n<80 && check.poll().have<part.length;n++)Thread.sleep(100);
                        Engine.Stats st=check.poll();
                        if(st.done||st.have!=part.length)throw new IOException("partial verification "+st.have);
                        System.out.println("PASS verified 524288 bytes without a peer before restart");
                    }
                }
                try(Engine leecher=new Engine()){
                    leecher.start(item,output,local(0));
                    for(int i=0;i<150;i++){
                        Engine.Stats s=leecher.poll();
                        if(i%10==0){
                            System.out.println(mode+" "+s.caption+" "+s.have+"/"+s.total);
                            leecher.handle.swig().connect_peer(new TcpEndpoint("127.0.0.1",port).swig());
                        }
                        if(s.done)break;
                        Thread.sleep(100);
                    }
                    if(!leecher.poll().done)throw new IOException("incomplete "+mode);
                }
                if(!Arrays.equals(Files.readAllBytes(new File(source,spec.name).toPath()),Files.readAllBytes(new File(output,spec.name).toPath())))throw new IOException("content");
                System.out.println("PASS "+mode+" byte comparison");
            }
        }
    }
}
