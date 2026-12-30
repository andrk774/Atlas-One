package ru.fraza.translate;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Reading499Test {
    private static final String TH="tha_Thai",VI="vie_Latn",FA="pes_Arab",PRS="prs_Arab",EN="eng_Latn";

    private static String restore(String code,String input,String decoded){
        return Reading499.clarify(code,EN,input,decoded);
    }
    private static void unchanged(String code,String input,String decoded){
        assertEquals(decoded,restore(code,input,decoded));
    }

    @Test public void preservesSpecificityAndAdverbs(){
        assertEquals("I read books every night.",restore(TH,"ฉันอ่านหนังสือทุกคืน","I read every night."));
        assertEquals("I'm reading a book.",restore(TH,"ฉันกำลังอ่านหนังสือเล่มหนึ่ง","I'm reading."));
        assertEquals("She reads books at home.",restore(VI,"Cô ấy đọc sách ở nhà.","She reads at home."));
        assertEquals("He's reading a book on the train.",restore(VI,"Anh ấy đọc một cuốn sách trên tàu.",
                "He's reading on the train."));
        assertEquals("She reads a book every night.",restore(PRS,"او هر شب کتابی می خواند.","She reads every night."));
        assertEquals("I read books.",restore(FA,"من کتاب می‌خوانم.","I read."));
    }

    @Test public void separatesNewspaperFromBookAndReport(){
        assertEquals("He reads the newspaper daily.",restore(TH,"เขาอ่านหนังสือพิมพ์ทุกวัน","He reads daily."));
        assertEquals("They read the newspaper.",restore(VI,"Họ đọc báo.","They read."));
        assertEquals("She reads the newspaper.",restore(FA,"او روزنامه می خواند.","She reads."));
        unchanged(TH,"เขาอ่านหนังสือพิมพ์ทุกวัน","He reads the paper every day.");
        unchanged(VI,"Anh đọc báo cáo.","He reads.");
        unchanged(VI,"Họ đọc sách giáo khoa.","They read.");
    }

    @Test public void avoidsCompoundsAndAmbiguity(){
        unchanged(TH,"ร้านหนังสืออยู่ใกล้โรงเรียน","They read.");
        unchanged(TH,"นักเรียนอ่านหนังสือสอบ","Students read.");
        unchanged(VI,"Cô giáo đọc danh sách học sinh.","She reads.");
        unchanged(FA,"او در کتابخانه درس می خواند.","She reads.");
        unchanged(PRS,"او امروز آواز می خواند.","He reads.");
        unchanged(FA,"من دو کتاب خواندم.","I read.");
        unchanged(FA,"من از کتاب می خوانم.","I read.");
        unchanged(VI,"Họ đọc sách ở đây và đọc báo.","They read.");
        unchanged(PRS,"او نمی تواند بخواند.","He can't read.");
    }

    @Test public void requiresOneActiveAndUnfilledSlot(){
        String source="Họ đọc sách.";
        for(String decoded:new String[]{"They read the novel.","They read every page.","The book they read.",
                "They read it.","They read in the newspaper room.","It is being read.","The report was read.",
                "What did they read?","They read, then read.","They read from memory.","Reading is fun.",
                "They are well-read.","They did some reading.","A reading at the theater."})
            unchanged(VI,source,decoded);
        unchanged(VI,"Họ đọc sách. https://example.org","They read.");
        unchanged(VI,"Họ đọc sách.","They read. {VALUE}");
        assertEquals("They read.",Reading499.clarify("fra_Latn",EN,source,"They read."));
        assertEquals("They read.",Reading499.clarify(VI,"rus_Cyrl",source,"They read."));
    }
}
