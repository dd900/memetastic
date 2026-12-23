package net.gsantner.memetastic.activity;

import android.Manifest;
import android.app.Application;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.support.v7.app.AlertDialog;

import net.gsantner.memetastic.service.AssetUpdater;
import net.gsantner.memetastic.service.TemplateFiles;
import net.gsantner.memetastic.service.StorageMigration;
import net.gsantner.memetastic.data.MemeData;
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

    private static final String INDEX = "+0A_memetastic.conf.json";

    @Test public void exactSaveAndPrivateTemplates() throws Exception {
        assertEquals(storage.getRoot(), AssetUpdater.getMemesDir(AppSettings.get()));
        assertEquals(new File(app.getFilesDir(), "templates"), templates);
        Files.write(storage.newFile("mine.png").toPath(), new byte[]{4});
        new AssetUpdater.LoadAssetsThread(app).run();
        assertFalse(new File(storage.getRoot(), INDEX).exists());
        assertEquals(1, MemeData.getCreatedMemes().size());
        AppSettings.get().setSaveDirectory(storage.newFolder("other").getPath());
        new AssetUpdater.LoadAssetsThread(app).run();
        assertTrue(MemeData.getCreatedMemes().isEmpty());
        assertEquals(templates, AssetUpdater.getCustomAssetsDir(AppSettings.get()));
    }

    private void runLegacyUpgrade() {
        StorageMigration.migrate(AppSettings.get(), net.gsantner.memetastic.util.PermissionChecker.hasExtStoragePerm(app));
        new AssetUpdater.LoadAssetsThread(app).run();
    }

    @Test public void verifiedMigrationRetriesOriginalRootOnly() throws Exception {
        AppSettings settings = AppSettings.get();
        File old = storage.newFolder("templates"), memes = storage.newFolder("memes");
        File source = new File(old, "cat.png"), exported = new File(memes, "keep.jpg");
        byte[] bytes = {1,2,3};
        Files.write(source.toPath(), bytes);
        Files.write(exported.toPath(), bytes);
        byte[] index = "{\"images\":[],\"fonts\":[]}".getBytes("UTF-8");
        for (File dir : new File[]{old, memes}) Files.write(new File(dir, INDEX).toPath(), index);
        settings.toggleFavorite(source.getPath());
        settings.toggleHiddenMeme(source.getPath());
        settings.saveLayout(source, "layout");
        permissions.denyPermissions(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        runLegacyUpgrade();
        assertTrue(source.exists());
        File other = storage.newFolder("other");
        settings.setSaveDirectory(other.getPath());
        permissions.grantPermissions(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        runLegacyUpgrade();
        File dest = new File(templates, "cat.png");
        assertFalse(source.exists());
        assertArrayEquals(bytes, Files.readAllBytes(dest.toPath()));
        assertTrue(settings.isFavorite(dest.getPath()));
        assertTrue(settings.isHidden(dest.getPath()));
        assertEquals("layout", settings.getLayout(dest));
        assertArrayEquals(bytes, Files.readAllBytes(exported.toPath()));
        for (File dir : new File[]{old, memes, templates}) assertFalse(new File(dir, INDEX).exists());
        assertArrayEquals(index, Files.readAllBytes(AssetUpdater.index(settings, memes, false).toPath()));
        Files.write(source.toPath(), bytes);
        permissions.denyPermissions(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        runLegacyUpgrade();
        assertNotNull(MemeData.findImage(dest));
        permissions.grantPermissions(Manifest.permission.WRITE_EXTERNAL_STORAGE);
        runLegacyUpgrade();
        assertTrue(source.exists());
    }

    @Test public void privateIndexForExternalTemplates() throws Exception {
        File external = storage.newFolder("external");
        AppSettings settings = AppSettings.get();
        settings.getDefaultPreferences().edit().putString("pref_key__template_directory", external.getPath()).commit();
        File picture = new File(external, "item.png");
        Files.write(picture.toPath(), new byte[]{1});
        new AssetUpdater.LoadAssetsThread(app).run();
        assertNotNull(MemeData.findImage(picture));
        assertFalse(new File(external, INDEX).exists());
        assertTrue(AssetUpdater.index(settings, external, true).isFile());
        assertFalse(AssetUpdater.index(settings, external, false).exists());
    }

    @Test public void freshInstallDoesNotClaimPreexistingPictures() throws Exception {
        AppSettings settings = AppSettings.get();
        settings.getDefaultPreferences().edit().remove("pref_key__save_directory").commit();
        File folder = new File(settings.getSaveDirectory(), "templates");
        folder.mkdirs();
        File unrelated = new File(folder, "other.jpg");
        Files.write(unrelated.toPath(), new byte[]{1});
        new AssetUpdater.LoadAssetsThread(app).run();
        assertTrue(unrelated.exists());
    }

    @Test public void retryLeavesReplacementAlone() throws Exception {
        File source = new File(storage.newFolder("templates"), "cat.png");
        templates.mkdirs();
        File dest = new File(templates, source.getName());
        Files.write(source.toPath(), new byte[]{1});
        Files.write(dest.toPath(), new byte[]{2});
        runLegacyUpgrade();
        assertTrue(source.exists());
        long stamp = source.lastModified();
        Files.write(source.toPath(), new byte[]{3});
        assertTrue(source.setLastModified(stamp));
        assertTrue(dest.delete());
        runLegacyUpgrade();
        assertTrue(source.exists());
        assertFalse(dest.exists());
    }

    @Test public void identicalImagesKeepIndependentLayouts() throws Exception {
        File source = new File(storage.newFolder("templates"), "cat.png");
        templates.mkdirs();
        File dest = new File(templates, source.getName());
        Files.write(source.toPath(), new byte[]{1});
        Files.copy(source.toPath(), dest.toPath());
        AppSettings settings = AppSettings.get();
        settings.saveLayout(source, "old");
        settings.saveLayout(dest, "new");
        runLegacyUpgrade();
        assertEquals("new", settings.getLayout(dest));
        assertEquals("old", settings.getLayout(source));
        assertTrue(source.exists());
    }

    @Test public void concurrentRenameCannotOverwriteMigration() throws Exception {
        File old = new File(storage.newFolder("templates"), "cat.png");
        Files.write(old.toPath(), new byte[]{1});
        templates.mkdirs();
        File dest = new File(templates, "cat.png");
        Thread load = new Thread(() -> runLegacyUpgrade());
        File incoming = new File(templates, "incoming.png") {
            @Override public boolean renameTo(File target) {
                load.start();
                try { load.join(500); } catch (InterruptedException ex) { throw new AssertionError(ex); }
                return super.renameTo(target);
            }
        };
        Files.write(incoming.toPath(), new byte[]{2});
        new TemplateFiles(templates, null).rename(incoming, "cat");
        load.join(5000);
        assertFalse(load.isAlive());
        assertArrayEquals(new byte[]{2}, Files.readAllBytes(dest.toPath()));
        assertTrue(old.exists());
    }

    @Test public void conflictAndSymlinkAreNotDeleted() throws Exception {
        File old = storage.newFolder("templates");
        File source = new File(old, "same.png"), target = new File(app.getFilesDir(), "templates/same.png");
        target.getParentFile().mkdirs();
        Files.write(source.toPath(), new byte[]{1});
        Files.write(target.toPath(), new byte[]{2});
        File link = new File(old, "link.png");
        Files.createSymbolicLink(link.toPath(), source.toPath());
        runLegacyUpgrade();
        assertTrue(link.exists());
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(source.toPath()));
        assertArrayEquals(new byte[]{2}, Files.readAllBytes(target.toPath()));
        assertFalse(new File(target.getParent(), "link.png").exists());
    }

    @Test public void missingCustomImageIsRemovedFromIndex() throws Exception {
        assertTrue(templates.mkdirs());
        File old = new File(templates, "Gone.png");
        assertTrue(old.createNewFile());
        File index = AssetUpdater.index(AppSettings.get(), templates, true);
        assertTrue(index.getPath().startsWith(app.getFilesDir().getPath()));
        new AssetUpdater.LoadAssetsThread(app).run();
        assertTrue(new String(Files.readAllBytes(index.toPath())).contains("Gone.png"));
        assertTrue(old.delete());
        new AssetUpdater.LoadAssetsThread(app).run();
        assertFalse(new String(Files.readAllBytes(index.toPath())).contains("Gone.png"));
    }
}