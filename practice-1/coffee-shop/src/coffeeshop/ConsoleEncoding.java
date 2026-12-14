package coffeeshop;

import java.io.BufferedOutputStream;
import java.io.Console;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Українські літери в консолі Windows.
 * <p>
 * {@link Journal} друкує текст у UTF-8, але консоль Windows (зокрема термінал, у якому
 * VS Code запускає програму) за замовчуванням працює в кодовій сторінці 866 і показує
 * байти UTF-8 як рамкові символи («╨Ъ╨░╨▓...»). Метод {@link #setup()} перемикає консоль
 * на UTF-8 командою {@code chcp 65001}, а також переводить System.out / System.err на UTF-8.
 * <p>
 * Поза Windows, а також коли вивід іде не в консоль (вбудована консоль IDE, файл), нічого не змінює.
 */
final class ConsoleEncoding {

    private static boolean configured;

    private ConsoleEncoding() {
        // утилітний клас: об'єкти не створюються
    }

    /** Викликати першим рядком у main(), до будь-якого виводу. */
    static synchronized void setup() {
        if (configured) {
            return;
        }
        configured = true;
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows")) {
            return;
        }
        String encoding = System.getProperty("stdout.encoding", System.getProperty("sun.stdout.encoding"));
        if (encoding == null || isUtf8(encoding) || !isTerminal()) {
            return;
        }
        try {
            // Дочірній cmd підключений до тієї самої консолі, тож chcp змінює кодування саме нашого вікна
            Process chcp = new ProcessBuilder("cmd", "/c", "chcp", "65001", ">nul").inheritIO().start();
            if (chcp.waitFor() != 0) {
                return;
            }
        } catch (IOException e) {
            return;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        System.setOut(utf8Stream(FileDescriptor.out));
        System.setErr(utf8Stream(FileDescriptor.err));
    }

    private static PrintStream utf8Stream(FileDescriptor fd) {
        return new PrintStream(new BufferedOutputStream(new FileOutputStream(fd), 8192), true, StandardCharsets.UTF_8);
    }

    private static boolean isUtf8(String encoding) {
        try {
            return Charset.forName(encoding).equals(StandardCharsets.UTF_8);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Чи підключені введення та вивід до справжньої консолі. */
    private static boolean isTerminal() {
        Console console = System.console();
        if (console == null) {
            return false;
        }
        try {
            // Java 22+: System.console() буває не null і без терміналу, тому перевіряємо isTerminal()
            return (Boolean) Console.class.getMethod("isTerminal").invoke(console);
        } catch (NoSuchMethodException e) {
            return true;            // Java 17–21: console != null лише тоді, коли це термінал
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }
}
