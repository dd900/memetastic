package net.gsantner.memetastic.service;

import java.io.*;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;

public final class TemplateFiles {
    private static final Pattern INVALID_NAME = Pattern.compile("[\\p{Cc}\\p{Zl}\\p{Zp}/\\\\:*?\"<>|]");
    public interface ImageType { String extension(File file) throws IOException; }
    private final File folder;
    private final ImageType type;

    private final boolean fonts;

    public TemplateFiles(File folder, ImageType type) { this(folder, type, false); }

    TemplateFiles(File folder, ImageType type, boolean fonts) {
        this.fonts = fonts;
        this.folder = folder;
        this.type = type;
    }

    public boolean isTemplate(File file) {
        return folder.equals(file.getParentFile()) && file.getName().toLowerCase(Locale.ROOT).matches(fonts ? ".+\\.(ttf|otf)" : ".+\\.(png|jpe?g|webp)");
    }

    private void check(File file) throws IOException {
        if (!isTemplate(file) || !file.isFile() || !new File(folder.getCanonicalFile(), file.getName()).equals(file.getCanonicalFile())) {
            throw new IOException("Not a custom template");
        }
    }

    public File rename(File file, String name) throws IOException {
        check(file);
        name = name.trim();
        if (name.isEmpty() || name.startsWith(".") || INVALID_NAME.matcher(name).find()) throw new IOException("Invalid name");
        File target = new File(folder, name + file.getName().substring(file.getName().lastIndexOf('.')));
        if (!folder.getCanonicalFile().equals(target.getCanonicalFile().getParentFile())) throw new IOException("Invalid destination");
        if (target.equals(file)) return file;
        synchronized (TemplateFiles.class) {
            if (target.exists() || !file.renameTo(target)) throw new IOException("Cannot rename");
        }
        return target;
    }

    public boolean delete(File file) throws IOException {
        check(file);
        return file.delete();
    }

    public File add(InputStream source, String name) throws IOException {
        return add(source, name, null);
    }

    File add(InputStream source, String name, File[] existing) throws IOException {
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Cannot create template directory");
        File stage = File.createTempFile(".import", ".part", folder);
        try {
            try (OutputStream out = new FileOutputStream(stage)) {
                byte[] buffer = new byte[16384];
                int total = 0;
                for (int n; (n = source.read(buffer)) != -1;) {
                    if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                    if ((total += n) > 20 * 1024 * 1024) throw new IOException("Image too large");
                    out.write(buffer, 0, n);
                }
            }
            String extension = type.extension(stage);
            if (extension == null) throw new IOException("Unsupported image");
            synchronized (TemplateFiles.class) {
                return publish(stage, name, extension, existing);
            }
        } finally {
            stage.delete();
        }
    }

    private File publish(File stage, String name, String extension, File[] existing) throws IOException {
        File[] entries = folder.listFiles();
        if (entries == null) throw new IOException("Cannot list templates");
        boolean ambiguous = false;
        for (File entry : entries) {
            if (isTemplate(entry) && entry.isFile() && entry.length() == stage.length() && identical(stage, entry)) {
                check(entry);
                if (existing == null) return null;
                ambiguous |= existing[0] != null;
                existing[0] = entry;
                if (entry.getName().equals(name)) return null;
            }
        }
        if (ambiguous) throw new AmbiguousMatch();
        if (existing != null && existing[0] != null) return null;
        String base = INVALID_NAME.matcher(name.replaceFirst("\\.[^.]*$", "")).replaceAll("_").trim();
        if (base.isEmpty() || base.startsWith(".") || base.length() > 60) base = fonts ? "Font" : "Template";
        File target = new File(folder, base + extension);
        for (int i = 2; target.exists(); i++) target = new File(folder, base + " (" + i + ")" + extension);
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
        if (!stage.renameTo(target)) throw new IOException("Cannot save template");
        return target;
    }

    static final class AmbiguousMatch extends IOException { }

    static boolean identical(File a, File b) throws IOException {
        if (a.length() != b.length()) return false;
        try (DataInputStream left = new DataInputStream(new FileInputStream(a));
             DataInputStream right = new DataInputStream(new FileInputStream(b))) {
            byte[] x = new byte[16384], y = new byte[16384];
            for (long remaining = a.length(); remaining > 0; remaining -= x.length) {
                int count = (int) Math.min(remaining, x.length);
                left.readFully(x, 0, count);
                right.readFully(y, 0, count);
                if (!Arrays.equals(x, y)) return false;
            }
            return left.read() == -1 && right.read() == -1;
        }
    }
}