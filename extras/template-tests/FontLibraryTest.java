package net.gsantner.memetastic.activity;

import net.gsantner.memetastic.service.FontFiles;
import net.gsantner.memetastic.data.CaptionDocument;
import java.io.*;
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
public class FontLibraryTest {
    @Test public void mixedFontBatch() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        AppSettings settings = AppSettings.get();
        File dir = settings.getFontDirectory();
        assertEquals(new File(app.getFilesDir(), "fonts"), dir);
        TemplateFiles files = FontFiles.library(settings);
        int added=0, duplicates=0, failed=0;
        for (String name : new String[]{"OpenSans.ttf", "00_Pressuru.otf", "OpenSans.ttf", "bad.ttf"}) {
            try (InputStream in = name.startsWith("bad") ? new ByteArrayInputStream(new byte[16]) : app.getAssets().open("bundled/"+name)) {
                if (files.add(in,name)==null) duplicates++; else added++;
            } catch (IOException e) { failed++; }
        }
        assertEquals(2,added); assertEquals(1,duplicates); assertEquals(1,failed);
        File first = new File(dir,"OpenSans.ttf"), bad = new File(dir,"bad.ttf");
        Files.copy(first.toPath(),bad.toPath());
        try (RandomAccessFile out = new RandomAccessFile(bad,"rw")) {
            out.seek(20); out.writeInt(Integer.MAX_VALUE);
            assertNull(FontFiles.extension(bad));
            out.setLength((20<<20)+1); assertNull(FontFiles.extension(bad));
        }
        new AssetUpdater.LoadAssetsThread(app).run();
        assertFalse(MemeData.findFont(bad).fullPath.equals(bad));
        assertEquals(first, MemeData.findFont(first).fullPath);
        assertFalse(files.isTemplate(MemeData.getFonts().get(0).fullPath));
        FontsActivity ui = Robolectric.buildActivity(FontsActivity.class).setup().get();
        assertTrue(ui.list.getCount()>2);
        assertNotNull(ui.list.getAdapter().getView(0,null,ui.list));
        settings.setDefaultFont(first);
        assertEquals(first.getPath(),settings.newCaptionFont());
        CaptionDocument doc = new CaptionDocument(); doc.add(first.getPath());
        settings.saveLayout(bad,doc.layout());
        File renamed = files.rename(first,"Renamed"); settings.changeFontPath(first,renamed);
        assertEquals(renamed,settings.getDefaultFont());
        doc.loadLayout(settings.getLayout(bad)); assertEquals(renamed.getPath(),doc.boxes().get(0).font);
        assertTrue(files.delete(renamed)); settings.changeFontPath(renamed,null);
        assertNull(settings.getDefaultFont()); assertFalse(settings.newCaptionFont().equals(renamed.getPath()));
        ui.setIntent(new Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM,Uri.fromFile(bad)));
        assertTrue(ui.actions.receiveShare()); assertNull(ShadowDialog.getLatestDialog());
        ui.setIntent(new Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM,Uri.parse("content://fonts/item")));
        assertTrue(ui.actions.receiveShare());
        AlertDialog prompt = (AlertDialog)ShadowDialog.getLatestDialog();
        assertTrue(prompt.isShowing()); assertFalse(prompt.getButton(AlertDialog.BUTTON_NEUTRAL).isShown());
    }
}
