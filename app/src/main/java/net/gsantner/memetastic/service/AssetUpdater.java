/*#######################################################
 *
 *   Maintained 2016-2023 by Gregor Santner <gsantner AT mailbox DOT org>
 *
 *   License of this file: GNU GPLv3
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
#########################################################*/
package net.gsantner.memetastic.service;


import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Typeface;

import net.gsantner.memetastic.activity.MainActivity;
import net.gsantner.memetastic.data.MemeConfig;
import net.gsantner.memetastic.data.MemeData;
import net.gsantner.memetastic.util.AppCast;
import net.gsantner.memetastic.util.AppSettings;
import net.gsantner.memetastic.util.PermissionChecker;
import net.gsantner.opoc.util.FileUtils;
import net.gsantner.opoc.util.NetworkUtils;
import net.gsantner.opoc.util.ZipUtils;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;

import io.github.dd900.memerrific.R;

@SuppressLint("SimpleDateFormat")
public class AssetUpdater {
    public static final SimpleDateFormat FORMAT_MINUTE = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm");
    public static final SimpleDateFormat FORMAT_MINUTE_FILE = new SimpleDateFormat("yyyy-MM-dd'T'HH-mm-ss");

    private static final String URL_ARCHIVE_ZIP = "https://github.com/gsantner/memetastic-assets/archive/master.zip";
    private static final String URL_API = "https://api.github.com/repos/gsantner/memetastic-assets";
    static final String MEMETASTIC_CONFIG_FILE = "+0A_memetastic.conf.json";
    private final static String[] MEMETASTIC_IMAGES_EXTS = {"png", "jpg", "jpeg", "webp"};
    private final static String[] MEMETASTIC_FONT_EXTS = {"otf", "ttf"};

    public static File getDownloadedAssetsDir(AppSettings appSettings) {
        return new File(new File(appSettings.getSaveDirectory(), ".downloads"), "memetastic-assets");
    }

    public static File getCustomAssetsDir(AppSettings appSettings) {
        return appSettings.getTemplateDirectory();
    }

    public static File getBundledAssetsDir(AppSettings appSettings) {
        return new File(appSettings.getContext().getCacheDir(), "bundled");
    }

    public static File getMemesDir(AppSettings appSettings) {
        return appSettings.getSaveDirectory();
    }

    public static File index(AppSettings settings, File folder, boolean templates) {
        String id = java.util.UUID.nameUUIDFromBytes(folder.getAbsolutePath().getBytes(java.nio.charset.Charset.forName("UTF-8"))).toString();
        File dir = new File(settings.getContext().getFilesDir(), (templates ? "templates-" : "memes-") + id);
        return new File(dir, MEMETASTIC_CONFIG_FILE);
    }

    public static class UpdateThread extends Thread {
        public static final int ASSET_DOWNLOAD_REQUEST__FAILED = -1;
        public static final int ASSET_DOWNLOAD_REQUEST__CHECKING = 1;
        public static final int ASSET_DOWNLOAD_REQUEST__DO_DOWNLOAD_ASK = 2;
        public static final int DOWNLOAD_STATUS__DOWNLOADING = 1;
        public static final int DOWNLOAD_STATUS__UNZIPPING = 2;
        public static final int DOWNLOAD_STATUS__FINISHED = 3;
        public static final int DOWNLOAD_STATUS__FAILED = -1;


        private static boolean _isAlreadyDownloading = false;

        private boolean _doDownload;
        private Context _context;
        private AppSettings _appSettings;
        private int _lastPercent = -1;

        public UpdateThread(Context context, boolean doDownload) {
            _doDownload = doDownload;
            _context = context;
            _appSettings = AppSettings.get();
        }

