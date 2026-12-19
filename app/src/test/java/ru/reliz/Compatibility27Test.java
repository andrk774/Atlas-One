package ru.reliz;
import org.junit.Test;
import java.util.*;
import java.io.IOException;
public class Compatibility27Test {
    @Test public void renamedApk()throws Exception{ApkCompatibility.compatible(Collections.singleton("arm64-v8a"),Arrays.asList("arm64-v8a"),26,28);}
    @Test(expected=IOException.class) public void unsupported()throws Exception{ApkCompatibility.compatible(Collections.singleton("x86"),Arrays.asList("arm64-v8a"),26,28);}
    @Test(expected=IOException.class) public void tooNew()throws Exception{ApkCompatibility.compatible(Collections.emptySet(),Collections.emptyList(),31,28);}
}
