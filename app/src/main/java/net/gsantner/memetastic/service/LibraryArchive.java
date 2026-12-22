package net.gsantner.memetastic.service;

import net.gsantner.memetastic.util.AppSettings;
import net.gsantner.memetastic.data.CaptionDocument;
import org.json.*;
import net.gsantner.memetastic.activity.TemplateActions;
import java.io.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;

public final class LibraryArchive {
    static final int ITEM = 20 << 20, META = 4 << 20, TOTAL = 512 << 20, COUNT = 4096;

    static int copy(InputStream in, OutputStream out, int max) throws IOException {
        byte[] buffer = new byte[16384];
        int count = 0, n;
        while ((n = in.read(buffer)) != -1) {
            if ((count += n) > max || Thread.currentThread().isInterrupted()) throw new IOException("Transfer limit");
            out.write(buffer, 0, n);
        }
        return count;
    }

    public static int write(AppSettings settings, OutputStream out) throws IOException {
        int skipped = 0;
        File folder = settings.getTemplateDirectory();
        File[] files = folder.listFiles();
        if (files == null) throw new IOException("Library unavailable");
        Map<String,String> fonts = new HashMap<>();
        Set<String> written = new HashSet<>();
        JSONArray records = new JSONArray();
        int remaining = TOTAL;
        try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(out))) {
            for (File file : files) {
                String name = file.getName().toLowerCase(Locale.ROOT);
                boolean font = name.matches(".+\\.(ttf|otf)");
                if (!font && !name.matches(".+\\.(png|jpe?g|webp)")) continue;
                if (!file.isFile() || !file.getCanonicalFile().equals(new File(folder.getCanonicalFile(), file.getName()))) throw new IOException("Invalid library entry");
                if (file.length() > ITEM || name.matches("(?s).*[\\p{Cc}\\\\].*")) { skipped++; continue; }
                File stage = File.createTempFile("export", ".part", settings.getContext().getCacheDir());
                String key;
                try {
                    MessageDigest digest = MessageDigest.getInstance("SHA-256");
                    try (InputStream in = new FileInputStream(file);
                         OutputStream dest = new DigestOutputStream(new FileOutputStream(stage),digest)) {
                        copy(in,dest,ITEM);
                    }
                    String extension = font ? FontFiles.extension(stage) : TemplateActions.imageType(stage);
                    if (extension == null) { skipped++; continue; }
                    key = (font ? "fonts/" : "images/") + encode(digest.digest());
                    if (written.add(key)) {
                        if (written.size() >= COUNT || (remaining -= stage.length()) < 0) throw new IOException("Library too large");
                        zip.putNextEntry(new ZipEntry(key));
                        try (InputStream in = new FileInputStream(stage)) { copy(in,zip,ITEM); }
                        zip.closeEntry();
                    }
                } catch (NoSuchAlgorithmException e) { throw new IOException(e); }
                finally { stage.delete(); }
                if (font) fonts.put(file.getAbsolutePath(), key);
                records.put(new JSONObject().put("key", key).put("name", file.getName()));
            }
            File bundled = AssetUpdater.getBundledAssetsDir(settings);
            Set<String> paths = new HashSet<>(Arrays.asList(settings.getFavoriteMemeTemplates()));
            paths.addAll(Arrays.asList(settings.getHiddenMemesTemplate()));
            for (String key : settings.getDefaultPreferences().getAll().keySet()) {
                if (key.startsWith("caption-layout:")) paths.add(key.substring("caption-layout:".length()));
            }
            for (String path : paths) {
                File file = new File(path);
                if (bundled.equals(file.getParentFile())) records.put(new JSONObject().put("key", "bundled/" + file.getName()).put("name", file.getName()));
            }
            if (records.length() >= COUNT) throw new IOException("Too many assets");
            for (int i = 0; i < records.length(); i++) {
                JSONObject item = records.getJSONObject(i);
                String key = item.getString("key");
                if (key.startsWith("fonts/")) continue;
                File image = new File(key.startsWith("bundled/") ? bundled : folder, item.getString("name"));
                item.put("favorite", settings.isFavorite(image.getPath())).put("hidden", settings.isHidden(image.getPath()));
                CaptionDocument doc = new CaptionDocument();
                doc.loadLayout(settings.getLayout(image));
                for (CaptionDocument.Box box : doc.boxes()) {
                    String font = fonts.get(box.font);
                    File face = new File(box.font);
                    box.font = font != null ? font : "bundled/" + (bundled.equals(face.getParentFile()) && face.isFile() ? face.getName() : "OpenSans.ttf");
                }
                if (!doc.boxes().isEmpty()) item.put("layout", new JSONArray(doc.layout()));
            }
            byte[] manifest = new JSONObject().put("version", 1).put("assets", records).toString().getBytes("UTF-8");
            if (manifest.length > META || manifest.length > remaining) throw new IOException("Manifest too large");
            zip.putNextEntry(new ZipEntry("manifest.json"));
            zip.write(manifest);
        } catch (JSONException e) { throw new IOException(e); }
        return skipped;
    }
    private static String encode(byte[] digest) {
        return android.util.Base64.encodeToString(digest, android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
    }

    public static class Result {
        public int added, skipped, conflicts, failed;
    }

    private static boolean safeName(String name) {
        return !name.isEmpty() && !name.equals(".") && !name.equals("..") && !name.matches("(?s).*[\\p{Cc}/\\\\].*");
    }

    public static Result restore(AppSettings settings, InputStream input) throws IOException {
        File cache = settings.getContext().getCacheDir();
        File archive = File.createTempFile("library", ".zip", cache);
        Map<String,File> staged = new HashMap<>();
        try {
            try (OutputStream out = new FileOutputStream(archive)) { copy(input, out, TOTAL + META); }
            JSONObject manifest = null;
            try (ZipFile zip = new ZipFile(archive)) {
                if (zip.size() > COUNT) throw new IOException("Too many entries");
                int remaining = TOTAL;
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    String key = entry.getName();
                    boolean meta = key.equals("manifest.json");
                    if (meta ? manifest != null : staged.containsKey(key) || !key.matches("(images|fonts)/[A-Za-z0-9_-]{43}"))
                        throw new IOException("Unexpected entry");
                    int limit = Math.min(remaining, meta ? META : ITEM);
                    if (entry.getSize() <= 0 || entry.getSize() > limit) throw new IOException("Invalid size");
                    CRC32 crc = new CRC32();
                    try (InputStream in = new CheckedInputStream(zip.getInputStream(entry), crc)) {
                        if (meta) {
                            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                            if (copy(in, bytes, limit) != entry.getSize()) throw new IOException("Short manifest");
                            manifest = new JSONObject(bytes.toString("UTF-8"));
                        } else {
                            File file = File.createTempFile("asset", ".part", cache);
                            staged.put(key, file);
                            MessageDigest digest = MessageDigest.getInstance("SHA-256");
                            try (OutputStream out = new DigestOutputStream(new FileOutputStream(file),digest)) {
                                if (copy(in, out, limit) != entry.getSize()) throw new IOException("Short entry");
                            }
                            if (!key.endsWith("/" + encode(digest.digest()))) throw new IOException("Content mismatch");
                            String ext = key.startsWith("fonts/") ? FontFiles.extension(file) : TemplateActions.imageType(file);
                            if (ext == null) throw new IOException("Unsupported file");
                        }
                    }
                    if (crc.getValue() != entry.getCrc()) throw new IOException("Damaged entry");
                    remaining -= entry.getSize();
                }
            }
            if (manifest == null || manifest.getInt("version") != 1) throw new IOException("Unknown library");
            JSONArray records = manifest.getJSONArray("assets");
            if (records.length() >= COUNT) throw new IOException("Too many records");
            Map<Integer,CaptionDocument> layouts = new HashMap<>();
            Set<String> referenced = new HashSet<>();
            for (int i = 0; i < records.length(); i++) {
                JSONObject item = records.getJSONObject(i);
                String key = item.getString("key"), name = item.getString("name");
                if (!safeName(name)) throw new IOException("Invalid filename");
                if (staged.containsKey(key)) referenced.add(key);
                else if (!key.equals("bundled/" + name) || !name.matches("(?i).+\\.(png|jpe?g|webp)")) throw new IOException("Missing asset");
                if (key.startsWith("fonts/")) continue;
                item.getBoolean("hidden"); item.getBoolean("favorite");
                if (!item.has("layout")) continue;
                JSONArray boxes = item.getJSONArray("layout");
                CaptionDocument doc = new CaptionDocument();
                doc.loadLayout(boxes.toString());
                if (doc.boxes().size() != boxes.length()) throw new IOException("Invalid layout");
                for (CaptionDocument.Box box : doc.boxes()) {
                    if (box.font.startsWith("bundled/") && safeName(box.font.substring(8))) continue;
                    if (!box.font.startsWith("fonts/") || !staged.containsKey(box.font)) throw new IOException("Unknown font");
                }
                layouts.put(i,doc);
            }
            if (referenced.size() != staged.size()) throw new IOException("Unlisted assets");
            return install(settings, records, staged, layouts);
        } catch (JSONException | NoSuchAlgorithmException | RuntimeException e) {
            throw new IOException("Invalid library", e);
        } finally {
            archive.delete();
            for (File file : staged.values()) file.delete();
        }
    }

    private static Result install(AppSettings settings, JSONArray records, Map<String,File> staged,
                                  Map<Integer,CaptionDocument> layouts) throws JSONException {
        Result result = new Result();
        File bundled = AssetUpdater.getBundledAssetsDir(settings);
        TemplateFiles fonts = FontFiles.library(settings);
        TemplateFiles images = new TemplateFiles(settings.getTemplateDirectory(), TemplateActions::imageType);
        Map<String,File> installed = new HashMap<>();
        synchronized (TemplateFiles.class) {
            for (boolean font : new boolean[]{true,false}) for (int i = 0; i < records.length(); i++) {
                JSONObject item = records.getJSONObject(i);
                String key = item.getString("key"), name = item.getString("name");
                if (font != key.startsWith("fonts/")) continue;
                try {
                    File target = font ? installed.get(key) : null;
                    boolean added = false;
                    if (key.startsWith("bundled/")) {
                        target = new File(bundled,name);
                        if (!target.isFile()) { result.failed++; continue; }
                    } else if (target == null) {
                        File[] existing = new File[1];
                        try (InputStream in = new FileInputStream(staged.get(key))) {
                            target = (font ? fonts : images).add(in,name,existing);
                        }
                        added = target != null;
                        if (!added) target = existing[0];
                        if (font) installed.put(key,target);
                    }
                    if (added) result.added++;
                    if (!font) {
                        boolean previous = !added && settings.wasImported(target,key);
                        CaptionDocument doc = layouts.get(i);
                        if (doc != null) {
                            for (CaptionDocument.Box box : doc.boxes()) {
                                File face = box.font.startsWith("bundled/") ? new File(bundled,box.font.substring(8)) : installed.get(box.font);
                                if (face == null) throw new IOException("Font unavailable");
                                box.font = face.getPath();
                            }
                            String current = settings.getLayout(target);
                            if (current != null && !current.equals(doc.layout())) { result.conflicts++; continue; }
                            if (!previous && current == null) settings.saveLayout(target,doc.layout());
                        }
                        if (previous) { result.skipped++; continue; }
                        String path = target.getPath();
                        if (item.getBoolean("favorite") && !settings.isFavorite(path)) settings.toggleFavorite(path);
                        if (item.getBoolean("hidden") && !settings.isHidden(path)) settings.toggleHiddenMeme(path);
                        settings.markImported(target,key);
                    }
                    if (!added) result.skipped++;
                } catch (TemplateFiles.AmbiguousMatch conflict) { result.conflicts++; }
                catch (IOException | RuntimeException failure) { result.failed++; }
            }
        }
        return result;
    }
}
