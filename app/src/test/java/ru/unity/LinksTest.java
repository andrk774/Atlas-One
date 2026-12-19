package ru.unity;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class LinksTest {
    @Test public void sameIdInTwoNodes(){
        Catalog.Asset one=new Catalog.Asset(),texture=new Catalog.Asset(),unknown=new Catalog.Asset();
        one.id=1;texture.id=unknown.id=2;texture.type=28;unknown.type=43;
        one.node=texture.node="shared";unknown.node="other";
        Map<Long,Catalog.Asset> map=MaterialInfo.local(one,Arrays.asList(one,texture,unknown));
        assertSame(texture,map.get(2L));
        byte[] bytes=new byte[12];bytes[4]=2;
        assertTrue(MaterialInfo.pointer(Scene.input(bytes),one,map).contains("Texture2D"));
        bytes[0]=1;
        assertFalse(MaterialInfo.pointer(Scene.input(bytes),one,map).contains("Texture2D"));
    }
}
