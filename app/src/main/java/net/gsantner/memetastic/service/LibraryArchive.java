package net.gsantner.memetastic.service;

import net.gsantner.memetastic.util.AppSettings;
import net.gsantner.memetastic.data.CaptionDocument;
import org.json.*;
import java.io.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;

public final class LibraryArchive {
    static final int ITEM = 20 << 20, META = 4 << 20, TOTAL = 512 << 20, COUNT = 4096;

    static String id(byte[] data) throws IOException {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
            return android.util.Base64.encodeToString(digest, android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
        } catch (NoSuchAlgorithmException e) { throw new IOException(e); }
    }

    static int copy(InputStream in, OutputStream out, int max) throws IOException {
        byte[] buffer = new byte[16384];
        int count = 0, n;
        while ((n = in.read(buffer)) != -1) {
            if ((count += n) > max || Thread.currentThread().isInterrupted()) throw new IOException("Transfer limit");
            out.write(buffer, 0, n);
        }
        return count;
    }

    public static void write(AppSettings settings, OutputStream out) throws IOException {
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
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                try (InputStream in = new FileInputStream(file)) { copy(in, bytes, ITEM); }
                String key = (font ? "fonts/" : "images/") + id(bytes.toByteArray());
                if (written.add(key)) {
                    if (written.size() >= COUNT || (remaining -= bytes.size()) < 0) throw new IOException("Library too large");
                    zip.putNextEntry(new ZipEntry(key));
                    bytes.writeTo(zip);
                    zip.closeEntry();
                }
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
                    box.font = font != null ? font : "bundled/" + new File(box.font).getName();
                }
                if (!doc.boxes().isEmpty()) item.put("layout", new JSONArray(doc.layout()));
            }
            byte[] manifest = new JSONObject().put("version", 1).put("assets", records).toString().getBytes("UTF-8");
            if (manifest.length > META || manifest.length > remaining) throw new IOException("Manifest too large");
            zip.putNextEntry(new ZipEntry("manifest.json"));
            zip.write(manifest);
        } catch (JSONException e) { throw new IOException(e); }
    }
}
