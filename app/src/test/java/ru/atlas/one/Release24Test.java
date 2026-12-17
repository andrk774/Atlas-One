package ru.atlas.one;
import java.io.*;
import org.junit.Test;
import static org.junit.Assert.*;
import ru.reliz.AbiChoice;
public class Release24Test {
    @Test public void abiHints(){
        String[] supported={"arm64-v8a","armeabi-v7a"};
        assertEquals(0,AbiChoice.rank("Atlas-One-arm64-v8a.apk",supported));
        assertEquals(1,AbiChoice.rank("Atlas_armeabi-v7a.apk",supported));
        assertEquals(10,AbiChoice.rank("Atlas-universal.apk",supported));
        assertEquals(20,AbiChoice.rank("Atlas.apk",supported));
        assertEquals(30,AbiChoice.rank("Atlas-x86_64.apk",supported));
        assertEquals(100,AbiChoice.rank("Atlas-arm64.apk.sha256",supported));
    }
    @Test public void actionSearch(){
        assertTrue(QuickAction.HOME.matches("умный   MQTT"));
        assertTrue(QuickAction.CAMERA.matches("ФОТО ии"));
        assertFalse(QuickAction.TRAFFIC.matches("разрешения"));
        assertFalse(Dashboard.anyVisible(new boolean[]{false,false}));
        assertTrue(Dashboard.anyVisible(new boolean[]{false,true}));
    }
    @Test public void audioPacket()throws Exception{
        byte[] buffer=new byte[8];
        assertEquals(2,PlaybackPipe.read(new DataInputStream(new ByteArrayInputStream(new byte[]{0,2,3,4})),buffer));
        assertEquals(4,buffer[1]);
        for(int size:new int[]{1,8,10,65535}){
            byte[] data={ (byte)(size>>8),(byte)size,1,2 };
            try{PlaybackPipe.read(new DataInputStream(new ByteArrayInputStream(data)),buffer);fail();}
            catch(IOException expected){}
        }
    }
    @Test public void jpegQualityRespondsToDelay(){
        assertEquals(55,PlaybackPipe.quality(60,120,10,68));
        assertEquals(38,PlaybackPipe.quality(40,140,10,68));
        assertEquals(68,PlaybackPipe.quality(68,20,10,68));
        assertEquals(56,PlaybackPipe.quality(55,20,10,68));
    }
    @Test public void bothQrVersions()throws Exception{
        String suffix="|192.168.1.30|8201|"+String.join("",java.util.Collections.nCopies(64,"c"))+"|"+String.join("",java.util.Collections.nCopies(48,"b"));
        for(String format:new String[]{"ATLAS15","ATLAS24"})assertEquals(format,Peer.invite(format+suffix)[0]);
        try{Peer.invite("ATLAS25"+suffix);fail();}catch(IOException expected){}
    }
}