        @Override
        public void run() {
            if (PermissionChecker.hasExtStoragePerm(_context)) {
                if (MainActivity.LOCAL_ONLY_MODE || MainActivity.DISABLE_ONLINE_ASSETS) {
                    return;
                }
                AppCast.ASSET_DOWNLOAD_REQUEST.send(_context, ASSET_DOWNLOAD_REQUEST__CHECKING);
                String apiJsonS = NetworkUtils.performCall(URL_API, NetworkUtils.GET);
                try {
                    JSONObject apiJson = new JSONObject(apiJsonS);
                    String lastUpdate = apiJson.getString("pushed_at");
                    int datesubstrindex = lastUpdate.indexOf(":", lastUpdate.indexOf(":") + 1);
                    Date date = FORMAT_MINUTE.parse(lastUpdate.substring(0, datesubstrindex));
                    if (date.after(_appSettings.getLastAssetArchiveDate())) {
                        _appSettings.setLastArchiveCheckDate(new Date(System.currentTimeMillis()));
                        if (!_doDownload) {
                            AppCast.ASSET_DOWNLOAD_REQUEST.send(_context, ASSET_DOWNLOAD_REQUEST__DO_DOWNLOAD_ASK);
                        } else {
                            doDownload(date);
                            new LoadAssetsThread(_context).start();
                        }
                    }
                    return;
                } catch (JSONException | ParseException e) {
                    e.printStackTrace();
                }
            }
            AppCast.ASSET_DOWNLOAD_REQUEST.send(_context, ASSET_DOWNLOAD_REQUEST__FAILED);
        }


        @SuppressWarnings("ResultOfMethodCallIgnored")
        private synchronized void doDownload(Date date) throws ParseException {
            if (_isAlreadyDownloading || date.before(_appSettings.getLastAssetArchiveDate())) {
                return;
            }
            _isAlreadyDownloading = true;
            File templatesDir = getDownloadedAssetsDir(_appSettings);
            File file = new File(_appSettings.getSaveDirectory(), ".downloads");
            MemeData.getFonts().clear();
            MemeData.getImages().clear();
            MemeData.clearImagesWithTags();
            FileUtils.deleteRecursive(file);
            boolean ok = false;
            if ((file.exists() || file.mkdirs()) && (templatesDir.exists() || templatesDir.mkdirs())) {
                // Download
                _lastPercent = -1;
                AppCast.DOWNLOAD_STATUS.send(_context, DOWNLOAD_STATUS__DOWNLOADING, 0);
                file = new File(file, FORMAT_MINUTE_FILE.format(date) + ".memetastic.zip");
                ok = NetworkUtils.downloadFile(URL_ARCHIVE_ZIP, file, (aFloat) -> {
                    int perc = (int) (aFloat * 100);
                    if (_lastPercent != perc) {
                        _lastPercent = (perc);
                        AppCast.DOWNLOAD_STATUS.send(_context, DOWNLOAD_STATUS__DOWNLOADING, _lastPercent * 3 / 4);
                    }
                });

                // Unpack
                _lastPercent = -1;
                AppCast.DOWNLOAD_STATUS.send(_context, DOWNLOAD_STATUS__UNZIPPING, 75);
                if (ok) {
                    ok = ZipUtils.unzip(file, templatesDir, true, (aFloat) -> {
                        int perc = (int) (aFloat * 100);
                        if (_lastPercent != perc) {
                            _lastPercent = perc;
                            AppCast.DOWNLOAD_STATUS.send(_context, DOWNLOAD_STATUS__UNZIPPING, 75 + _lastPercent / 4);
                        }

                    });
                }
                AppCast.DOWNLOAD_STATUS.send(_context, ok ? DOWNLOAD_STATUS__FINISHED : DOWNLOAD_STATUS__FAILED, 100);
                _appSettings.setLastArchiveDate(date);
                _isAlreadyDownloading = false;
            }
        }
    }

    public static class LoadAssetsThread extends Thread {

        private Context _context;
        private AppSettings _appSettings;
        private String[] _tagKeys;

        public LoadAssetsThread(Context context) {
            _context = context.getApplicationContext();
            _appSettings = AppSettings.get();
            _tagKeys = context.getResources().getStringArray(R.array.meme_tags__keys);
        }

        @Override
        public void run() {
            // An import may finish during startup; never drop its refresh.
            synchronized (LoadAssetsThread.class) {
                load();
            }
        }

