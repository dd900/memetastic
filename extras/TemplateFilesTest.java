import net.gsantner.memetastic.service.TemplateFiles;
import java.io.*;
import java.nio.file.Files;

public class TemplateFilesTest {
    interface Operation { void run() throws IOException; }
    static void rejected(Operation operation) throws IOException {
        try { operation.run(); throw new AssertionError("Expected rejection"); }
        catch (IOException expected) { }
    }
    static ByteArrayInputStream bytes(int value) {
        return new ByteArrayInputStream(new byte[]{(byte)value});
    }
    public static void main(String[] args) throws IOException {
        File root = Files.createTempDirectory("templates").toFile();
        File folder = new File(root, "custom");
        TemplateFiles files = new TemplateFiles(folder, f -> f.length() == 1 ? ".png" : null);
        File first = files.add(bytes(1), "photo.jpg");
        assert first.getName().equals("photo.png");
        assert files.add(bytes(1), "copy.png") == null;
        File second = files.add(bytes(2), "photo.png");
        assert !first.equals(second) && Files.readAllBytes(first.toPath())[0] == 1;
        rejected(() -> files.add(new ByteArrayInputStream(new byte[2]), "invalid"));
        rejected(() -> files.add(new InputStream() {
            public int read() throws IOException { throw new IOException(); }
        }, "broken"));
        assert folder.list().length == 2;
        rejected(() -> files.rename(first, "../outside"));
        rejected(() -> files.rename(first, "folder\u2028name"));
        rejected(() -> files.rename(first, "nested/other\u2028name"));
        rejected(() -> files.rename(second, "photo"));
        File outside = new File(root, "outside.jpg");
        assert outside.createNewFile();
        rejected(() -> files.delete(outside));
        assert outside.exists();
        File renamed = files.rename(first, "new name");
        assert renamed.getName().equals("new name.png") && !first.exists();
        assert files.add(bytes(1), "another.png") == null;
        assert files.delete(renamed) && !renamed.exists();
        assert files.delete(second) && folder.delete() && outside.delete() && root.delete();
        System.out.println("Template storage checks passed");
    }
}
