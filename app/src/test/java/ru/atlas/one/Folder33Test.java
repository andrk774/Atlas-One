package ru.atlas.one;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class Folder33Test {
 @Test public void changes(){
  assertEquals("Добавлен",FolderAudit.change(null,"4 abc"));
  assertEquals("Изменён",FolderAudit.change("4 old","4 abc"));
  assertEquals("Удалён",FolderAudit.change("4 old",null));
  assertEquals("Не прочитан",FolderAudit.change("4 old","?"));
  assertEquals("Без изменений",FolderAudit.change("4 hash","4 hash"));
 }
 @Test public void typeAndCsv(){
  assertEquals("Материал",FolderAudit.kind("art/u.MAT"));
  assertEquals("Текстура",FolderAudit.kind("a.TGA"));
  assertEquals("\"'=1+3\"",FolderAudit.quote("=1+3"));
  assertEquals("\"foo\"\"x\"",FolderAudit.quote("foo\"x"));
 }
 @Test public void missingGuid(){
  FolderAudit.Snapshot s=new FolderAudit.Snapshot();
  String guid="0123456789abcdef0123456789abcdef";
  s.inspect("Art/Blue.mat","m_Texture: {fileID: 2800000, guid: "+guid+", type: 3}");
  assertEquals(1,s.missing().size());
  s.inspect("Art/Blue.png.meta","guid: "+guid+"\n");
  s.files.put("Art/Blue.png","3 a");
  assertTrue(s.missing().isEmpty());
 }
}
