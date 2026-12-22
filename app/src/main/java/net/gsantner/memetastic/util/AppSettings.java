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
package net.gsantner.memetastic.util;

import android.content.Context;
import android.os.Environment;

import net.gsantner.memetastic.App;
import net.gsantner.memetastic.data.CaptionDocument;
import net.gsantner.memetastic.data.MemeData;
import net.gsantner.memetastic.service.AssetUpdater;
import net.gsantner.memetastic.ui.MemeItemAdapter;
import net.gsantner.opoc.preference.SharedPreferencesPropertyBackend;

import java.io.File;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;

import io.github.dd900.memerrific.BuildConfig;
import io.github.dd900.memerrific.R;

public class AppSettings extends SharedPreferencesPropertyBackend {

    //#####################
    //## Methods
    //#####################
    public AppSettings(Context context) {
        super(context);

    }

    public static AppSettings get() {
        return new AppSettings(App.get());
    }

    private static String[] prepend(String[] values, String value) {
        List<String> list = new ArrayList<>(Arrays.asList(values));
        list.add(0, value);
        return list.toArray(new String[list.size()]);
    }

    public int getRenderQualityReal() {
        int val = getInt(R.string.pref_key__render_quality__percent, 24);
        return (int) (400 + (2100.0 * (val / 100.0)));
    }

    public int getThumbnailQualityReal() {
        // 24 should be 225. Mostly 3 will be on a phone, so 1080/3=360
        // Additional reduction of quality to ~2/3 is roughly 225
        // 150 is very fast loaded, but blurry, 200 is still a little blurry, 225 seems to be
        // a good tradeoff between quality (400-600) and speed (-125)
        int val = getInt(R.string.pref_key__thumbnail_quality__percent, 19);
        return (int) (100 + (939 * (val / 100.0)));
    }

    public void setLastUsedFont(String value) {
        setString(R.string.pref_key__last_used_font, value);
    }

    public String getLastUsedFont() {
        return getString(R.string.pref_key__last_used_font, "");
    }

    public void setFavoriteMemes(String[] value) {
        setStringArray(R.string.pref_key__favourite_meme_templates, value);
    }

    public String[] getFavoriteMemeTemplates() {
        return getStringArray(R.string.pref_key__favourite_meme_templates);
    }

    public void appendFavoriteMeme(String filepath) {
        String[] memes = prepend(getFavoriteMemeTemplates(), filepath);
        setFavoriteMemes(memes);
    }

    public boolean isFavorite(String filepath) {
        if (getFavoriteMemeTemplates() == null)
            return false;
        for (String s : getFavoriteMemeTemplates()) {
            if (s.equals(filepath))
                return true;
        }
        return false;
    }

    public boolean toggleFavorite(String filepath) {
        if (!isFavorite(filepath)) {
            appendFavoriteMeme(filepath);
            return true;
        }
        removeFavorite(filepath);
        return false;
    }

    public void removeFavorite(String filepath) {
        String[] favs = getFavoriteMemeTemplates();
        ArrayList<String> newFavs = new ArrayList<String>();

        for (String fav : favs) {
            if (!fav.equals(filepath))
                newFavs.add(fav);
        }
        setFavoriteMemes(newFavs.toArray(new String[newFavs.size()]));
    }

    private void setHiddenMemes(String[] hiddenMemes) {
        setStringArray(R.string.pref_key__hidden_meme_templates, hiddenMemes);
    }

    public String[] getHiddenMemesTemplate() {
        return getStringArray(R.string.pref_key__hidden_meme_templates);
    }

    private void appendHiddenMeme(String filepath) {
        String[] hiddenMeme = prepend(getHiddenMemesTemplate(), filepath);
        setHiddenMemes(hiddenMeme);

    }

    public boolean isHidden(String filePath) {
        String[] hiddenMemes = getHiddenMemesTemplate();

        if (hiddenMemes == null)
            return false;

        for (String hiddenPath : hiddenMemes) {
            if (filePath.equals(hiddenPath))
                return true;
        }
        return false;
    }

    public boolean toggleHiddenMeme(String filePath) {
        if (!isHidden(filePath)) {
            appendHiddenMeme(filePath);
            return true;
        }

        removeHiddenMeme(filePath);
        return false;
    }

