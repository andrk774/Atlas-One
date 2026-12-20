package ru.volna;
import org.junit.Test;
import java.io.*;
import java.time.Instant;
import java.util.zip.*;
import static org.junit.Assert.*;
public class GuideTest{
    @Test public void guideFromPlaylistRequiresHttpsAndPreservesAliases()throws Exception{
        java.net.URL source=java.net.URI.create("https://tv.example/lists/main.m3u").toURL();
        String playlist="#EXTM3U x-tvg-url='../guide.xml.gz'\n"+
                "#EXTINF:-1 tvg-id=other tvg-name='Канал  ТВ' group-title='Эфир, новости' catchup-source='?from={start}&to={end}',На экране\nlive.ts";
        assertEquals("https://tv.example/guide.xml.gz",Playlist.guideUrl(playlist,source));
        assertEquals("",Playlist.guideUrl("#EXTM3U url-tvg=\"http://tv.example/epg\"",source));
        assertEquals("",Playlist.guideUrl("#EXTM3U tvg-url='https://name:pwd@tv.example/g'",source));
        Playlist.Item channel=Playlist.parse(playlist,source,source.toString()).get(0);
        assertEquals("Эфир, новости",channel.group);assertEquals("other",channel.id);
        assertEquals("На экране",channel.title);
        assertEquals("https://tv.example/lists/live.ts?from=60&to=90",Playlist.archive(channel,60000,90000));
        long start=Instant.parse("2025-01-03T09:00:00Z").toEpochMilli();
        String tv="<tv><channel id='tv'><display-name>канал ТВ</display-name></channel>"+
            "<programme start='202501030900 UTC' channel='tv'><title>Без конца</title></programme>"+
            "<programme start='202501030910 UTC' channel='b'><title>Другой канал</title></programme>"+
            "<programme start='202501031000 UTC' stop='202501031100 UTC' channel='tv'><title>Дальше</title></programme></tv>";
        Guide guide=Guide.read(new ByteArrayInputStream(tv.getBytes("UTF-8")),start);
        assertEquals(2,guide.find(channel).size());assertEquals(start+3600000,guide.find(channel).get(0).stop);
    }
    @Test public void gifBlocksRemainDecodable()throws Exception{
        ByteArrayOutputStream stream=new ByteArrayOutputStream();
        Gif gif=new Gif(stream,64,64);
        int[] pixels=new int[4096];java.util.Arrays.fill(pixels,0xffff0000);
        gif.frame(pixels,64,64);java.util.Arrays.fill(pixels,0xff0000ff);gif.frame(pixels,64,64);gif.end();
        javax.imageio.ImageReader reader=javax.imageio.ImageIO.getImageReadersByFormatName("gif").next();
        try(javax.imageio.stream.ImageInputStream data=javax.imageio.ImageIO.createImageInputStream(new ByteArrayInputStream(stream.toByteArray()))){
            reader.setInput(data);
            assertEquals(2,reader.getNumImages(true));
            assertEquals(0xffff0000,reader.read(0).getRGB(63,63));
            assertEquals(0xff0000ff,reader.read(1).getRGB(63,63));
        }finally{reader.dispose();}
    }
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
