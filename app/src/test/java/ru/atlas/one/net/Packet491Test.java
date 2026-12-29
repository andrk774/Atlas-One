package ru.atlas.one.net;

import java.net.InetAddress;
import java.nio.ByteBuffer;
import org.junit.Test;
import static org.junit.Assert.*;

public class Packet491Test {
    private static byte[] tcp(int port,byte[] data){
        InetAddress loop=InetAddress.getLoopbackAddress();
        return Frames.make(loop,loop,55100,port,6,1,2,24,data);
    }
    @Test public void tcpQuestionCannotBorrowDataFromNextMessage(){
        byte[] data={0,19,0,1,1,0,0,1,0,0,0,0,0,0,1,'x',0,0,1,0,1};
        assertEquals("x",Packet.parse(tcp(53,data)).name);
        data[1]=12;
        assertEquals("",Packet.parse(tcp(53,data)).name);
    }
    @Test public void sniMustFitInDeclaredServerNameList(){
        ByteBuffer b=ByteBuffer.allocate(62);
        b.put((byte)22).putShort((short)0x303).putShort((short)57).putInt(0x01000035).putShort((short)0x303);
        b.position(43);b.put((byte)0).putShort((short)2).putShort((short)0x1301).put((byte)1).put((byte)0);
        b.putShort((short)10).putShort((short)0).putShort((short)6).putShort((short)4)
            .put((byte)0).putShort((short)1).put((byte)'x');
        assertEquals("x",Packet.parse(tcp(443,b.array())).name);
        b.putShort(56,(short)2);
        assertEquals("",Packet.parse(tcp(443,b.array())).name);
    }
}