    private void removeHiddenMeme(String filePath) {
        String[] hiddenMeme = getHiddenMemesTemplate();

        List<String> newHiddenMemes = new ArrayList<>();

        for (String hiddenPath : hiddenMeme) {
            if (!hiddenPath.equals(filePath)) {
                newHiddenMemes.add(hiddenPath);
            }
        }

        setHiddenMemes(newHiddenMemes.toArray(new String[newHiddenMemes.size()]));
    }

    private String layoutKey(File file) { return "caption-layout:" + file.getAbsolutePath(); }

    private String receiptKey(File file) { return "library-import:" + file.getAbsolutePath(); }

    public boolean wasImported(File file, String id) {
        return id.equals(getDefaultPreferences().getString(receiptKey(file), null));
    }

    public void markImported(File file, String id) {
        getDefaultPreferences().edit().putString(receiptKey(file),id).apply();
    }

    public String getLayout(File file) {
        return getDefaultPreferences().getString(layoutKey(file), null);
    }

    public void saveLayout(File file, String layout) {
        getDefaultPreferences().edit().putString(layoutKey(file), layout).apply();
    }

    public boolean changeTemplatePath(File file, File target) {
        if (file.equals(target)) return true;
        android.content.SharedPreferences.Editor edit = getDefaultPreferences().edit().remove(layoutKey(file));
        String receipt = getDefaultPreferences().getString(receiptKey(file), null);
        edit.remove(receiptKey(file));
        if (target != null) edit.putString(receiptKey(target), receipt);
        String layout = getLayout(file);
        if (target != null && layout != null) edit.putString(layoutKey(target), layout);
        for (int key : new int[]{R.string.pref_key__favourite_meme_templates, R.string.pref_key__hidden_meme_templates}) {
            List<String> paths = getStringList(key);
            if (paths.remove(file.getAbsolutePath())) {
                if (target != null && !paths.contains(target.getAbsolutePath())) paths.add(target.getAbsolutePath());
                edit.putString(rstr(key), android.text.TextUtils.join(ARRAY_SEPARATOR, paths));
            }
        }
        return edit.commit();
    }

    public void setLastSelectedTab(int value) {
        setInt(R.string.pref_key__last_selected_tab, value);
    }

    public int getLastSelectedTab() {
        return getInt(R.string.pref_key__last_selected_tab, 0);
    }

    public int getMemeListViewType() {
        return getIntOfStringPref(R.string.pref_key__memelist_view_type, MemeItemAdapter.VIEW_TYPE__PICTURE_GRID);
    }

    public int getGridColumnCountPortrait() {
        int count = getInt(R.string.pref_key__grid_column_count_portrait, -1);
        if (count == -1) {
            count = 3 + (int) Math.max(0, 0.5 * (ContextUtils.get().getEstimatedScreenSizeInches() - 5.0));
            setGridColumnCountPortrait(count);
        }
        return count;
    }

    public void setGridColumnCountPortrait(int value) {
        setInt(R.string.pref_key__grid_column_count_portrait, value);
    }

    public int getGridColumnCountLandscape() {
        int count = getInt(R.string.pref_key__grid_column_count_landscape, -1);
        if (count == -1) {
            count = (int) (getGridColumnCountPortrait() * 1.8);
            setGridColumnCountLandscape(count);
        }
        return count;
    }

    public void setGridColumnCountLandscape(int value) {
        setInt(R.string.pref_key__grid_column_count_landscape, value);
    }

    public boolean isAppFirstStart(boolean doSet) {
        boolean value = getBool(R.string.pref_key__app_first_start, true);
        if (doSet) {
            setBool(R.string.pref_key__app_first_start, false);
        }
        return value;
    }

    public boolean isAppCurrentVersionFirstStart(boolean doSet) {
        int value = getInt(R.string.pref_key__app_first_start_current_version, -1);
        boolean isFirstStart = value != BuildConfig.VERSION_CODE && !BuildConfig.IS_TEST_BUILD;
        if (doSet) {
            setInt(R.string.pref_key__app_first_start_current_version, BuildConfig.VERSION_CODE);
        }
        if (isFirstStart) {
            setLastArchiveCheckDate(new Date(0));
        }
        return isFirstStart;
    }

    public boolean isAutoSaveMeme() {
        return getBool(R.string.pref_key__auto_save_meme, false);
    }

