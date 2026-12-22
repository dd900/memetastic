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
package net.gsantner.memetastic.activity;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.support.design.widget.AppBarLayout;
import android.support.v4.app.FragmentTransaction;
import android.support.v7.app.AppCompatActivity;
import android.support.v7.preference.Preference;
import android.support.v7.preference.PreferenceFragmentCompat;
import android.support.v7.preference.PreferenceScreen;
import android.support.v7.widget.Toolbar;
import android.text.TextUtils;
import android.view.View;

import net.gsantner.memetastic.service.AssetUpdater;
import net.gsantner.memetastic.service.ThumbnailCleanupTask;
import net.gsantner.memetastic.util.AppSettings;
import net.gsantner.memetastic.util.PermissionChecker;
import net.gsantner.opoc.preference.GsPreferenceFragmentCompat;
import net.gsantner.opoc.preference.SharedPreferencesPropertyBackend;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Date;
import android.os.Environment;
import android.support.v7.app.AlertDialog;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;

import butterknife.BindView;
import butterknife.ButterKnife;
import io.github.dd900.memerrific.R;

public class SettingsActivity extends AppCompatActivity {
    static final int ACTIVITY_ID = 10;

    static class RESULT {
        static final int NOCHANGE = -1;
        static final int CHANGE = 1;
        static final int CHANGE_RESTART = 2;
    }

    @BindView(R.id.settings__appbar)
    protected AppBarLayout appBarLayout;
    @BindView(R.id.settings__toolbar)
    protected Toolbar toolbar;

    private AppSettings appSettings;
    public static int activityRetVal = RESULT.NOCHANGE;

