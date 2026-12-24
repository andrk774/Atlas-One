package ru.paket;

import android.content.*;
import android.content.pm.PackageInstaller;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class Journal37Test {
    @Test public void noRawServerMessageInSessionJournal(){
        Context c=RuntimeEnvironment.getApplication();
        new InstallResult().onReceive(c,new Intent().putExtra(PackageInstaller.EXTRA_SESSION_ID,98)
            .putExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE_INCOMPATIBLE)
            .putExtra(PackageInstaller.EXTRA_STATUS_MESSAGE,"not for display"));
        String log=c.getSharedPreferences("journal",0).getString("log","");
        assertTrue(log.contains("Сеанс №98 · Несовместимо"));assertFalse(log.contains("not for display"));
    }
}
