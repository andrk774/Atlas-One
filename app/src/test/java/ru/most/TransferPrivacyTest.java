package ru.most;

import android.app.AlertDialog;
import android.view.*;
import android.widget.EditText;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,35})
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class TransferPrivacyTest {
    private static boolean secure(Window w){
        return (w.getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE)!=0;
    }
    @Test public void externalShareRejectsPrivateAndUngrantedDocuments(){
        assertFalse(Main.externalDocument(android.net.Uri.parse("file:///data/data/private")));
        assertFalse(Main.externalDocument(android.net.Uri.parse("content://10@ru.atlas.one.files/1")));
        assertFalse(Main.externalDocument(android.net.Uri.parse("content://ru.atlas.one.assets/1")));
        assertTrue(Main.externalDocument(android.net.Uri.parse("content://external.example/1")));
        try(org.robolectric.android.controller.ActivityController<Main> c=Robolectric.buildActivity(Main.class).setup()){
            Main a=c.get();
            android.content.Intent input=new android.content.Intent(android.content.Intent.ACTION_SEND_MULTIPLE);
            java.util.ArrayList<android.net.Uri> docs=new java.util.ArrayList<>();
            for(int n=1;n<=3;n++)docs.add(android.net.Uri.parse("content://external.example/"+n));
            input.putParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM,docs);
            assertNull(a.externalSelection(input));
            input.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            for(android.net.Uri uri:docs)a.grantUriPermission(a.getPackageName(),uri,android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            android.content.Intent selection=a.externalSelection(input);
            assertNotNull(selection);assertEquals(3,selection.getClipData().getItemCount());
            assertFalse(a.sending||a.busy);
        }
    }
    @Test public void joinCodeLivesOnlyForThePrompt(){
        try (org.robolectric.android.controller.ActivityController<Main> c=Robolectric.buildActivity(Main.class).setup()){
            Main a=c.get();
            a.joinPrompt();
            AlertDialog d=(AlertDialog)ShadowDialog.getLatestDialog();
            assertTrue(secure(d.getWindow()));
            EditText input=d.getWindow().getDecorView().findViewWithTag("joinCode");
            assertFalse(input.isSaveEnabled());
            assertEquals(View.IMPORTANT_FOR_AUTOFILL_NO,input.getImportantForAutofill());
            input.setText("example");d.cancel();
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertEquals(0,input.length());assertFalse(a.busy);
        }
    }
    @Test public void senderSummaryAndStop(){
        try (org.robolectric.android.controller.ActivityController<Main> c=Robolectric.buildActivity(Main.class).setup()){
            Main a=c.get();
            a.sending=true;a.address="test-code";
            a.showPairing(a.address);assertTrue(secure(a.getWindow()));
            assertFalse(a.summary().contains(a.address));
            a.close();assertNull(a.address);
            assertFalse(secure(a.getWindow()));assertFalse(a.info.getText().toString().contains("test-code"));
            a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            a.showPairing("test-code");a.close();
            assertTrue(secure(a.getWindow()));
        }
    }
}
