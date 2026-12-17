package ru.volna;
import org.junit.Test;
import java.io.*;
import java.time.Instant;
import java.util.zip.*;
import static org.junit.Assert.*;
public class GuideTest{
    @Test public void xmltvAndGzip()throws Exception{
        long start=Instant.parse("2025-01-03T09:00:00Z").toEpochMilli();
        String tv="<tv><programme start='20250103120000 +03:00' stop='202501031000 UTC' channel='tv'><title>Эфир</title></programme></tv>";
        byte[] plain=tv.getBytes("UTF-8");
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        try(GZIPOutputStream gz=new GZIPOutputStream(b)){gz.write(plain);}
        for(byte[] bytes:new byte[][]{plain,b.toByteArray()}){
            Guide g=Guide.read(new ByteArrayInputStream(bytes),start);
            Guide.Show show=g.schedules.get("tv").get(0);
            assertEquals("Эфир",show.title);assertEquals(start,show.start);assertEquals(3600000,show.stop-start);
        }
        assertEquals(0L,Guide.stamp("20250230000000 +0000"));
    }
}
