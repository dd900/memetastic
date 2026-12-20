package net.gsantner.memetastic.activity;

import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.View;
import android.widget.PopupMenu;
import net.gsantner.memetastic.data.MemeData;
import net.gsantner.memetastic.service.AssetUpdater;
import net.gsantner.memetastic.util.AppSettings;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowApplication;
import java.io.File;
import java.io.FileOutputStream;
import io.github.gsantner.memetastic.R;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 29)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CaptionActivityTest {
    @Rule public TemporaryFolder storage = new TemporaryFolder();
    private File template;
    private MemeCreateActivity activity;
    private ActivityController<MemeCreateActivity> controller;

    @Before public void setup() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        Shadow.<ShadowApplication>extract(app).grantPermissions(android.Manifest.permission.WRITE_EXTERNAL_STORAGE);
        AppSettings.get().setSaveDirectory(storage.getRoot().getPath());
        template = new File(storage.newFolder("templates"), "test.png");
        try (FileOutputStream out = new FileOutputStream(template)) {
            Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        new AssetUpdater.LoadAssetsThread(app).run();
        assertTrue(MemeData.isReady());
        open();
    }

    private void open() {
        Intent intent = new Intent(RuntimeEnvironment.getApplication(), MemeCreateActivity.class)
                .putExtra(MemeCreateActivity.EXTRA_IMAGE_PATH, template.getPath());
        controller = Robolectric.buildActivity(MemeCreateActivity.class, intent).setup();
        activity = controller.get();
    }

    private void click(int id) {
        org.robolectric.shadows.ShadowLooper.runUiThreadTasks();
        assertTrue(activity.findViewById(id).performClick());
    }

    private void assertSaved() {
        File dir = AssetUpdater.getMemesDir(AppSettings.get());
        assertTrue(dir.listFiles(file -> file.getName().endsWith(".jpg") && file.length() > 0).length > 0);
    }

    @Test public void autosaveWithOnlyThirdCaption() {
        AppSettings.get().getDefaultPreferences().edit()
                .putBoolean(activity.getString(R.string.pref_key__auto_save_meme), true).commit();
        menu(R.id.classic_layout);
        click(R.id.add_text);
        activity._create_caption.setText("third");
        activity.settingsDone();
        activity.onBackPressed();
        assertTrue(activity.isFinishing());
        assertSaved();
    }

    private void menu(int id) {
        PopupMenu menu = new PopupMenu(activity, activity._toolbar);
        activity.onCreateOptionsMenu(menu.getMenu());
        assertTrue(activity.onOptionsItemSelected(menu.getMenu().findItem(id)));
    }

    @Test public void editThirdCaptionRotateAndUndoDeletion() {
        assertEquals(View.GONE, activity._editBar.getVisibility());
        menu(R.id.classic_layout);
        click(R.id.add_text);
        activity._create_caption.setText("third");
        activity.onColorSelected(R.id.meme_dialog__color_picker_for_text, Color.RED);
        controller.recreate();
        activity = controller.get();
        assertEquals("third", activity._create_caption.getText().toString());
        assertEquals(Color.RED, activity.captions.selected().color);
        click(R.id.duplicate);
        assertEquals(4, activity.captions.boxes().size());
        assertEquals("third", activity._create_caption.getText().toString());
        click(R.id.delete_text);
        assertEquals(View.GONE, activity._editBar.getVisibility());
        click(R.id.undo);
        assertEquals("third", activity._create_caption.getText().toString());
        click(R.id.redo);
        assertEquals(View.GONE, activity._editBar.getVisibility());
        menu(R.id.action_save);
        assertSaved();
    }
}