    public void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.settings__activity);
        ButterKnife.bind(this);
        toolbar.setTitle(R.string.settings);
        setSupportActionBar(toolbar);
        appSettings = AppSettings.get();
        toolbar.setNavigationIcon(getResources().getDrawable(R.drawable.ic_arrow_back_white_48px));
        toolbar.setNavigationOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                SettingsActivity.this.onBackPressed();
            }
        });
        activityRetVal = b == null ? RESULT.NOCHANGE : b.getInt("settingsResult", RESULT.NOCHANGE);
        showFragment(SettingsFragmentMaster.TAG, false);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("settingsResult", activityRetVal);
        super.onSaveInstanceState(state);
    }

    @Override
    public void onBackPressed() {
        GsPreferenceFragmentCompat prefFrag = (GsPreferenceFragmentCompat) getSupportFragmentManager().findFragmentByTag(SettingsFragmentMaster.TAG);
        if (prefFrag != null && prefFrag.canGoBack()) {
            prefFrag.goBack();
            return;
        }
        super.onBackPressed();
    }

    protected void showFragment(String tag, boolean addToBackStack) {
        GsPreferenceFragmentCompat fragment = (GsPreferenceFragmentCompat) getSupportFragmentManager().findFragmentByTag(tag);
        if (fragment == null) {
            switch (tag) {
                case SettingsFragmentMaster.TAG:
                default:
                    fragment = new SettingsFragmentMaster();
                    toolbar.setTitle(R.string.settings);
                    break;
            }
        }
        FragmentTransaction t = getSupportFragmentManager().beginTransaction();
        if (addToBackStack) {
            t.addToBackStack(tag);
        }
        t.replace(R.id.settings__fragment_container, fragment, tag).commit();
    }

    @Override
    protected void onStop() {
        setResult(activityRetVal);
        super.onStop();
    }

    public static class SettingsFragmentMaster extends GsPreferenceFragmentCompat {
        public static final String TAG = "SettingsFragmentMaster";

        @Override
        protected void onPreferenceChanged(SharedPreferences prefs, String key) {
            if (activityRetVal == RESULT.NOCHANGE) {
                activityRetVal = RESULT.CHANGE;
            }
        }

        @Override
        public int getPreferenceResourceForInflation() {
            return R.xml.preferences_master;
        }

        @Override
        public String getFragmentTag() {
            return TAG;
        }

        @Override
        protected SharedPreferencesPropertyBackend getAppSettings(Context context) {
            return new AppSettings(context);
        }

        @SuppressLint("ApplySharedPref")
        @Override
        public Boolean onPreferenceClicked(Preference preference, String key, int keyResId) {
            if (isAdded() && preference.hasKey()) {
                Context context = getActivity();
                AppSettings settings = AppSettings.get();


                if (eq(key, R.string.pref_key__save_directory) || eq(key, R.string.pref_key__template_directory) || eq(key, R.string.pref_key__font_directory)) {
                    chooseFolder(preference);
                    return true;
                }
                if (eq(key, R.string.pref_key__memelist_view_type)) {
                    activityRetVal = RESULT.CHANGE_RESTART;
                }
                if (eq(key, R.string.pref_key__cleanup_thumbnails)) {
                    new ThumbnailCleanupTask(context).start();
                    return true;
                }
                if (eq(key, R.string.pref_key__is_overview_statusbar_hidden)) {
                    activityRetVal = RESULT.CHANGE_RESTART;
                }
                if (eq(key, R.string.pref_key__language)) {
                    activityRetVal = RESULT.CHANGE_RESTART;
                }
                if (eq(key, R.string.pref_key__download_assets_try)) {
                    if (PermissionChecker.doIfPermissionGranted(getActivity())) {
                        Date zero = new Date(0);
                        settings.setLastArchiveCheckDate(zero);
                        settings.setLastArchiveDate(zero);
                        settings.getDefaultPreferences().edit().commit();
                        new AssetUpdater.UpdateThread(context, true).start();
                        getActivity().finish();
                    }
                }
            }
            return null;
        }

        private void chooseFolder(Preference pref) {
            boolean templates = eq(pref.getKey(), R.string.pref_key__template_directory);
            boolean fonts = eq(pref.getKey(), R.string.pref_key__font_directory);
            AppSettings settings = AppSettings.get();
            File current = fonts ? settings.getFontDirectory() : templates ? settings.getTemplateDirectory() : settings.getSaveDirectory();
            File third = fonts ? settings.getSaveDirectory() : settings.getFontDirectory();
            File other = templates ? settings.getSaveDirectory() : settings.getTemplateDirectory();
            File reset = fonts ? settings.defaultFonts() : templates ? settings.defaultTemplates() : settings.defaultSaveDirectory();
            SettingsActivity activity = (SettingsActivity) getActivity();
            LinearLayout content = new LinearLayout(activity);
            content.setOrientation(LinearLayout.VERTICAL);
            EditText path = new EditText(activity);
            path.setSingleLine();
            path.setId(android.R.id.edit);
            path.setContentDescription(pref.getTitle());
            content.addView(path);
            ListView folders = new ListView(activity);
            folders.setId(android.R.id.list);
            content.addView(folders);
            AlertDialog dialog = new AlertDialog.Builder(activity).setTitle(pref.getTitle())
                    .setMessage(R.string.folder_hint).setView(content)
                    .setPositiveButton(android.R.string.ok, null)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setNeutralButton(R.string.reset_folder, null).show();
            browse(dialog, folders, path, (templates && settings.privateTemplates()) || (fonts && settings.privateFonts())
                    ? Environment.getExternalStorageDirectory() : current);
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                if (reset.equals(other) || reset.equals(third)) path.setError(getString(R.string.folder_error));
                else applyFolder(pref, dialog, "");
            });
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
                if (!PermissionChecker.doIfPermissionGranted(activity)) return;
                File chosen = new File(path.getText().toString());
                button.setEnabled(false);
                android.os.AsyncTask.execute(() -> {
                    String valid = null;
                    try {
                        File dir = chosen.getCanonicalFile();
                        if (chosen.isAbsolute() && dir.isDirectory() && dir.canRead() && dir.canWrite()
                                && !dir.equals(other.getCanonicalFile()) && !dir.equals(third.getCanonicalFile())
                                && !(dir.getPath() + "/").startsWith(activity.getApplicationInfo().dataDir + "/")
                                && File.createTempFile(".memetastic", ".tmp", dir).delete()) valid = dir.getPath();
                    } catch (IOException | SecurityException ignored) { }
                    String result = valid;
                    activity.runOnUiThread(() -> {
                        if (!isAdded() || !dialog.isShowing()) return;
                        button.setEnabled(true);
                        if (result == null) path.setError(getString(R.string.folder_error));
                        else applyFolder(pref, dialog, result);
                    });
                });
            });
        }

        private void applyFolder(Preference pref, AlertDialog dialog, String path) {
            AppSettings.get().getDefaultPreferences().edit().putString(pref.getKey(), path).apply();
            activityRetVal = RESULT.CHANGE_RESTART;
            doUpdatePreferences();
            dialog.dismiss();
        }

        private void browse(AlertDialog dialog, ListView list, EditText path, File dir) {
            path.setText(dir.getPath());
            path.setSelection(path.length());
            list.setAdapter(null);
            android.os.AsyncTask.execute(() -> {
                String[] names = dir.list((parent, name) -> !name.startsWith(".") && new File(parent, name).isDirectory());
                if (names == null) names = new String[0];
                Arrays.sort(names, String.CASE_INSENSITIVE_ORDER);
                String[] children = names;
                list.post(() -> {
                    if (!dialog.isShowing()) return;
                    ArrayAdapter<String> items = new ArrayAdapter<>(list.getContext(), android.R.layout.simple_list_item_1);
                    if (dir.getParentFile() != null) items.add("..");
                    items.addAll(children);
                    list.setAdapter(items);
                    list.setOnItemClickListener((parent, view, position, id) -> {
                        String name = items.getItem(position);
                        browse(dialog, list, path, "..".equals(name) ? dir.getParentFile() : new File(dir, name));
                    });
                });
            });
        }

        @Override
        protected void onPreferenceScreenChanged(PreferenceFragmentCompat preferenceFragmentCompat, PreferenceScreen preferenceScreen) {
            super.onPreferenceScreenChanged(preferenceFragmentCompat, preferenceScreen);
            if (!TextUtils.isEmpty(preferenceScreen.getTitle())) {
                SettingsActivity a = (SettingsActivity) getActivity();
                if (a != null) {
                    a.toolbar.setTitle(preferenceScreen.getTitle());
                }
            }
        }

        @Override
        public synchronized void doUpdatePreferences() {
            super.doUpdatePreferences();
            setPreferenceVisible(R.string.pref_key__download_assets_try, false);
            AppSettings settings = AppSettings.get();
            updateSummary(R.string.pref_key__save_directory, settings.getSaveDirectory().getPath());
            updateSummary(R.string.pref_key__font_directory, settings.privateFonts()
                    ? getString(R.string.internal_fonts) : settings.getFontDirectory().getPath());
            updateSummary(R.string.pref_key__template_directory, settings.privateTemplates()
                    ? getString(R.string.internal_templates) : settings.getTemplateDirectory().getPath());
        }
    }
}