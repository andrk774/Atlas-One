package ru.atlas.one;
import static org.junit.Assert.*;
import org.junit.Test;
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk=35)
public class Batch33Test {
    @Test public void twentyDistinctContentUris(){
        android.content.Intent i=new android.content.Intent();
        android.content.ClipData clip=android.content.ClipData.newRawUri("dup",android.net.Uri.parse("content://photos/0"));
        for(int n=0;n<20;n++)clip.addItem(new android.content.ClipData.Item(android.net.Uri.parse("content://photos/"+n)));
        i.setClipData(clip);i.setData(android.net.Uri.parse("file:///tmp/ignore"));
        assertEquals(20,BatchVision.selection(i).size());
    }
}
