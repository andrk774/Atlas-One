package ru.kadr;
import org.junit.Test;
import static org.junit.Assert.*;
public class CaptureTest{
    @Test public void mixedResultKeepsReason(){
        assertEquals("Остановка • Сохранена часть записи без звука",Capture.saveMessage("Остановка",true,false));
        assertEquals("Запись сохранена",Capture.saveMessage(null,true,true));
        assertEquals("Остановка • Ошибка сохранения",Capture.saveMessage("Остановка",false,false));
    }
}
