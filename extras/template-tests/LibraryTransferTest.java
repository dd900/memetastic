package net.gsantner.memetastic.service;

import android.graphics.Bitmap;
import net.gsantner.memetastic.data.CaptionDocument;
import net.gsantner.memetastic.util.AppSettings;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;
import java.nio.file.Files;
import java.util.zip.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=29) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LibraryTransferTest {
    AppSettings settings;
    File image;
    File sample = new File("build/transfer-v1.zip");

    @Before public void setup() throws Exception {
        settings = AppSettings.get();
        File folder = settings.getTemplateDirectory();
        folder.mkdirs();
        image = new File(folder, "test.png");
        try (OutputStream out = new FileOutputStream(image)) {
            assertTrue(Bitmap.createBitmap(50,50, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG,100,out));
        }
        File font = new File(folder, "sample.ttf");
        try (InputStream in = settings.getContext().getAssets().open("bundled/OpenSans.ttf")) {
            Files.copy(in, font.toPath());
        }
        CaptionDocument doc = new CaptionDocument();
        doc.add(font.getAbsolutePath());
        doc.selected().rotation = 37;
        doc.selected().text = "private caption";
        settings.toggleFavorite(image.getPath());
        settings.toggleHiddenMeme(image.getPath());
        settings.saveLayout(image, doc.layout());
        settings.toggleFavorite(new File(AssetUpdater.getBundledAssetsDir(settings), "Ben-Chang-aka-Senor-Chang.jpg").getPath());
    }

    private byte[] bytes(ZipFile zip, ZipEntry entry) throws Exception {
        byte[] data = new byte[(int)entry.getSize()];
        try (DataInputStream in = new DataInputStream(zip.getInputStream(entry))) { in.readFully(data); }
        return data;
    }

    @Test public void exportLibrary() throws Exception {
        try (OutputStream out = new FileOutputStream(sample)) { LibraryArchive.write(settings, out); }
        try (ZipFile zip = new ZipFile(sample)) {
            assertEquals(3, zip.size());
            String manifest = new String(bytes(zip, zip.getEntry("manifest.json")), "UTF-8");
            assertFalse(manifest.contains("private caption"));
            assertFalse(manifest.contains(image.getParent()));
            assertTrue(manifest.contains("Ben-Chang-aka-Senor-Chang.jpg"));
            assertTrue(manifest.contains("37"));
            ZipEntry entry = zip.stream().filter(z -> z.getName().startsWith("images/")).findFirst().get();
            assertArrayEquals(Files.readAllBytes(image.toPath()), bytes(zip, entry));
        }
    }

    @Test public void roundTripAcrossRoots() throws Exception {
        File source = new File("build/legacy-v1.zip");
        if (!source.exists()) {
            try (OutputStream out = new FileOutputStream(sample)) { LibraryArchive.write(settings,out); }
            source = sample;
        }
        byte[] archive = Files.readAllBytes(source.toPath());
        File dest = new File(settings.getContext().getFilesDir(), "restored");
        settings.getDefaultPreferences().edit().clear().putString("pref_key__template_directory", dest.getPath()).commit();
        assertTrue(dest.mkdirs());
        File collision = new File(dest,"test.png");
        assertTrue(collision.createNewFile());
        new AssetUpdater.LoadAssetsThread(settings.getContext()).run();
        LibraryArchive.Result result = LibraryArchive.restore(settings,new ByteArrayInputStream(archive));
        assertEquals(0,result.failed);
        assertTrue(settings.isFavorite(new File(AssetUpdater.getBundledAssetsDir(settings),"Ben-Chang-aka-Senor-Chang.jpg").getPath()));
        assertEquals(2,result.added); assertEquals(0,collision.length());
        File restored = new File(dest,"test (2).png");
        assertArrayEquals(Files.readAllBytes(image.toPath()),Files.readAllBytes(restored.toPath()));
        assertTrue(settings.isHidden(restored.getPath())); assertTrue(settings.isFavorite(restored.getPath()));
        CaptionDocument doc = new CaptionDocument(); doc.loadLayout(settings.getLayout(restored));
        assertEquals(37,doc.boxes().get(0).rotation);
        File font = new File(settings.getFontDirectory(),"sample.ttf");
        assertTrue(font.isFile()); assertEquals(font.getPath(),doc.boxes().get(0).font);
        doc.boxes().get(0).rotation = 65; settings.saveLayout(restored,doc.layout());
        LibraryArchive.Result again = LibraryArchive.restore(settings,new ByteArrayInputStream(archive));
        assertEquals(0,again.added); assertTrue(again.conflicts>0);
        assertEquals(doc.layout(),settings.getLayout(restored));
        settings.saveLayout(restored,null);
        settings.toggleFavorite(restored.getPath()); settings.toggleHiddenMeme(restored.getPath());
        LibraryArchive.restore(settings,new ByteArrayInputStream(archive));
        assertNull(settings.getLayout(restored));
        assertFalse(settings.isFavorite(restored.getPath())); assertFalse(settings.isHidden(restored.getPath()));
        reject(java.util.Arrays.copyOf(archive,archive.length-24));
    }

    private void reject(byte[] archive) throws Exception {
        try { LibraryArchive.restore(settings,new ByteArrayInputStream(archive)); fail(); }
        catch (IOException expected) { }
        assertTrue(image.exists());
    }

    @Test public void badArchives() throws Exception {
        for (String entry : new String[]{"../escape", "manifest.json", "oversized", "images/invalid", "duplicate"}) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
                zip.putNextEntry(new ZipEntry(entry.equals("oversized") ? "manifest.json" : entry));
                if (entry.equals("oversized")) zip.write(new byte[LibraryArchive.META+1]);
                else zip.write("{version:2,assets:[]}".getBytes("UTF-8"));
                if (entry.equals("duplicate")) {
                    zip.putNextEntry(new ZipEntry("duplicatX")); zip.write(1);
                }
            }
            reject(new String(bytes.toByteArray(),"ISO-8859-1").replace("duplicatX","duplicate").getBytes("ISO-8859-1"));
        }
    }

    @Test public void restoreDoesNotEvictEarlierFlags() throws Exception {
        ByteArrayOutputStream zip = new ByteArrayOutputStream(); LibraryArchive.write(settings,zip);
        settings.getDefaultPreferences().edit().clear().commit();
        for (int i=0; i<50; i++) { settings.toggleHiddenMeme("old"+i); settings.toggleFavorite("old"+i); }
        LibraryArchive.restore(settings,new ByteArrayInputStream(zip.toByteArray()));
        assertTrue(settings.isHidden(image.getPath())); assertTrue(settings.isFavorite(image.getPath()));
        for (int i=0; i<50; i++) { assertTrue(settings.isHidden("old"+i)); assertTrue(settings.isFavorite("old"+i)); }
    }

    @Test public void identicalFilesNeedUnambiguousDestination() throws Exception {
        ByteArrayOutputStream zip = new ByteArrayOutputStream(); LibraryArchive.write(settings,zip);
        settings.getDefaultPreferences().edit().clear().commit();
        File a = new File(image.getParentFile(),"A.png"), b = new File(image.getParentFile(),"B.png");
        Files.copy(image.toPath(),a.toPath()); assertTrue(image.renameTo(b));
        assertTrue(LibraryArchive.restore(settings,new ByteArrayInputStream(zip.toByteArray())).conflicts > 0);
        assertNull(settings.getLayout(a)); assertNull(settings.getLayout(b));
        assertTrue(b.renameTo(image));
        LibraryArchive.restore(settings,new ByteArrayInputStream(zip.toByteArray()));
        assertNotNull(settings.getLayout(image)); assertNull(settings.getLayout(a));
    }

    @Test public void invalidNeighborsAndMissingFace() throws Exception {
        File dir = image.getParentFile();
        assertTrue(new File(dir,"empty.png").createNewFile());
        assertTrue(new File(dir,"bad.ttf").createNewFile());
        CaptionDocument doc = new CaptionDocument(); doc.add(""); settings.saveLayout(image,doc.layout());
        new AssetUpdater.LoadAssetsThread(settings.getContext()).run();
        assertTrue(net.gsantner.memetastic.data.MemeData.getFonts().size() > 2);
        File backup = new File(dir,"check.zip");
        try (OutputStream out = new FileOutputStream(backup)) { assertEquals(2,LibraryArchive.write(settings,out)); }
        try (ZipFile zip = new ZipFile(backup)) {
            assertEquals(3,zip.size());
            String manifest = new String(bytes(zip,zip.getEntry("manifest.json")),"UTF-8");
            assertTrue(manifest.contains("OpenSans.ttf"));
        }
    }

    @Test public void failedExportKeepsOriginals() throws Exception {
        byte[] before = Files.readAllBytes(image.toPath());
        try {
            LibraryArchive.write(settings, new OutputStream() {
                public void write(int b) throws IOException { throw new IOException("full"); }
            });
            fail();
        } catch (IOException expected) { }
        assertArrayEquals(before, Files.readAllBytes(image.toPath()));
        assertTrue(settings.isFavorite(image.getPath()));
    }
}