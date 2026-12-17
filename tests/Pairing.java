package ru.torrent;

import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import static java.nio.charset.StandardCharsets.UTF_8;

public class Pairing {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        String key=Channel.key();
        Channel sender=new Channel(key),receiver=new Channel(key);
        byte[] challenge=Channel.random(24);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        sender.send(new DataOutputStream(bytes),challenge,false,"list private test data");
        byte[] packet=bytes.toByteArray();
        check(!new String(packet,UTF_8).contains("private"));
        for(int i=0;i<4;i++){
            byte[] data=packet.clone();if(i==3)data[20]^=1;
            Channel target=i==1?new Channel(Channel.key()):receiver;
            try{
                target.read(new DataInputStream(new ByteArrayInputStream(data)),i==2?Channel.random(24):challenge,i==0);
                throw new AssertionError();
            }catch(java.security.GeneralSecurityException expected){}
        }
        System.out.println("PASS request rejects reflection, invalid key, old challenge, altered ciphertext");
        InetAddress local=InetAddress.getByName("127.0.0.1");
        try(ServerSocket server=new ServerSocket(0,1,local)){
            server.setSoTimeout(4000);
            FutureTask<Boolean> job=new FutureTask<>(()->{
                try(Socket s=server.accept()){
                    s.setSoTimeout(4000);DataOutputStream out=new DataOutputStream(s.getOutputStream());
                    byte[] fresh=Channel.random(24);out.write(fresh);out.flush();
                    check("list".equals(receiver.read(new DataInputStream(s.getInputStream()),fresh,false)));
                    receiver.send(out,fresh,true,"Пример 65%");return true;
                }
            });
            new Thread(job).start();
            try(Socket s=new Socket(local,server.getLocalPort())){
                s.setSoTimeout(4000);
                DataInputStream in=new DataInputStream(s.getInputStream());byte[] fresh=new byte[24];in.readFully(fresh);
                sender.send(new DataOutputStream(s.getOutputStream()),fresh,false,"list");
                check(sender.read(in,fresh,true).equals("Пример 65%"));
            }
            check(job.get(5,TimeUnit.SECONDS));
        }
        System.out.println("PASS bidirectional encrypted queue message on 127.0.0.1");
    }
}
