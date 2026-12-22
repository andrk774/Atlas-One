package ru.atlas;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.IOException;
import java.util.*;

public class FlipperSafetyTest {
    @Test public void writesRequireAvailableSpace()throws Exception{
        FlipperFiles.checkSpace(new long[]{11,5},5);
        assertThrows(IOException.class,()->FlipperFiles.checkSpace(new long[]{11,5},6));
        assertThrows(IOException.class,()->FlipperFiles.checkSpace(null,6));
        assertTrue(FlipperLinks.change("USB OTG","Bluetooth LE").contains("не будут повторены"));
    }
    @Test public void passportOmitsUniqueValues(){
        Map<String,String> fields=new HashMap<>();
        fields.put("hardware_name","private-name");fields.put("hardware_uid","private-id");
        fields.put("firmware_version","1.2.3");fields.put("hardware_target","7");
        String note=FlipperActivity.passport(fields,Collections.singletonMap("charge_level","78"),new long[]{20,12});
        assertFalse(note.contains("private"));assertTrue(note.contains("78 %"));assertTrue(note.contains("1.2.3"));
    }
}
