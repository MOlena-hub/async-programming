package task2;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;

/** Відкриття файлу у програмі, призначеній для нього в операційній системі. */
final class FileOpener {

    private FileOpener() {
    }

    /**
     * Спершу пробує java.awt.Desktop, а якщо він недоступний — системну команду
     * (Windows: rundll32, macOS: open, Linux: xdg-open).
     *
     * @throws IOException якщо жоден зі способів не спрацював
     */
    static void open(Path file) throws IOException {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            try {
                Desktop.getDesktop().open(file.toFile());
                return;
            } catch (IOException | UnsupportedOperationException | SecurityException e) {
                // пробуємо системну команду нижче
            }
        }
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String path = file.toAbsolutePath().toString();
        ProcessBuilder command;
        if (os.contains("win")) {
            command = new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", path);
        } else if (os.contains("mac")) {
            command = new ProcessBuilder("open", path);
        } else {
            command = new ProcessBuilder("xdg-open", path);
        }
        command.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
        command.start();
    }
}
