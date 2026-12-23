/*#######################################################
 *
 *   Maintained 2017-2023 by Gregor Santner <gsantner AT mailbox DOT org>
 *
 *   License of this file: Apache 2.0
 *     https://www.apache.org/licenses/LICENSE-2.0
 *     https://github.com/gsantner/opoc/#licensing
 *
#########################################################*/

package net.gsantner.memetastic.activity;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.support.v7.preference.Preference;

import net.gsantner.memetastic.util.AppSettings;
import net.gsantner.opoc.format.markdown.SimpleMarkdownParser;
import net.gsantner.opoc.preference.GsPreferenceFragmentCompat;
import net.gsantner.opoc.util.ActivityUtils;
import net.gsantner.opoc.util.ShareUtil;

import java.io.*;
import net.gsantner.memetastic.service.LibraryArchive;
import android.widget.Toast;

import io.github.dd900.memerrific.R;

public class MoreInfoFragment extends GsPreferenceFragmentCompat<AppSettings> {
    public static final String TAG = "MoreInfoFragment";

    public static MoreInfoFragment newInstance() {
        return new MoreInfoFragment();
    }

    @Override
    public int getPreferenceResourceForInflation() {
        return R.xml.prefactions__more_information;
    }

    @Override
    public String getFragmentTag() {
        return TAG;
    }

    @Override
    protected AppSettings getAppSettings(Context context) {
        return _appSettings != null ? _appSettings : new AppSettings(context);
    }

    @Override
    @SuppressWarnings({"ConstantConditions", "ConstantIfStatement", "StatementWithEmptyBody"})
    public Boolean onPreferenceClicked(Preference preference, String key, int keyResId) {
        ActivityUtils au = new ActivityUtils(getActivity());
        if (isAdded() && preference.hasKey()) {
            switch (keyToStringResId(preference)) {
                case R.string.pref_key__library_transfer:
                    chooseArchive();
                    return true;
                case R.string.pref_key__manage_fonts:
                    startActivity(new Intent(getActivity(), FontsActivity.class));
                    return true;
                case R.string.pref_key__hidden_templates:
                    if (getActivity() instanceof MainActivity) {
                        ((MainActivity) getActivity()).showHiddenTemplates();
                        return true;
                    }
                    return false;
                case R.string.pref_key__more_info__copy_build_information:
                    new ShareUtil(getContext()).setClipboard(preference.getSummary());
                    return true;
                case R.string.pref_key__more_info__app: {
                    _cu.openWebpageInExternalBrowser(getString(R.string.app_web_url));
                    return true;
                }
                case R.string.pref_key__more_info__settings: {
                    au.animateToActivity(SettingsActivity.class, false, 124);
                    return true;
                }
                case R.string.pref_key__more_info__help:
                    _cu.openWebpageInExternalBrowser(getString(R.string.app_web_url));
                    return true;
                case R.string.pref_key__releases:
                    _cu.openWebpageInExternalBrowser(getString(R.string.app_source_code_url) + "/releases");
                    return true;
                case R.string.pref_key__credits:
                    _cu.openWebpageInExternalBrowser(getString(R.string.upstream_url));
                    return true;
                case R.string.pref_key__more_info__bug_reports: {
                    _cu.openWebpageInExternalBrowser(getString(R.string.app_bugreport_url));
                    return true;
                }
                case R.string.pref_key__more_info__source_code: {
                    _cu.openWebpageInExternalBrowser(getString(R.string.app_source_code_url));
                    return true;
                }
                case R.string.pref_key__more_info__project_license: {
                    au.showDialogWithRawFileInWebView("license.txt", R.string.project_license);
                    return true;
                }
                case R.string.pref_key__more_info__open_source_licenses: {
                    try {
                        au.showDialogWithHtmlTextView(R.string.licenses, new SimpleMarkdownParser().parse(
                                getResources().openRawResource(R.raw.licenses_3rd_party),
                                "", SimpleMarkdownParser.FILTER_ANDROID_TEXTVIEW).getHtml());
                    } catch (IOException e) {
                        e.printStackTrace();
                    }
                    return true;
                }
                case R.string.pref_key__whats_new: {
                    SimpleMarkdownParser smp = new SimpleMarkdownParser();
                    try {
                        String html = smp.parse(getResources().openRawResource(R.raw.changelog), "", SimpleMarkdownParser.FILTER_ANDROID_TEXTVIEW, SimpleMarkdownParser.FILTER_CHANGELOG).getHtml();
                        au.showDialogWithHtmlTextView(R.string.changelog, html);
                    } catch (Exception ex) {

                    }
                    return true;
                }
            }
        }
        return null;
    }

