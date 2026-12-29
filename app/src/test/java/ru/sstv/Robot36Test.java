package ru.sstv;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.Test;
import static org.junit.Assert.*;

public class Robot36Test {
    @Test public void wavCanReadProviderWithoutSkipAndOddMetadata()throws Exception{
        // 16 bit mono PCM, 1 frame, with a padded JUNK chunk larger than the read buffer.
        int junk=65537;
        ByteBuffer b=ByteBuffer.allocate(46+8+junk+1).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(0x46464952).putInt(b.capacity()-8).putInt(0x45564157);
        b.putInt(0x4b4e554a).putInt(junk);
        b.position(b.position()+junk+1);
        b.putInt(0x20746d66).putInt(16).putShort((short)1).putShort((short)1)
            .putInt(8000).putInt(16000).putShort((short)2).putShort((short)16);
        b.putInt(0x61746164).putInt(2).putShort((short)0);
        ByteArrayInputStream in=new ByteArrayInputStream(b.array()){
            @Override public long skip(long n){return 0L;}
        };
        Robot36 reference=Robot36.wav(new ByteArrayInputStream(b.array()),(pixels,rows)->{});
        assertEquals(reference.n,Robot36.wav(in,(pixels,rows)->{}).n);
    }
}