    public int getDefaultMainMode() {
        return getIntOfStringPref(R.string.pref_key__default_main_mode, 0);
    }

    public boolean isShuffleTagLists() {
        return getBool(R.string.pref_key__is_shuffle_meme_tags, true);
    }

    public boolean isEditorStatusBarHidden() {
        return getBool(R.string.pref_key__is_editor_statusbar_hidden, false);
    }

    public boolean isOverviewStatusBarHidden() {
        return getBool(R.string.pref_key__is_overview_statusbar_hidden, false);
    }

    public String getLanguage() {
        return getString(R.string.pref_key__language, "");
    }

    public File defaultFonts() { return new File(getContext().getFilesDir(), "fonts"); }

    public File getFontDirectory() {
        String path = getString(R.string.pref_key__font_directory, "");
        return path.isEmpty() ? defaultFonts() : new File(path);
    }

    public boolean privateFonts() { return getFontDirectory().equals(defaultFonts()); }

    public File getDefaultFont() {
        String path = getDefaultPreferences().getString("default-font", null);
        return path == null ? null : new File(path);
    }

    public void setDefaultFont(File file) {
        getDefaultPreferences().edit().putString("default-font", file == null ? null : file.getPath()).apply();
    }

    public String newCaptionFont() {
        File pinned = getDefaultFont();
        MemeData.Font font = MemeData.findFont(pinned);
        if (font != null && font.fullPath.equals(pinned)) return pinned.getPath();
        font = MemeData.findFont(new File(getLastUsedFont()));
        return font == null ? "" : font.fullPath.getPath();
    }

    public void changeFontPath(File old, File target) {
        if (old.equals(getDefaultFont())) setDefaultFont(target);
        String replacement = target == null ? "" : target.getPath();
        if (old.getPath().equals(getLastUsedFont())) setLastUsedFont(replacement);
        android.content.SharedPreferences.Editor edit = getDefaultPreferences().edit();
        for (String key : getDefaultPreferences().getAll().keySet()) {
            if (!key.startsWith("caption-layout:")) continue;
            CaptionDocument doc = new CaptionDocument();
            doc.loadLayout(getDefaultPreferences().getString(key, null));
            boolean changed = false;
            for (CaptionDocument.Box box : doc.boxes()) {
                if (old.getPath().equals(box.font)) { box.font = replacement; changed = true; }
            }
            if (changed) edit.putString(key, doc.layout());
        }
        edit.apply();
    }

    public File defaultTemplates() {
        return new File(getContext().getFilesDir(), "templates");
    }

    public File getTemplateDirectory() {
        String path = getString(R.string.pref_key__template_directory, "");
        return path.isEmpty() ? defaultTemplates() : new File(path);
    }

    public boolean privateTemplates() {
        return getTemplateDirectory().equals(defaultTemplates());
    }

    public void setSaveDirectory(String value) {
        setString(R.string.pref_key__save_directory, value);
    }

    public File defaultSaveDirectory() {
        return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "memetastic");
    }

    public File getSaveDirectory() {
        String dir = getString(R.string.pref_key__save_directory, "");
        return dir.isEmpty() ? defaultSaveDirectory() : new File(dir);
    }

    public Date getLastAssetArchiveDate() throws ParseException {
        String date = getString(R.string.pref_key__latest_asset_archive_date, "");
        if (date.isEmpty()) {
            return new Date(0);
        }
        return AssetUpdater.FORMAT_MINUTE.parse(date);
    }

    public void setLastArchiveCheckDate(Date value) {
        setString(R.string.pref_key__latest_asset_archive_check_date, AssetUpdater.FORMAT_MINUTE.format(value));
    }

    public Date getLastAssetArchiveCheckDate() {
        String date = getString(R.string.pref_key__latest_asset_archive_check_date, "");
        if (date.isEmpty()) {
            return new Date(0);
        }
        try {
            return AssetUpdater.FORMAT_MINUTE.parse(date);
        } catch (ParseException e) {
            return new Date(0);
        }
    }

    public void setLastArchiveDate(Date value) {
        setString(R.string.pref_key__latest_asset_archive_date, AssetUpdater.FORMAT_MINUTE.format(value));
    }

    public boolean isMigrated() {
        return getBool(R.string.pref_key__is_migrated, false);
    }

    public void setMigrated(boolean value) {
        setBool(R.string.pref_key__is_migrated, value);
    }
}