    @Override
    protected boolean isAllowedToTint(Preference pref) {
        return !getString(R.string.pref_key__more_info__app).equals(pref.getKey());
    }

    @Override
    public synchronized void doUpdatePreferences() {
        super.doUpdatePreferences();
        Context context = getContext();
        if (context == null) {
            return;
        }
        Preference app = findPreference(R.string.pref_key__more_info__app);
        app.setIcon(R.drawable.ic_launcher);
        app.setSummary("dd900 · " + _cu.getAppVersionName() + "\n" + _cu.getPackageIdReal());
        findPreference(R.string.pref_key__hidden_templates).setVisible(getActivity() instanceof MainActivity);
        Preference build = findPreference(R.string.pref_key__more_info__copy_build_information);
        String summary = String.format(java.util.Locale.getDefault(), "<b>Package:</b> %s<br/><b>Version:</b> v%s (%d)",
                _cu.getPackageIdReal(), _cu.getAppVersionName(), _cu.bcint("VERSION_CODE", 0));
        String value = _cu.bcstr("FLAVOR", "");
        if (!value.isEmpty()) summary += "<br/><b>Flavor:</b> " + value.replace("flavor", "");
        value = _cu.bcstr("BUILD_TYPE", "");
        if (!value.isEmpty()) summary += " (" + value + ")";
        value = _cu.bcstr("BUILD_DATE", "");
        if (!value.isEmpty()) summary += "<br/><b>Build date:</b> " + value;
        value = _cu.getAppInstallationSource();
        if (!value.isEmpty()) summary += "<br/><b>ISource:</b> " + value;
        value = _cu.bcstr("GITHASH", "");
        if (!value.isEmpty()) summary += "<br/><b>VCS Hash:</b> " + value;
        build.setSummary(_cu.htmlToSpanned(summary));
    }

    private static final int ARCHIVE = 917;

    private void chooseArchive() {
        try {
            String action = android.os.Build.VERSION.SDK_INT >= 19 ? Intent.ACTION_OPEN_DOCUMENT : Intent.ACTION_GET_CONTENT;
            startActivityForResult(new Intent(action).setType("application/zip").addCategory(Intent.CATEGORY_OPENABLE), ARCHIVE);
        } catch (android.content.ActivityNotFoundException missing) {
            Toast.makeText(getActivity(), R.string.transfer_failed, Toast.LENGTH_LONG).show();
        }
    }

    @Override public void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == ARCHIVE && result == android.app.Activity.RESULT_OK && data != null
                && data.getData() != null && "content".equals(data.getData().getScheme())) {
            new android.support.v7.app.AlertDialog.Builder(getActivity()).setMessage(R.string.transfer_confirm)
                    .setNegativeButton(android.R.string.cancel,null)
                    .setPositiveButton(R.string.library_transfer,(d,w) -> transfer(data.getData())).show();
        }
    }

    private void transfer(Uri uri) {
        Context app = getActivity().getApplicationContext();
        Toast.makeText(app, R.string.transfer_busy, Toast.LENGTH_SHORT).show();
        android.os.AsyncTask.execute(() -> {
            String message;
            try (InputStream in = app.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException();
                LibraryArchive.Result counts = LibraryArchive.restore(AppSettings.get(), in);
                new net.gsantner.memetastic.service.AssetUpdater.LoadAssetsThread(app).run();
                message = app.getString(R.string.transfer_done, counts.added, counts.skipped, counts.conflicts, counts.failed);
            } catch (IOException | RuntimeException failure) {
                message = app.getString(R.string.transfer_failed);
            }
            String result = message;
            new android.os.Handler(app.getMainLooper()).post(() -> Toast.makeText(app, result, Toast.LENGTH_LONG).show());
        });
    }
}