        private void load() {
            List<MemeData.Font> fonts = MemeData.getFonts();
            List<MemeData.Image> images = MemeData.getImages();
            fonts.clear();
            images.clear();
            MemeData.setWasInit(false);

            boolean permGranted = PermissionChecker.hasExtStoragePerm(_context);


            MemeData.getCreatedMemes().clear();
            File saved = getMemesDir(_appSettings), custom = getCustomAssetsDir(_appSettings);
            if (permGranted) {
                loadConfigFromFolder(saved, new ArrayList<MemeData.Font>(), MemeData.getCreatedMemes(), index(_appSettings, saved, false));
            }
            if (permGranted || _appSettings.privateTemplates()) {
                loadConfigFromFolder(custom, fonts, images, index(_appSettings, custom, true));
            }
            loadBundledAssets(fonts, images);
            loadConfigFromFolder(getBundledAssetsDir(_appSettings), fonts, images, null);
            if (permGranted || _appSettings.privateFonts()) {
                File dir = _appSettings.getFontDirectory();
                TemplateFiles library = FontFiles.library(_appSettings);
                File[] files = dir.listFiles();
                if (files != null) for (File file : files) {
                    try {
                        if (!library.isTemplate(file) || !file.isFile() || !file.getCanonicalFile().equals(new File(dir.getCanonicalFile(),file.getName()))
                                || FontFiles.extension(file) == null) continue;
                        MemeData.Font font = new MemeData.Font();
                        font.fullPath = file;
                        font.conf = generateFontEntry(dir,file.getName());
                        font.typeFace = Typeface.createFromFile(file);
                        fonts.add(font);
                    } catch (IOException | RuntimeException ignored) { /* Skip unreadable fonts individually. */ }
                }
            }
            MemeData.clearImagesWithTags();
            MemeData.setWasInit(true);
            AppCast.ASSETS_LOADED.send(_context);
        }

        private void loadConfigFromFolder(File folder, List<MemeData.Font> dataFonts, List<MemeData.Image> dataImages, File configFile) {
            if (!folder.exists() && !folder.mkdirs()) {
                return;
            }
            String[] entries = folder.list();
            if (entries == null) {
                return;
            }

            MemeConfig.Config conf = null;
            boolean library = configFile != null;
            if (!library) configFile = new File(folder, MEMETASTIC_CONFIG_FILE);
            if (configFile.exists()) {
                try {
                    String contents = FileUtils.readTextFile(configFile);
                    JSONObject json = new JSONObject(contents);
                    conf = new MemeConfig.Config().fromJson(json);
                } catch (Exception ignored) {
                }
            }

            // Create new if empty
            if (conf == null) {
                conf = new MemeConfig.Config();
                conf.setFonts(new ArrayList<MemeConfig.Font>());
                conf.setImages(new ArrayList<MemeConfig.Image>());
            }

            boolean assetsChanged = checkForNewAssets(folder, conf, entries);

            for (MemeConfig.Font confFont : conf.getFonts()) {
                if (library) break;
                MemeData.Font dataFont = new MemeData.Font();
                dataFont.conf = confFont;
                dataFont.fullPath = new File(folder, confFont.getFilename());
                if (dataFont.fullPath.isFile()) {
                    dataFont.typeFace = Typeface.createFromFile(dataFont.fullPath);
                    if (!dataFonts.contains(dataFont)) {
                        dataFonts.add(dataFont);
                    }
                } else {
                    assetsChanged = true;
                }
            }

            Iterator<MemeConfig.Image> records = conf.getImages().iterator();
            while (records.hasNext()) {
                MemeConfig.Image confImage = records.next();
                MemeData.Image dataImage = new MemeData.Image();
                dataImage.conf = confImage;
                dataImage.fullPath = new File(folder, confImage.getFilename());
                dataImage.isTemplate = true;
                if ((!library || !confImage.getFilename().contains("/")) && dataImage.fullPath.isFile()) {
                    if (!dataImages.contains(dataImage)) {
                        dataImages.add(dataImage);
                    }
                } else {
                    if (library) records.remove();
                    assetsChanged = true;
                }
            }

            if (assetsChanged) {
                try {
                    configFile.getParentFile().mkdirs();
                    FileUtils.writeFile(configFile, conf.toJson().toString());
                } catch (Exception ignored) {
                }
            }
        }

