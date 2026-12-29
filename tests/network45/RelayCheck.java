package ru.atlas.one.net;

import java.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public final class RelayCheck implements Relay.Endpoint {
    final BlockingQueue<byte[]> replies=new LinkedBlockingQueue<>();
    int protectedSockets;
    public boolean protect(Socket s){protectedSockets++;return !s.isConnected();}
    public boolean protect(DatagramSocket s){protectedSockets++;return !s.isConnected();}
    public void emit(byte[] frame){replies.add(frame);}
    public static void main(String[] args)throws Exception{new RelayCheck().test(args[0]);}
    static void require(boolean valid){if(!valid)throw new AssertionError("Relay check failed");}
    byte[] next()throws Exception{
        byte[] bytes=replies.poll(2500,TimeUnit.MILLISECONDS);require(bytes!=null);
        Packet p=Packet.parse(bytes);require(p!=null);
        require(Frames.checksum(bytes,0,20,0)==0);
        require(Frames.checksum(bytes,12,bytes.length,p.protocol+bytes.length-p.transport)==0);
        return bytes;
    }
    void test(String path)throws Exception{
        InetAddress localhost=InetAddress.getByName("127.0.0.1"),app=InetAddress.getByName("192.0.2.1");
        byte[] data={9,8,7,6,5},empty={};
        Trace trace=new Trace("test",false,"test");
        try(ServerSocket server=new ServerSocket(0,1,localhost);
            DatagramSocket udp=new DatagramSocket(0,localhost);
            DatagramSocket banned=new DatagramSocket(0,localhost);
            Relay relay=new Relay(this,new Rules("example.org",""+banned.getLocalPort(),false,"0"),trace)){
            FutureTask<Void> task=new FutureTask<>(()->{relay.loop();return null;});
            Thread worker=new Thread(task);worker.setDaemon(true);worker.start();
            try{
                relay.offer(Frames.make(app,localhost,12345,banned.getLocalPort(),17,0,0,0,data));
                banned.setSoTimeout(200);
                DatagramPacket d=new DatagramPacket(new byte[64],64);
                try{banned.receive(d);throw new AssertionError("denied data sent");}catch(SocketTimeoutException ok){}
                relay.offer(Frames.make(app,localhost,12346,udp.getLocalPort(),17,0,0,0,data));
                udp.setSoTimeout(2500);udp.receive(d);require(d.getLength()==5);
                udp.send(d);
                byte[] b=next();require(Arrays.equals(Arrays.copyOfRange(b,28,b.length),data));
                System.out.println("UDP echo + deny OK");
                int port=server.getLocalPort();server.setSoTimeout(2500);
                relay.offer(Frames.make(app,localhost,12347,port,6,0xfffffffeL,0,2,empty));
                try(Socket serverSide=server.accept()){
                    serverSide.setSoTimeout(2500);
                    Packet syn=Packet.parse(next());require(syn.flags==18&&syn.ack==0xffffffffL);
                    relay.offer(Frames.make(app,localhost,12347,port,6,syn.ack,syn.seq+1,16,empty));
                    relay.offer(Frames.make(app,localhost,12347,port,6,syn.ack,syn.seq+1,24,data));
                    require(Packet.parse(next()).ack==4);
                    byte[] received=new byte[5];new DataInputStream(serverSide.getInputStream()).readFully(received);
                    require(Arrays.equals(data,received));
                    serverSide.getOutputStream().write(received);byte[] ret=next();
                    require(Arrays.equals(Arrays.copyOfRange(ret,40,ret.length),data));
                    serverSide.shutdownOutput();Packet fin=Packet.parse(next());require(fin.flags==17);
                    relay.offer(Frames.make(app,localhost,12347,port,6,4,fin.seq+1,17,empty));
                    require(Packet.parse(next()).ack==5);
                    require(serverSide.getInputStream().read()==-1);
                    System.out.println("TCP handshake + echo + sequence wrap + FIN OK");
                }
            }finally{relay.stop();task.get(3,TimeUnit.SECONDS);}
        }
        require(trace.blocked==1&&trace.errors==0&&protectedSockets==2);
        for(boolean ng:new boolean[]{false,true})try(FileOutputStream out=new FileOutputStream(path+(ng?".pcapng":".pcap"))){
            Pcap.write(out,trace.snapshot(),ng);
        }
        System.out.println(trace.report());
    }
}
