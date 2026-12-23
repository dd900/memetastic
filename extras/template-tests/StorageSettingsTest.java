package net.gsantner.memetastic.activity;

import android.Manifest;
import android.os.Environment;
import android.support.v7.app.AlertDialog;
import android.support.v7.preference.Preference;
import android.widget.EditText;
import net.gsantner.memetastic.util.AppSettings;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.*;
import java.io.File;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 29)
public class StorageSettingsTest {
    @Rule public TemporaryFolder storage = new TemporaryFolder();
    private SettingsActivity.SettingsFragmentMaster screen;
    private org.robolectric.android.controller.ActivityController<SettingsActivity> controller;
    private final String save = "pref_key__save_directory", templates = "pref_key__template_directory";

    @Before public void setup() {
        Shadow.<ShadowApplication>extract(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        controller = Robolectric.buildActivity(SettingsActivity.class).setup();
        SettingsActivity activity = controller.get();
        activity.getSupportFragmentManager().executePendingTransactions();
        screen = (SettingsActivity.SettingsFragmentMaster) activity.getSupportFragmentManager().findFragmentByTag("SettingsFragmentMaster");
    }

    private AlertDialog open(String key) {
        Preference pref = screen.findPreference(key);
        assertNotNull(pref);
        assertTrue(screen.onPreferenceTreeClick(pref));
        return (AlertDialog) ShadowDialog.getLatestDialog();
    }

    private void choose(AlertDialog dialog, File dir) throws Exception {
        EditText field = dialog.findViewById(android.R.id.edit);
        field.setText(dir.getPath());
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        for (int i=0; i<100 && dialog.isShowing() && field.getError()==null; i++) {
            Thread.sleep(10);
            ShadowLooper.runUiThreadTasks();
        }
    }

    @Test public void refreshSurvivesRotation() throws Exception {
        choose(open(save), storage.newFolder("changed"));
        controller.recreate();
        assertEquals(SettingsActivity.RESULT.CHANGE_RESTART, SettingsActivity.activityRetVal);
    }

    @Test public void selectAndResetIndependently() throws Exception {
        AppSettings settings = AppSettings.get();
        File a = storage.newFolder("memes here"), b = storage.newFolder("library");
        choose(open(save), a);
        assertEquals(a, settings.getSaveDirectory());
        choose(open(templates), b);
        assertEquals(b, settings.getTemplateDirectory());
        assertEquals(a, settings.getSaveDirectory());
        assertEquals(SettingsActivity.RESULT.CHANGE_RESTART, SettingsActivity.activityRetVal);
        open(templates).getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
        ShadowLooper.runUiThreadTasks();
        assertTrue(settings.privateTemplates());
        assertEquals(a, settings.getSaveDirectory());
        open(save).getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
        ShadowLooper.runUiThreadTasks();
        assertEquals(new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "memetastic"), settings.getSaveDirectory());
    }

    @Test public void independentFontFolder() throws Exception {
        String fonts = "pref_key__font_directory";
        AppSettings settings = AppSettings.get();
        File dir = storage.newFolder("fonts"), a = storage.newFolder("images"), b = storage.newFolder("templates");
        choose(open(save),a); choose(open(templates),b);
        for (File other : new File[]{a,b}) {
            AlertDialog dialog = open(fonts); choose(dialog,other);
            assertTrue(dialog.isShowing()); dialog.dismiss();
        }
        choose(open(fonts),dir); assertEquals(dir,settings.getFontDirectory());
        File keep = new File(dir,"keep.ttf"); assertTrue(keep.createNewFile());
        open(fonts).getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
        ShadowLooper.runUiThreadTasks(); assertTrue(settings.privateFonts()); assertTrue(keep.exists());
    }

    @Test public void browseAndChooseChild() throws Exception {
        File child = storage.newFolder("choose me");
        AppSettings.get().setSaveDirectory(storage.getRoot().getPath());
        AlertDialog dialog = open(save);
        android.widget.ListView folders = dialog.findViewById(android.R.id.list);
        assertNotNull(folders);
        for (int i = 0; i < 100 && folders.getCount() < 2; i++) {
            Thread.sleep(10);
            ShadowLooper.runUiThreadTasks();
        }
        assertEquals("choose me", folders.getItemAtPosition(1));
        folders.performItemClick(null, 1, 1);
        assertEquals(child.getPath(), ((EditText) dialog.findViewById(android.R.id.edit)).getText().toString());
        dialog.dismiss();
        assertEquals(storage.getRoot(), AppSettings.get().getSaveDirectory());
    }

    @Test public void invalidAndSharedFoldersStayRejected() throws Exception {
        AppSettings settings = AppSettings.get();
        settings.setSaveDirectory(storage.getRoot().getPath());
        for (File bad : new File[]{storage.newFile(), storage.getRoot()}) {
            AlertDialog dialog = open(templates);
            choose(dialog, bad);
            assertTrue(dialog.isShowing());
            assertNotNull(((EditText)dialog.findViewById(android.R.id.edit)).getError());
            assertTrue(settings.privateTemplates());
            dialog.dismiss();
        }
    }
}