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

    @Test public void morePageRestoresIconsCategoriesAndBuildInfoCopy() {
        MoreInfoActivity activity = Robolectric.buildActivity(MoreInfoActivity.class).setup().get();
        activity.getSupportFragmentManager().executePendingTransactions();
        MoreInfoFragment more = (MoreInfoFragment) activity.getSupportFragmentManager().getFragments().get(0);
        android.support.v7.preference.Preference settings = more.findPreference("pref_key__more_info__settings");
        assertNotNull(settings.getIcon());
        android.support.v7.preference.Preference build = more.findPreference("pref_key__more_info__copy_build_information");
        assertNotNull(build);
        assertNotNull(build.getIcon());
        assertTrue(build.getSummary().toString().contains("io.github.dd900.memerrific"));
        assertTrue(more.getPreferenceScreen().getPreferenceCount() < 12);
        assertTrue(more.onPreferenceTreeClick(build));
        android.content.ClipboardManager clipboard = (android.content.ClipboardManager) activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        assertEquals(build.getSummary().toString(), clipboard.getPrimaryClip().getItemAt(0).getText().toString());
    }

    @Test public void bottomFontsShortcutOpensFontManager() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        android.support.design.widget.BottomNavigationView nav = activity.findViewById(io.github.dd900.memerrific.R.id.bottom_navigation_bar);
        int id = activity.getResources().getIdentifier("nav_fonts", "id", activity.getPackageName());
        assertNotEquals(0, id);
        android.view.MenuItem fonts = nav.getMenu().findItem(id);
        assertNotNull(fonts.getIcon());
        assertFalse(activity.onNavigationItemSelected(fonts));
        android.content.Intent intent = org.robolectric.shadow.api.Shadow.<org.robolectric.shadows.ShadowActivity>extract(activity).getNextStartedActivity();
        assertEquals(FontsActivity.class.getName(), intent.getComponent().getClassName());
    }

    @Test public void fontsShowsBottomNavigationAndCanSwitchTabs() {
        FontsActivity activity = Robolectric.buildActivity(FontsActivity.class).setup().get();
        android.support.design.widget.BottomNavigationView nav = activity.findViewById(io.github.dd900.memerrific.R.id.bottom_navigation_bar);
        assertNotNull(nav);
        assertEquals(io.github.dd900.memerrific.R.id.nav_fonts, nav.getSelectedItemId());
        for (int target : new int[]{io.github.dd900.memerrific.R.id.nav_mode_create,
                io.github.dd900.memerrific.R.id.nav_mode_favs, io.github.dd900.memerrific.R.id.nav_mode_saved,
                io.github.dd900.memerrific.R.id.nav_more}) {
            FontsActivity screen = Robolectric.buildActivity(FontsActivity.class).setup().get();
            android.support.design.widget.BottomNavigationView bar = screen.findViewById(io.github.dd900.memerrific.R.id.bottom_navigation_bar);
            bar.setSelectedItemId(target);
            android.content.Intent intent = org.robolectric.shadow.api.Shadow.<org.robolectric.shadows.ShadowActivity>extract(screen).getNextStartedActivity();
            assertEquals(MainActivity.class.getName(), intent.getComponent().getClassName());
            assertEquals(target, intent.getIntExtra("bottom_navigation_target", 0));
            assertTrue(screen.isFinishing());
        }
    }

    @Test public void navigationFromFontsSelectsRequestedTab() {
        android.content.Intent intent = new android.content.Intent(RuntimeEnvironment.getApplication(), MainActivity.class)
                .putExtra("bottom_navigation_target", io.github.dd900.memerrific.R.id.nav_mode_favs);
        MainActivity activity = Robolectric.buildActivity(MainActivity.class, intent).setup().get();
        assertEquals(io.github.dd900.memerrific.R.id.nav_mode_favs, activity._bottomNav.getSelectedItemId());
        assertEquals(activity.getString(io.github.dd900.memerrific.R.string.favs), activity._toolbar.getTitle().toString());
        activity.onNewIntent(new android.content.Intent().putExtra("bottom_navigation_target", io.github.dd900.memerrific.R.id.nav_more));
        assertEquals(io.github.dd900.memerrific.R.id.nav_more, activity._bottomNav.getSelectedItemId());
        assertEquals(android.view.View.VISIBLE, activity._moreInfoContainer.getVisibility());
        for (int target : new int[]{io.github.dd900.memerrific.R.id.nav_mode_create,
                io.github.dd900.memerrific.R.id.nav_mode_favs, io.github.dd900.memerrific.R.id.nav_mode_saved,
                io.github.dd900.memerrific.R.id.nav_more}) {
            activity.onNewIntent(new android.content.Intent().putExtra("bottom_navigation_target", target));
            assertEquals(target, activity._bottomNav.getSelectedItemId());
        }
    }

    @Test public void hiddenTemplatesRemainReachableFromMore() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        android.support.design.widget.BottomNavigationView nav = activity.findViewById(io.github.dd900.memerrific.R.id.bottom_navigation_bar);
        nav.setSelectedItemId(io.github.dd900.memerrific.R.id.nav_more);
        MoreInfoFragment more = (MoreInfoFragment) activity.getSupportFragmentManager().findFragmentById(io.github.dd900.memerrific.R.id.main__more_info_fragment);
        assertTrue(more.onPreferenceTreeClick(more.findPreference("pref_key__hidden_templates")));
        assertEquals(activity.getString(io.github.dd900.memerrific.R.string.hidden), activity._toolbar.getTitle().toString());
        assertEquals(android.view.View.VISIBLE, activity._placeholder.getVisibility());
        nav.setSelectedItemId(io.github.dd900.memerrific.R.id.nav_more);
        assertEquals(android.view.View.VISIBLE, activity._moreInfoContainer.getVisibility());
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