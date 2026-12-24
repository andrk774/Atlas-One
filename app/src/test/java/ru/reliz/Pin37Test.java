package ru.reliz;
import org.junit.Test;
import static org.junit.Assert.*;
public class Pin37Test {
    @Test public void packageAndSignatureAndFloor()throws Exception{
        ApkCompatibility.Checked good=new ApkCompatibility.Checked("ru.atlas.one [ABC]",42,"");
        good.verify("",0);good.verify(good.identity,41);
        for(String wrong:new String[]{"ru.atlas.one [BCD]","ru.example [ABC]",good.identity})
            try{good.verify(wrong,wrong.equals(good.identity)?43:41);fail();}catch(java.io.IOException expected){}
    }
}
