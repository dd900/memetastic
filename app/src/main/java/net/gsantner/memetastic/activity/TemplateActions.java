package net.gsantner.memetastic.activity;

import android.app.ProgressDialog;
import android.app.Activity;
import net.gsantner.memetastic.service.FontFiles;
import android.content.*;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;
import android.support.v7.app.AlertDialog;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;

import net.gsantner.memetastic.service.AssetUpdater;
import net.gsantner.memetastic.service.TemplateFiles;
import net.gsantner.memetastic.util.AppSettings;
import net.gsantner.memetastic.util.PermissionChecker;

import java.io.*;
import java.net.URL;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;
import io.github.dd900.memerrific.R;

public final class TemplateActions {
    static final int PICK = 412;
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private final Activity activity;
    private final boolean fonts;
    private ProgressDialog progress;
    private List<Uri> pendingShare;
    private boolean destroyed;

    TemplateActions(Activity activity) {
        this.activity = activity;
        fonts = activity instanceof FontsActivity;
    }

    private void reload() {
        new AssetUpdater.LoadAssetsThread(activity).run();
        if (fonts) activity.runOnUiThread(() -> { if (!destroyed) ((FontsActivity) activity).refresh(); });
    }

    void dismiss() {
        destroyed = true;
        if (progress != null) progress.dismiss();
    }

    void choose() {
        String[] items = {activity.getString((fonts ? R.string.font_files : R.string.template_files)), activity.getString((fonts ? R.string.font_url : R.string.template_url)),
                activity.getString(R.string.template_paste)};
        new AlertDialog.Builder(activity).setTitle((fonts ? R.string.add_font : R.string.add_template)).setItems(items, (d, choice) -> {
            if (choice == 0) {
                Intent pick = new Intent(Intent.ACTION_GET_CONTENT).setType(fonts ? "*/*" : "image/*").addCategory(Intent.CATEGORY_OPENABLE);
                if (Build.VERSION.SDK_INT >= 18) pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try { activity.startActivityForResult(pick, PICK); }
                catch (ActivityNotFoundException e) { message(R.string.error_picture_selection); }
            } else if (choice == 1) {
                link("");
            } else {
                ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                ClipData clip = clipboard.getPrimaryClip();
                List<Uri> images = contentItems(clip);
                if (!images.isEmpty()) importTemplates(images);
                else if (clip != null && clip.getItemCount() > 0 && clip.getItemAt(0).getText() != null)
                    link(clip.getItemAt(0).getText().toString());
                else message((fonts ? R.string.font_empty : R.string.template_empty));
            }
        }).show();
    }

    private void message(int id) { Toast.makeText(activity, id, Toast.LENGTH_LONG).show(); }

    private static List<Uri> contentItems(ClipData clip) {
        List<Uri> result = new ArrayList<>();
        if (clip != null) for (int i = 0; i < clip.getItemCount(); i++) {
            Uri uri = clip.getItemAt(i).getUri();
            if (uri != null && "content".equals(uri.getScheme())) result.add(uri);
        }
        return result;
    }

    void picked(Intent data) {
        List<Uri> images = Build.VERSION.SDK_INT >= 16 ? contentItems(data.getClipData()) : new ArrayList<>();
        if (images.isEmpty() && "content".equals(data.getScheme())) images.add(data.getData());
        if (images.isEmpty()) message((fonts ? R.string.font_empty : R.string.template_empty));
        else importTemplates(images);
    }

    void permissionResult(boolean granted) {
        if (granted && pendingShare != null) importTemplates(pendingShare);
        pendingShare = null;
    }

