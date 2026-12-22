package net.gsantner.memetastic.activity;

import android.app.Application;
import net.gsantner.memetastic.service.AssetUpdater;
import net.gsantner.memetastic.data.MemeData;
import net.gsantner.memetastic.util.AppSettings;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.io.File;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=29)
public class IdentityTest {
    @Test public void freshStartOffline() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        assertEquals("io.github.dd900.memerrific", app.getPackageName());
        assertNotNull(app.getPackageManager().resolveContentProvider(app.getPackageName()+".fileprovider", 0));
        assertNotNull(app.getPackageManager().getLaunchIntentForPackage(app.getPackageName()));
        assertTrue(MainActivity.DISABLE_ONLINE_ASSETS || MainActivity.LOCAL_ONLY_MODE);
        File old = new File(app.getCacheDir(), "previous/templates/keep.jpg");
        old.getParentFile().mkdirs();
        assertTrue(old.createNewFile());
        AppSettings.get().setSaveDirectory(old.getParentFile().getParent());
        new AssetUpdater.LoadAssetsThread(app).run();
        assertTrue(MemeData.isReady());
        assertTrue(old.exists());
        org.robolectric.android.controller.ActivityController<MainActivity> screen = Robolectric.buildActivity(MainActivity.class).setup();
        for (int i = 0; i < 10; i++) screen.pause().resume();
        assertFalse(screen.get().isFinishing());
    }
}