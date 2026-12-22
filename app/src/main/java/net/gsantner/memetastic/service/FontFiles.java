package net.gsantner.memetastic.service;

import android.graphics.Typeface;
import net.gsantner.memetastic.util.AppSettings;
import java.io.*;
import java.util.*;

public final class FontFiles {
    public static TemplateFiles library(AppSettings settings) {
        return new TemplateFiles(settings.getFontDirectory(), FontFiles::extension, true);
    }

    // Android may silently return the default typeface for an invalid file.
    public static String extension(File file) throws IOException {
        long size = file.length();
        if (size < 12 || size > 20 << 20) return null;
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            int magic = in.readInt(), count = in.readUnsignedShort();
            boolean otf = magic == 0x4f54544f;
            if ((!otf && magic != 0x10000) || count > 4095 || size < 12 + 16 * count) return null;
            Set<String> tags = new HashSet<>();
            in.seek(12);
            byte[] tag = new byte[4];
            for (int i = 0; i < count; i++) {
                in.readFully(tag);
                in.readInt();
                int offset = in.readInt(), length = in.readInt();
                if (offset < 12 + 16 * count || length < 0 || offset > size - length) return null;
                if (length > 0) tags.add(new String(tag, "US-ASCII"));
            }
            if (!tags.containsAll(Arrays.asList("head", "cmap", "maxp", "hhea", "hmtx"))) return null;
            if (otf ? !tags.contains("CFF ") && !tags.contains("CFF2") : !tags.contains("glyf") || !tags.contains("loca")) return null;
            if (Typeface.createFromFile(file) == Typeface.DEFAULT) return null;
            return otf ? ".otf" : ".ttf";
        } catch (RuntimeException invalid) { return null; }
    }
}
