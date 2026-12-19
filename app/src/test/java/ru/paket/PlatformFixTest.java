package ru.paket;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,35})
public class PlatformFixTest {
    @Test public void wrongConfirmationTypeDoesNotCrashOrStartActivity(){
        android.app.Application app=RuntimeEnvironment.getApplication();
        new InstallResult().onReceive(app,new Intent()
            .putExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_PENDING_USER_ACTION)
            .putExtra(Intent.EXTRA_INTENT,Uri.parse("content://invalid/type")));
        assertNull(org.robolectric.Shadows.shadowOf(app).getNextStartedActivity());
    }
    @Test public void malformedMonoMessageReleasesInputDescriptor() throws Exception {
        ParcelFileDescriptor[] pipe=ParcelFileDescriptor.createPipe();
        ru.unity.ManagedService service=new ru.unity.ManagedService();try(
            ParcelFileDescriptor a=pipe[0];ParcelFileDescriptor b=pipe[1]){
            Bundle data=new Bundle();
            data.putParcelable("src",a);
            android.os.Message m=android.os.Message.obtain();
            m.setData(data);
            java.lang.reflect.Method handle=service.getClass().getDeclaredMethod("handle",android.os.Message.class);
            handle.setAccessible(true);
            assertEquals(Boolean.TRUE,handle.invoke(service,m));
            assertFalse(a.getFileDescriptor().valid());
        }
    }
}
