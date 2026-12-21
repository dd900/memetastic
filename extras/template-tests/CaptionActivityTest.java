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
        File folder = AssetUpdater.getCustomAssetsDir(AppSettings.get());
        folder.mkdirs();
        template = new File(folder, "test.png");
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
        // ButterKnife posts a shared click reset; drain it before Robolectric drops this looper.
        org.robolectric.shadows.ShadowLooper.runUiThreadTasks();
    }

    private void assertSaved() {
        File dir = AssetUpdater.getMemesDir(AppSettings.get());
        assertTrue(dir.listFiles(file -> file.getName().endsWith(".jpg") && file.length() > 0).length > 0);
    }

    @Test public void separateSessionsNeverOverwriteSavedTemplates() throws Exception {
        File dir = AssetUpdater.getCustomAssetsDir(AppSettings.get());
        menu(R.id.action_save_as_template);
        File[] first = dir.listFiles(file -> file.getName().endsWith(".jpg"));
        assertEquals(1, first.length);
        byte[] before = java.nio.file.Files.readAllBytes(first[0].toPath());
        controller.pause().stop().destroy();
        open();
        assertTrue(before.length > 0);
        menu(R.id.action_save_as_template);
        assertEquals(2, dir.listFiles(file -> file.getName().endsWith(".jpg")).length);
        assertArrayEquals(before, java.nio.file.Files.readAllBytes(first[0].toPath()));
    }

    @Test public void doneDismissesCaptionKeyboard() {
        click(R.id.add_text);
        android.view.inputmethod.InputMethodManager ime = (android.view.inputmethod.InputMethodManager)
                activity.getSystemService(Application.INPUT_METHOD_SERVICE);
        assertTrue(Shadow.<org.robolectric.shadows.ShadowInputMethodManager>extract(ime).isSoftInputVisible());
        activity.settingsDone();
        assertFalse(Shadow.<org.robolectric.shadows.ShadowInputMethodManager>extract(ime).isSoftInputVisible());
    }

    @Test public void rotationSliderResetAndOldLayout() throws Exception {
        click(R.id.add_text);
        activity.openSettingsDialog();
        android.app.Dialog dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        android.widget.SeekBar angle = dialog.findViewById(R.id.caption_angle);
        angle.setProgress(225);
        assertEquals(45, activity.captions.selected().rotation);
        dialog.findViewById(R.id.reset_angle).performClick();
        assertEquals(0, activity.captions.selected().rotation);
        activity.captions.undo();
        activity.captions.duplicate();
        assertEquals(45, activity.captions.selected().rotation);
        org.json.JSONArray old = new org.json.JSONArray(activity.captions.layout());
        old.getJSONObject(0).remove("rotation");
        activity.captions.loadLayout(old.toString());
        assertEquals(0, activity.captions.boxes().get(0).rotation);
    }

    @Test public void unavailableFontRendersLikeFirstPickerEntry() {
        click(R.id.add_text);
        activity._create_caption.setText("Test font");
        activity.captions.selected().font = "missing.ttf";
        Bitmap fallback = activity._imageEditView.export();
        activity.captions.selected().font = MemeData.getFonts().get(0).fullPath.getAbsolutePath();
        assertTrue(fallback.sameAs(activity._imageEditView.export()));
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
        activity.onPrepareOptionsMenu(menu.getMenu());
        assertTrue(menu.getMenu().findItem(id).isVisible());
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

    @Test public void layoutFollowsRenameAndDeletionButNeverRestoresWords() throws Exception {
        click(R.id.add_text);
        activity._create_caption.setText("private caption");
        activity.captions.selected().rotation = -35;
        activity.captions.selected().x = .25f;
        activity.captions.selected().font = "custom.ttf";
        activity.onColorSelected(R.id.meme_dialog__color_picker_for_text, Color.RED);
        menu(R.id.save_layout);
        assertFalse(AppSettings.get().getDefaultPreferences().getAll().toString().contains("private caption"));
        controller.recreate();
        assertEquals("private caption", controller.get().captions.selected().text);
        controller.pause().stop().destroy();
        File renamed = new File(template.getParentFile(), "renamed.png");
        assertTrue(template.renameTo(renamed));
        AppSettings.get().changeTemplatePath(template, renamed);
        template = renamed;
        new AssetUpdater.LoadAssetsThread(RuntimeEnvironment.getApplication()).run();
        open();
        assertFalse(activity.captions.hasText());
        assertEquals(1, activity.captions.boxes().size());
        assertEquals(-35, activity.captions.boxes().get(0).rotation);
        assertEquals(.25f, activity.captions.boxes().get(0).x, .001f);
        assertEquals("custom.ttf", activity.captions.boxes().get(0).font);
        assertEquals(Color.RED, activity.captions.boxes().get(0).color);
        controller.pause().stop().destroy();
        byte[] data = java.nio.file.Files.readAllBytes(template.toPath());
        assertTrue(template.delete());
        AppSettings.get().changeTemplatePath(template, null);
        java.nio.file.Files.write(template.toPath(), data);
        open();
        assertTrue(activity.captions.boxes().isEmpty());
    }
}