package ru.unity;
import java.nio.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class MaterialTest {
    @Test public void standard()throws Exception{
        ByteBuffer b=ByteBuffer.allocate(160).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(3).put(new byte[]{67,114,109,0}).putInt(2).putLong(12345).putInt(0);
        b.position(b.position()+20);b.putInt(1).putInt(4).put(new byte[]{77,97,105,110}).putInt(0).putLong(56789);
        String s=MaterialInfo.read(b.array(),"2020.3.0f1");
        assertTrue(s.contains("Crm"));assertTrue(s.contains("12345"));assertTrue(s.contains("Main"));assertTrue(s.contains("56789"));
    }
}