        private boolean checkForNewAssets(File folder, MemeConfig.Config conf, String[] entries) {
            boolean assetsChanged = false;
            ArrayList<String> files = new ArrayList<>();
            for (String name : entries) {
                if (new File(folder, name).isFile()) files.add(name);
            }

            // Check if all fonts and images are indexed
            for (MemeConfig.Font data : conf.getFonts()) {
                if (files.contains(data.getFilename())) {
                    files.remove(data.getFilename());
                }
            }
            for (MemeConfig.Image data : conf.getImages()) {
                if (files.contains(data.getFilename())) {
                    files.remove(data.getFilename());
                }
            }

            // Index everything not indexed yet
            for (String filename : files) {
                String flc = filename.toLowerCase();
                for (String ext : MEMETASTIC_IMAGES_EXTS) {
                    if (flc.endsWith("." + ext)) {
                        MemeConfig.Image image = generateImageEntry(folder, filename, _tagKeys);
                        if (image != null) {
                            conf.getImages().add(image);
                            assetsChanged = true;
                        }
                    }
                }
                if (folder.equals(getBundledAssetsDir(_appSettings))) for (String ext : MEMETASTIC_FONT_EXTS) {
                    if (flc.endsWith("." + ext)) {
                        MemeConfig.Font font = generateFontEntry(folder, filename);
                        if (font != null) {
                            conf.getFonts().add(font);
                            assetsChanged = true;
                        }
                    }
                }
            }
            return assetsChanged;
        }

        @SuppressWarnings("ResultOfMethodCallIgnored")
        private void loadBundledAssets(List<MemeData.Font> fonts, List<MemeData.Image> images) {
            AssetManager assetManager = _context.getAssets();
            File config = new File(getBundledAssetsDir(_appSettings), MEMETASTIC_CONFIG_FILE);
            config.delete();
            try {
                File cacheDir = getBundledAssetsDir(_appSettings);
                if (cacheDir.exists() || cacheDir.mkdirs()) {
                    for (String assetFilename : assetManager.list("bundled")) {
                        InputStream is = assetManager.open("bundled/" + assetFilename);
                        byte[] data = FileUtils.readCloseBinaryStream(is);
                        FileUtils.writeFile(new File(cacheDir, assetFilename), data);
                    }
                }
            } catch (IOException ignored) {
            }
        }

    }

    public static MemeConfig.Font generateFontEntry(File folder, String filename) {
        MemeConfig.Font confFont = new MemeConfig.Font();
        confFont.setFilename(filename);
        confFont.setTitle(filename.substring(0, filename.lastIndexOf(".")).replace("_", " "));

        return confFont;
    }

    public static MemeConfig.Image generateImageEntry(File folder, String filename, String[] tagKeys) {
        ArrayList<String> tags = new ArrayList<>();

        // animals__advice_mallard.jpg --> tag animals recognized
        String[] nameSplits = filename.split("__");
        for (String tagKey : tagKeys) {
            for (String nameSplit : nameSplits) {
                if (nameSplit.equals(tagKey)) {
                    tags.add(tagKey);
                }
            }
        }

        if (tags.isEmpty()) {
            tags.add(MemeConfig.Image.IMAGE_TAG_OTHER);
        }

        // Match Image.fromJson so new files appear before the next launch.
        if (!tags.contains("all")) tags.add("all");
        MemeConfig.Image confImage = new MemeConfig.Image();
        confImage.setCaptions(new ArrayList<MemeConfig.Caption>());
        confImage.setFilename(filename);
        confImage.setTags(tags);
        confImage.setTitle(filename.substring(0, filename.lastIndexOf(".")).replace("_", " "));

        return confImage;
    }
}