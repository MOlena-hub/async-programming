package task2;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/** Визначення, чи є файл зображенням (за розширенням). */
public final class ImageFormats {

    /** Розширення растрових і векторних зображень (без урахування регістру). */
    public static final Set<String> EXTENSIONS = Set.of(
            "jpg", "jpeg", "jpe", "jfif", "png", "gif", "bmp", "dib", "webp",
            "tif", "tiff", "ico", "svg", "heic", "heif", "avif");

    private ImageFormats() {
    }

    public static boolean isImage(Path file) {
        String ext = extension(file);
        return ext != null && EXTENSIONS.contains(ext);
    }

    /** Розширення файлу в нижньому регістрі або null, якщо його немає. */
    public static String extension(Path file) {
        Path name = file.getFileName();
        if (name == null) {
            return null;
        }
        String s = name.toString();
        int dot = s.lastIndexOf('.');
        if (dot <= 0 || dot == s.length() - 1) {       // ".gitignore" або "file." — не розширення
            return null;
        }
        return s.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    public static String describe() {
        return String.join(", ", new TreeSet<>(EXTENSIONS));
    }
}
