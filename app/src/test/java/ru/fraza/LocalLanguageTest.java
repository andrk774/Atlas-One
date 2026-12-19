package ru.fraza;
import static org.junit.Assert.*;
import org.junit.Test;
import java.io.*;
import java.util.Random;
public class LocalLanguageTest {
    static ByteArrayInputStream model()throws Exception{
        return new ByteArrayInputStream("как\tпройти\tк\t10\nпройти\tк\tмузею?\t1".getBytes("UTF-8"));
    }
    @Test public void offline()throws Exception{
        assertEquals("Как пройти к музею?",LocalLanguage.read(model(),()->false).generate("Как пройти",new Random(5),()->false));
    }
    @Test(expected=InterruptedIOException.class)public void cancelled()throws Exception{
        LocalLanguage.read(model(),()->false).generate("Как пройти",new Random(7),()->true);
    }
    @Test(expected=IOException.class)public void reject()throws Exception{
        LocalLanguage.read(new ByteArrayInputStream("invalid data".getBytes()),()->false);
    }
}
