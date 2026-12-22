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
    @Test public void morePageRoutes() {
        MoreInfoActivity activity = Robolectric.buildActivity(MoreInfoActivity.class).setup().get();
        activity.getSupportFragmentManager().executePendingTransactions();
        MoreInfoFragment more = (MoreInfoFragment)activity.getSupportFragmentManager().getFragments().get(0);
        assertEquals("https://github.com/dd900/memetastic/issues",activity.getString(io.github.dd900.memerrific.R.string.app_bugreport_url));
        assertNull(more.findPreference("pref_key__more_info__rate_app"));
        assertTrue(more.findPreference("pref_key__privacy").getSummary().toString().contains("offline"));
        assertTrue(more.findPreference("pref_key__credits").getSummary().toString().contains("Gregor Santner"));
        assertNotNull(more.findPreference("pref_key__more_info__project_license"));
        assertTrue(more.onPreferenceTreeClick(more.findPreference("pref_key__manage_fonts")));
        android.content.Intent intent = org.robolectric.shadow.api.Shadow.<org.robolectric.shadows.ShadowActivity>extract(activity).getNextStartedActivity();
        assertEquals(FontsActivity.class.getName(),intent.getComponent().getClassName());
        assertTrue(more.onPreferenceTreeClick(more.findPreference("pref_key__library_transfer")));
        assertEquals(android.content.Intent.ACTION_OPEN_DOCUMENT,org.robolectric.shadow.api.Shadow.<org.robolectric.shadows.ShadowActivity>extract(activity).getNextStartedActivity().getAction());
    }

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