    boolean receiveShare() {
        Intent intent = activity.getIntent();
        boolean single = Intent.ACTION_SEND.equals(intent.getAction());
        if (!single && !Intent.ACTION_SEND_MULTIPLE.equals(intent.getAction())) return false;
        activity.setIntent(new Intent(activity, activity.getClass()));
        List<Uri> images = new ArrayList<>();
        try {
            List<?> streams = single ? Collections.singletonList(intent.getParcelableExtra(Intent.EXTRA_STREAM))
                    : intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (streams != null) for (Object item : streams) {
                if (item instanceof Uri && "content".equals(((Uri) item).getScheme())) images.add((Uri) item);
            }
            if (images.isEmpty() && Build.VERSION.SDK_INT >= 16) images.addAll(contentItems(intent.getClipData()));
        } catch (RuntimeException malformed) {
            message((fonts ? R.string.font_empty : R.string.template_empty));
            return true;
        }
        if (images.isEmpty()) { message((fonts ? R.string.font_empty : R.string.template_empty)); return true; }
        AlertDialog.Builder prompt = new AlertDialog.Builder(activity)
                .setMessage(activity.getString((fonts ? R.string.font_confirm : R.string.template_confirm), images.size()))
                .setPositiveButton((fonts ? R.string.add_font : R.string.add_template), (d, w) -> {
                    if ((fonts ? AppSettings.get().privateFonts() : AppSettings.get().privateTemplates()) || PermissionChecker.doIfPermissionGranted(activity)) importTemplates(images);
                    else pendingShare = images;
                })
                .setNegativeButton(android.R.string.cancel, null);
        if (!fonts && images.size() == 1) prompt.setNeutralButton(R.string.template_edit, (d, w) -> {
                activity.startActivity(new Intent(activity, MemeCreateActivity.class).setAction(Intent.ACTION_SEND)
                        .setType("image/*").putExtra(Intent.EXTRA_STREAM, images.get(0))
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        });
        prompt.show();
        return true;
    }

    private void link(String text) {
        EditText input = new EditText(activity);
        input.setSingleLine();
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint((fonts ? R.string.font_link_hint : R.string.template_link_hint));
        input.setText(text);
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle((fonts ? R.string.font_url : R.string.template_url)).setView(input)
                .setPositiveButton((fonts ? R.string.add_font : R.string.add_template), null).setNegativeButton(android.R.string.cancel, null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            Uri uri = Uri.parse(input.getText().toString().trim());
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getHost().isEmpty() || uri.getUserInfo() != null) {
                input.setError(activity.getString((fonts ? R.string.font_bad_link : R.string.template_bad_link)));
                return;
            }
            dialog.dismiss();
            importTemplates(Collections.singletonList(uri));
        });
    }

    private void importTemplates(List<Uri> sources) {
        ProgressDialog dialog = new ProgressDialog(activity);
        progress = dialog;
        dialog.setMessage(activity.getString((fonts ? R.string.font_loading : R.string.template_loading)));
        dialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        dialog.setMax(sources.size());
        dialog.setCanceledOnTouchOutside(false);
        dialog.setButton(ProgressDialog.BUTTON_NEGATIVE, activity.getString(android.R.string.cancel), (d, w) -> dialog.cancel());
        dialog.show();
        Future<?> job = WORK.submit(() -> {
            TemplateFiles files = files();
            int added = 0, skipped = 0, failed = 0;
            for (Uri uri : sources) {
                if (Thread.currentThread().isInterrupted()) break;
                try {
                    File image = add(files, uri);
                    if (image == null) skipped++;
                    else added++;
                } catch (IOException | RuntimeException e) { failed++; }
                int done = added + skipped + failed;
                activity.runOnUiThread(() -> dialog.setProgress(done));
            }
            if (added > 0) reload();
            String summary = activity.getString(R.string.template_result, added, skipped, failed)
                    + (failed == 0 ? "" : "\n" + activity.getString((fonts ? R.string.font_limit : R.string.template_limit)));
            activity.runOnUiThread(() -> {
                if (!destroyed) dialog.dismiss();
                Toast.makeText(activity.getApplicationContext(), summary, Toast.LENGTH_LONG).show();
            });
        });
        dialog.setOnCancelListener(d -> job.cancel(true));
    }

    private File add(TemplateFiles files, Uri uri) throws IOException {
        if ("content".equals(uri.getScheme())) {
            ContentResolver resolver = activity.getContentResolver();
            String name = null;
            try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) name = cursor.getString(0);
            } catch (RuntimeException ignored) { /* Metadata is optional. */ }
            try (InputStream in = resolver.openInputStream(uri)) {
                if (in == null) throw new IOException("Provider unavailable");
                return files.add(in, name == null ? (fonts ? "Font" : "Template") : name);
            }
        }
        return download(files, new URL(uri.toString()), uri.getLastPathSegment(), 4);
    }

    private File download(TemplateFiles files, URL url, String name, int redirects) throws IOException {
        if (!"https".equals(url.getProtocol()) || url.getUserInfo() != null) throw new IOException("Invalid link");
        HttpsURLConnection connection = (HttpsURLConnection) url.openConnection();
        try {
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(15000);
            connection.setInstanceFollowRedirects(false);
            int status = connection.getResponseCode();
            if (redirects > 0 && (status == 301 || status == 302 || status == 303 || status == 307 || status == 308)) {
                String location = connection.getHeaderField("Location");
                if (location == null) throw new IOException("Missing redirect");
                return download(files, new URL(url, location), name, redirects - 1);
            }
            if (status != 200) throw new IOException("Direct image required");
            try (InputStream in = connection.getInputStream()) {
                return files.add(in, name == null ? (fonts ? "Font" : "Template") : name);
            }
        } finally { connection.disconnect(); }
    }

    public boolean isCustom(File file) { return files().isTemplate(file); }

    public void manage(File file, boolean delete) {
        if (!isCustom(file)) return;
        int action = delete ? (fonts ? R.string.delete_font : R.string.delete_template) : (fonts ? R.string.rename_font : R.string.rename_template);
        AlertDialog.Builder prompt = new AlertDialog.Builder(activity).setTitle(action)
                .setNegativeButton(android.R.string.cancel, null);
        EditText input = new EditText(activity);
        if (delete) {
            prompt.setMessage(activity.getString((fonts ? R.string.delete_font_confirm : R.string.delete_template_confirm), file.getName()));
        } else {
            input.setSingleLine();
            input.setText(file.getName().substring(0, file.getName().lastIndexOf('.')));
            input.selectAll();
            prompt.setView(input);
        }
        prompt.setPositiveButton(action, (dialog, which) -> {
            String name = input.getText().toString();
            WORK.execute(() -> {
                try {
                    TemplateFiles files = files();
                    synchronized (TemplateFiles.class) {
                        File target = null;
                        if (delete) {
                            if (!files.delete(file)) throw new IOException("Delete failed");
                        } else {
                            target = files.rename(file, name);
                        }
                        if (fonts) AppSettings.get().changeFontPath(file, target);
                        else AppSettings.get().changeTemplatePath(file, target);
                    }
                    new File(activity.getCacheDir(), file.getAbsolutePath().substring(1)).delete();
                    reload();
                } catch (IOException | RuntimeException e) {
                    activity.runOnUiThread(() -> message((fonts ? R.string.font_change_failed : R.string.template_change_failed)));
                }
            });
        }).show();
    }

    private TemplateFiles files() {
        if (fonts) return FontFiles.library(AppSettings.get());
        return new TemplateFiles(AssetUpdater.getCustomAssetsDir(AppSettings.get()), TemplateActions::imageType);
    }

    public static String imageType(File file) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), options);
        int w = options.outWidth, h = options.outHeight;
        if (w <= 0 || h <= 0 || (long) w * h > 32000000L || Math.max(w, h) > 16384) return null;
        String extension;
        if ("image/jpeg".equals(options.outMimeType)) extension = ".jpg";
        else if ("image/png".equals(options.outMimeType)) extension = ".png";
        else if ("image/webp".equals(options.outMimeType)) extension = ".webp";
        else return null;
        // BitmapFactory can return a preview even after a premature EOF.
        try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
            long size = input.length();
            if (size < 12) return null;
            if (extension.equals(".jpg")) {
                input.seek(size - 2);
                if (input.readUnsignedShort() != 0xffd9) return null;
            } else if (extension.equals(".png")) {
                input.seek(size - 12);
                if (input.readInt() != 0 || input.readLong() != 0x49454e44ae426082L) return null;
            } else {
                input.seek(4);
                if (Integer.reverseBytes(input.readInt()) != size - 8) return null;
            }
        }
        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (Math.max(w, h) / options.inSampleSize > 512) options.inSampleSize *= 2;
        Bitmap preview = BitmapFactory.decodeFile(file.getPath(), options);
        if (preview == null) return null;
        preview.recycle();
        return extension;
    }
}