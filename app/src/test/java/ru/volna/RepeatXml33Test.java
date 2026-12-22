package ru.volna;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class RepeatXml33Test {
    @Test public void onlyTheSameEpisodeIsOffered() throws Exception {
        String xml="<tv>";
        for(int i=0;i<3;i++)xml+="<programme channel='tv' start='202611011"+i+"00 UTC' stop='202611011"+i+"30 UTC'>"
            +"<title>Сериал</title><episode-num system='onscreen'>"+(i==1?"2":"1")+"</episode-num></programme>";
        Guide g=Guide.read(new ByteArrayInputStream((xml+"</tv>").getBytes(StandardCharsets.UTF_8)),Guide.stamp("202611010900 UTC"));
        List<Guide.Show> shows=g.schedules.get("tv");
        assertFalse(shows.get(0).sameProgramme(shows.get(1)));
        assertTrue(shows.get(0).sameProgramme(shows.get(2)));
        assertFalse(shows.get(0).sameProgramme(new Guide.Show(1,1800001,"Сериал")));
    }
}
