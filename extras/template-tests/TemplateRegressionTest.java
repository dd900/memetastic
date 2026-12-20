package net.gsantner.memetastic.activity;

import android.Manifest;
import android.app.Application;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.support.v7.app.AlertDialog;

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
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 29)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TemplateRegressionTest {
    @Rule public TemporaryFolder storage = new TemporaryFolder();
    private Application app;
    private ShadowApplication permissions;
    private File templates;

    @Before public void setup() {
        app = RuntimeEnvironment.getApplication();
        permissions = Shadow.extract(app);
        permissions.grantPermissions(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        AppSettings.get().setSaveDirectory(storage.getRoot().getPath());
        AppSettings.get().isAppCurrentVersionFirstStart(true);
        templates = AssetUpdater.getCustomAssetsDir(AppSettings.get());
    }

    @Test public void incompleteJpegDoesNotBlockNextImage() throws Exception {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, out);
        byte[] jpeg = out.toByteArray();
        Uri bad = Uri.parse("content://photos/bad"), good = Uri.parse("content://photos/good");
        ShadowContentResolver resolver = Shadow.extract(activity.getContentResolver());
        resolver.registerInputStream(bad, new ByteArrayInputStream(jpeg, 0, jpeg.length - 12));
        resolver.registerInputStream(good, new ByteArrayInputStream(jpeg));
        ClipData clip = ClipData.newRawUri("photos", bad);
        clip.addItem(new ClipData.Item(good));
        Intent selection = new Intent();
        selection.setClipData(clip);
        activity.onActivityResult(TemplateActions.PICK, MainActivity.RESULT_OK, selection);
        for (int i = 0; i < 400 && !String.valueOf(ShadowToast.getTextOfLatestToast()).contains("Added:"); i++) {
            Thread.sleep(25);
            ShadowLooper.runUiThreadTasks();
        }
        assertTrue(ShadowToast.getTextOfLatestToast().toString().contains("Added: 1 · Duplicates: 0 · Failed: 1"));
        assertArrayEquals(jpeg, Files.readAllBytes(new File(templates, "Template.jpg").toPath()));
    }

    @Test public void sharedImageCanOpenWithoutStoragePermission() {
        permissions.denyPermissions(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        Uri image = Uri.parse("content://photos/item");
        Intent send = new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, image);
        Robolectric.buildActivity(MainActivity.class, send).setup();
        AlertDialog prompt = (AlertDialog) ShadowDialog.getLatestDialog();
        prompt.getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS);
        Intent edit = permissions.getNextStartedActivity();
        assertEquals(MemeCreateActivity.class.getName(), edit.getComponent().getClassName());
        assertEquals(image, edit.getParcelableExtra(Intent.EXTRA_STREAM));
    }

    @Test public void missingCustomImageIsRemovedFromIndex() throws Exception {
        assertTrue(templates.mkdirs());
        File old = new File(templates, "Gone.png");
        assertTrue(old.createNewFile());
        File index = new File(templates, "+0A_memetastic.conf.json");
        new AssetUpdater.LoadAssetsThread(app).run();
        assertTrue(new String(Files.readAllBytes(index.toPath())).contains("Gone.png"));
        assertTrue(old.delete());
        new AssetUpdater.LoadAssetsThread(app).run();
        assertFalse(new String(Files.readAllBytes(index.toPath())).contains("Gone.png"));
    }
}
