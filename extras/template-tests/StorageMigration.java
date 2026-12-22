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

import android.content.SharedPreferences;
import android.util.Log;

import net.gsantner.memetastic.util.AppSettings;

import java.io.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.Set;

import io.github.gsantner.memetastic.R;

// Runs inside the serialized asset load, before either library is scanned.
public final class StorageMigration {
    private static final String ROOT = "legacy-library-root", PENDING = "legacy-library-files";

    public static void migrate(AppSettings settings, boolean permission) {
        SharedPreferences prefs = settings.getDefaultPreferences();
        if (!prefs.contains(ROOT)) {
            String path = prefs.getString(settings.getContext().getString(R.string.pref_key__save_directory), "");
            if (!prefs.edit().putString(ROOT, path).commit()) return;
        }
        String path = prefs.getString(ROOT, "");
        if (!permission || path.isEmpty()) return;
        File root = new File(path);
        if (!root.isAbsolute() || root.getParent() == null || !root.isDirectory()) return;
        File templates = new File(root, "templates"), memes = new File(root, "memes");
        try {
            if (!direct(templates) || !direct(memes)) return;
            Set<String> pending = prefs.getStringSet(PENDING, null);
            if (pending == null) {
                pending = new HashSet<>();
                if (templates.exists()) {
                    File[] files = templates.listFiles();
                    if (files == null) return;
                    TemplateFiles library = new TemplateFiles(templates, null);
                    for (File file : files) {
                        if (file.isFile() && direct(file) && library.isTemplate(file)) {
                            pending.add(fingerprint(file) + ":" + file.getName());
                        }
                    }
                }
                for (File dir : new File[]{templates, memes}) {
                    File index = new File(dir, AssetUpdater.MEMETASTIC_CONFIG_FILE);
                    if (index.isFile() && direct(index)) pending.add(fingerprint(index) + ":" + dir.getName() + "/" + index.getName());
                }
                if (!prefs.edit().putStringSet(PENDING, new HashSet<>(pending)).commit()) return;
            }
            Set<String> remaining = new HashSet<>(pending);
            for (String entry : pending) {
                int split = entry.indexOf(':');
                if (split < 0) continue;
                String expected = entry.substring(0, split);
                String name = entry.substring(split + 1);
                boolean index = name.contains("/");
                if (index && !name.equals("memes/" + AssetUpdater.MEMETASTIC_CONFIG_FILE)
                        && !name.equals("templates/" + AssetUpdater.MEMETASTIC_CONFIG_FILE)) continue;
                File source = new File(index ? root : templates, name);
                File target = index ? AssetUpdater.index(settings, name.startsWith("memes/") ? memes : settings.defaultTemplates(),
                        !name.startsWith("memes/")) : new File(settings.defaultTemplates(), name);
                try {
                    synchronized (TemplateFiles.class) {
                        if (!source.exists() || transfer(settings, source, target, index, expected)) remaining.remove(entry);
                    }
                } catch (IOException | SecurityException failure) {
                    Log.w("MemeTastic", "Keeping original after failed transfer", failure);
                }
            }
            SharedPreferences.Editor edit = prefs.edit();
            if (remaining.isEmpty()) edit.putString(ROOT, "").remove(PENDING);
            else edit.putStringSet(PENDING, remaining);
            edit.commit();
        } catch (IOException | SecurityException failure) {
            Log.w("MemeTastic", "Storage migration deferred", failure);
        }
    }

    private static boolean direct(File file) throws IOException {
        return file.getCanonicalFile().equals(new File(file.getParentFile().getCanonicalFile(), file.getName()));
    }

    private static String fingerprint(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[16384];
            int count;
            while ((count = in.read(buffer)) != -1) digest.update(buffer, 0, count);
            return android.util.Base64.encodeToString(digest.digest(), android.util.Base64.NO_WRAP);
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IOException(unavailable);
        }
    }

    private static boolean transfer(AppSettings settings, File source, File target, boolean index, String expected) throws IOException {
        if (!source.isFile() || !direct(source) || source.getCanonicalFile().equals(target.getCanonicalFile())) return false;
        if (!expected.equals(fingerprint(source))) return true; // Replacement is outside the original migration.
        if (!index) {
            String old = settings.getLayout(source), current = settings.getLayout(target);
            if (old != null && current != null && !old.equals(current)) return false;
        }
        File folder = target.getParentFile();
        if (!folder.isDirectory() && !folder.mkdirs()) return false;
        if (!target.exists()) {
            File stage = File.createTempFile(".upgrade", ".part", folder);
            try {
                try (InputStream in = new FileInputStream(source); FileOutputStream out = new FileOutputStream(stage)) {
                    byte[] buffer = new byte[16384];
                    int n;
                    while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                    out.getFD().sync();
                }
                if (!expected.equals(fingerprint(stage)) || target.exists() || !stage.renameTo(target)) return false;
            } finally {
                stage.delete();
            }
        }
        if (!target.isFile() || !expected.equals(fingerprint(target)) || !TemplateFiles.identical(source, target)) return false;
        if (!index && !settings.changeTemplatePath(source, target)) return false;
        return direct(source) && TemplateFiles.identical(source, target) && source.delete();
    }
}