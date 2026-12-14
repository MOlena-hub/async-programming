package coffeeshop;

import java.io.FileOutputStream;
import java.io.FileDescriptor;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Журнал подій кав'ярні — єдине місце, через яке програма друкує повідомлення.
 * <p>
 * Методи синхронізовані: якщо кілька потоків пишуть одночасно, рядки не перемішуються,
 * а час у журналі завжди йде за зростанням.
 * Вивід примусово ведеться в UTF-8, щоб українські літери коректно відображались
 * (консоль Windows перемикає на UTF-8 клас {@link ConsoleEncoding}).
 */
public final class Journal {

    private final SimulationClock clock;
    private final PrintStream out;

    public Journal(SimulationClock clock) {
        this.clock = clock;
        this.out = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
    }

    /** Подія з позначкою часу: "[08:05] Андрій заходить до кав'ярні." */
    public synchronized void event(String text) {
        out.println("[" + clock.now() + "] " + text);
    }

    /** Звичайний рядок без часу (заголовки, підсумки). */
    public synchronized void line(String text) {
        out.println(text);
    }

    /** Кілька рядків, які друкуються разом, без вклинювання інших потоків (наприклад, табло). */
    public synchronized void block(List<String> lines) {
        for (String l : lines) {
            out.println(l);
        }
    }

    /**
     * Українська форма множини: plural(1, "відвідувач", "відвідувачі", "відвідувачів") -> "1 відвідувач",
     * 3 -> "3 відвідувачі", 5 -> "5 відвідувачів".
     */
    public static String plural(int n, String one, String few, String many) {
        int mod100 = Math.abs(n) % 100;
        int mod10 = mod100 % 10;
        String word;
        if (mod100 >= 11 && mod100 <= 14) {
            word = many;
        } else if (mod10 == 1) {
            word = one;
        } else if (mod10 >= 2 && mod10 <= 4) {
            word = few;
        } else {
            word = many;
        }
        return n + " " + word;
    }
}
