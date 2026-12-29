package ru.atlas.one.net;

import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.channels.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * One VPN interface, one selector owning the sockets. The only possible destinations
 * are those in packets from the app admitted by Android's VPN allow list.
 * No listening sockets, persistent payloads, TLS interception or remote proxy.
 */
final class Relay implements Closeable {
    interface Endpoint {
        boolean protect(Socket s);
        boolean protect(DatagramSocket s);
        void emit(byte[] frame)throws IOException;
    }
    private static final byte[] EMPTY={};
    private static final long MASK=0xffffffffL;
    private final Selector selector;
    private final Endpoint target;
    private final Rules rules;
    private final Trace trace;
    private final Map<String,Pipe> pipes=new HashMap<>();
    private final ArrayBlockingQueue<byte[]> input=new ArrayBlockingQueue<>(128);
    private final ByteBuffer scratch=ByteBuffer.allocate(65535);
    private long sweep;
    private volatile boolean stopping;
    private static long now(){return System.nanoTime()/1000000;}
    Relay(Endpoint target,Rules rules,Trace trace)throws IOException{
        this.target=target;this.rules=rules;this.trace=trace;
        selector=Selector.open();
    }
    void offer(byte[] frame){
        if(!input.offer(frame))trace.skipped();
        selector.wakeup();
    }
    void stop(){stopping=true;selector.wakeup();}
    void loop()throws IOException{
        while(!stopping){
            for(int n=0;n<48;n++){
                byte[] data=input.poll();if(data==null)break;
                accept(data);
            }
            if(input.isEmpty())selector.select(250);else selector.selectNow();
            Iterator<SelectionKey> keys=selector.selectedKeys().iterator();
            while(keys.hasNext()){
                SelectionKey key=keys.next();keys.remove();
                if(!key.isValid())continue;
                Pipe f=(Pipe)key.attachment();
                try{f.ready();}catch(IOException|RuntimeException ex){f.fail();}
            }
            long t=now();
            if(t-sweep>=1000){
                sweep=t;
                for(Pipe f:new ArrayList<>(pipes.values())){
                    if(t-f.touched>(f.udp?30000:!f.connected?12000:f.serverFin?15000:180000)){
                        if(f.udp||f.serverFin)f.close();else f.fail();
                    }
                }
            }
        }
    }
    @Override public void close()throws IOException{
        for(Pipe f:new ArrayList<>(pipes.values()))f.close();
        input.clear();selector.close();
    }
    private void send(byte[] b)throws IOException{
        target.emit(b);
        trace.add(Packet.parse(b),b,System.currentTimeMillis()*1000,Trace.IN,b.length,"");
    }
    private void reset(Packet p)throws IOException{
        if(p.protocol!=6||(p.flags&4)!=0)return;
        long ack=p.seq+(p.end-p.body)+((p.flags&3)!=0?1:0);
        send(Frames.reply(p,(p.flags&16)==0?0:p.ack,ack,20,EMPTY));
    }
    // Return DNS REFUSED to the local resolver instead of making it wait for a timeout.
    static byte[] refused(Packet p,byte[] frame){
        if(!p.dns||p.protocol!=17||p.dport!=53||p.name.isEmpty()||
                (frame[p.body+2]&0xf8)!=0||Packet.u16(frame,p.body+4)!=1)return null;
        int end=p.body+12;
        while(end<p.end&&frame[end]!=0)end+=(frame[end]&255)+1;
        if(end+5>p.end)return null;
        byte[] answer=Arrays.copyOfRange(frame,p.body,end+5);
        answer[2]=(byte)(0x80|(answer[2]&1));answer[3]=(byte)0x85;
        Arrays.fill(answer,6,12,(byte)0);
        return Frames.reply(p,0,0,0,answer);
    }
    private void accept(byte[] frame)throws IOException{
        Packet p=Packet.parse(frame);
        if(p==null||p.partial){trace.skipped();return;}
        boolean supported=!p.fragment&&(p.protocol==6||p.protocol==17)&&p.dport>0&&
                !p.dst.isMulticastAddress()&&!p.dst.isAnyLocalAddress()&&!p.dst.isLinkLocalAddress()&&
                !p.dst.getHostAddress().equals("255.255.255.255");
        String deny=supported?rules.deny(p):"Тип пакета не поддерживается";
        trace.add(p,frame,System.currentTimeMillis()*1000,Trace.OUT,frame.length,deny);
        if(!supported){trace.skipped();return;}
        String id=p.key();Pipe f=pipes.get(id);
        if(!deny.isEmpty()){
            if(f!=null)f.close();
            byte[] response=refused(p,frame);
            if(response!=null)send(response);else reset(p);
            return;
        }
        if(p.protocol==6){
            if((p.flags&4)!=0){if(f!=null)f.close();return;}
            if((p.flags&2)!=0&&f!=null&&f.first.seq!=p.seq){f.close();f=null;}
            if(f==null&&(p.flags&2)==0){reset(p);return;}
        }
        if(f==null){
            if(pipes.size()>=80){trace.skipped();reset(p);return;}
            f=new Pipe(p);pipes.put(id,f);
            try{f.open();}catch(IOException|RuntimeException bad){f.fail();return;}
        }
        try{f.push(frame,p);}catch(IOException|RuntimeException bad){f.fail();}
    }
    private final class Pipe {
        final Packet first;
        final boolean udp;
        final ByteBuffer tx;
        SelectableChannel channel;
        SelectionKey key;
        SocketChannel tcp;
        DatagramChannel datagram;
        long expected,next,acked,touched=now();
        int window;
        boolean connected,clientFin,serverFin,shutdown,synAck;
        Pipe(Packet p){
            first=p;udp=p.protocol==17;
            tx=udp?null:ByteBuffer.allocate(65536);
            expected=(p.seq+1)&MASK;
            acked=ThreadLocalRandom.current().nextInt()&MASK;
            next=acked+1&MASK;window=p.window;
        }
        void open()throws IOException{
            InetSocketAddress addr=new InetSocketAddress(first.dst,first.dport);
            if(udp){
                datagram=DatagramChannel.open();channel=datagram;channel.configureBlocking(false);
                if(!target.protect(datagram.socket()))throw new IOException("VPN protect");
                datagram.connect(addr);connected=true;
                key=channel.register(selector,SelectionKey.OP_READ,this);
            }else{
                tcp=SocketChannel.open();channel=tcp;channel.configureBlocking(false);
                if(!target.protect(tcp.socket()))throw new IOException("VPN protect");
                tcp.socket().setTcpNoDelay(true);
                connected=tcp.connect(addr);
                key=channel.register(selector,connected?0:SelectionKey.OP_CONNECT,this);
            }
        }
        void syn()throws IOException{
            send(Frames.reply(first,next-1,expected,18,EMPTY));
        }
        void push(byte[] frame,Packet p)throws IOException{
            touched=now();
            int n=p.end-p.body;
            if(udp){
                if(datagram.write(ByteBuffer.wrap(frame,p.body,n))!=n)trace.skipped();
                return;
            }
            if(!connected)return;
            if((p.flags&2)!=0){if(!synAck)syn();return;}
            if((p.flags&16)==0)return;
            if(((p.ack-acked)&MASK)<=((next-acked)&MASK)){acked=p.ack;window=p.window;}
            if(!synAck&&acked==next)synAck=true;
            if(n>0||(p.flags&1)!=0){
                if(p.seq==expected&&tx.remaining()>=n&&!clientFin){
                    tx.put(frame,p.body,n);expected=expected+n&MASK;
                    if((p.flags&1)!=0){clientFin=true;expected=expected+1&MASK;}
                    flush();
                }
                send(Frames.reply(first,next,expected,16,EMPTY));
            }
            if(serverFin&&clientFin&&acked==next&&shutdown)close();else interests();
        }
        void flush()throws IOException{
            if(tx.position()>0){tx.flip();tcp.write(tx);tx.compact();}
            if(clientFin&&!shutdown&&tx.position()==0){tcp.socket().shutdownOutput();shutdown=true;}
        }
        int room(){return window-(int)((next-acked)&MASK);}
        void interests(){
            int ops=tx.position()>0?SelectionKey.OP_WRITE:0;
            if(synAck&&!serverFin&&room()>0)ops|=SelectionKey.OP_READ;
            key.interestOps(ops);
        }
        void ready()throws IOException{
            touched=now();
            if(udp){
                scratch.clear();
                if(datagram.receive(scratch)!=null){
                    if(scratch.position()>(first.transport==20?1472:1452))trace.skipped();
                    else send(Frames.reply(first,0,0,0,Arrays.copyOf(scratch.array(),scratch.position())));
                }
                return;
            }
            if(key.isConnectable()){
                if(!tcp.finishConnect())return;
                connected=true;syn();interests();return;
            }
            if(key.isWritable())flush();
            if(key.isReadable()&&room()>0){
                scratch.clear();scratch.limit(Math.min(1320,room()));
                int n=tcp.read(scratch);
                if(n<0){
                    serverFin=true;send(Frames.reply(first,next,expected,17,EMPTY));next=next+1&MASK;
                }else if(n>0){
                    send(Frames.reply(first,next,expected,24,Arrays.copyOf(scratch.array(),n)));next=next+n&MASK;
                }
            }
            interests();
        }
        void fail()throws IOException{
            trace.error();close();
            if(!udp)send(Frames.reply(first,synAck?next:0,expected,20,EMPTY));
        }
        void close(){
            pipes.remove(first.key());if(key!=null)key.cancel();
            if(channel!=null)try{channel.close();}catch(IOException ignored){}
        }
    }
}
