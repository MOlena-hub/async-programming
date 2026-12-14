package common;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.util.Locale;

/**
 * Зчитування даних з консолі з перевіркою коректності.
 * Кожен метод повторює запит, доки користувач не введе допустиме значення.
 */
public final class ConsoleInput {

    private final BufferedReader reader;

    public ConsoleInput() {
        // Кодування консолі (важливо для кириличних шляхів у Windows)
        this.reader = new BufferedReader(new InputStreamReader(System.in, ConsoleEncoding.inputCharset()));
    }

    /** Повертає рядок без пробілів на краях (може бути порожнім). */
    public String readLine(String prompt) {
        System.out.print(prompt);
        System.out.flush();
        try {
            String line = reader.readLine();
            if (line == null) {
                throw new InputClosedException();
            }
            return line.trim();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Повертає непорожній рядок. */
    public String readNonEmptyLine(String prompt) {
        while (true) {
            String line = readLine(prompt);
            if (!line.isEmpty()) {
                return line;
            }
            error("Значення не може бути порожнім.");
        }
    }

    /** Ціле число з діапазону [min; max]. */
    public int readInt(String prompt, int min, int max) {
        return readInt(prompt, min, max, null);
    }

    /**
     * Ціле число з діапазону [min; max].
     * Якщо defaultValue != null, порожнє введення (Enter) означає значення за замовчуванням.
     */
    public int readInt(String prompt, int min, int max, Integer defaultValue) {
        while (true) {
            String line = readLine(prompt);
            if (line.isEmpty()) {
                if (defaultValue != null) {
                    return defaultValue;
                }
                error("Значення не може бути порожнім. Введіть ціле число.");
                continue;
            }
            long value;
            try {
                value = Long.parseLong(line.replace(" ", "").replace("_", ""));
            } catch (NumberFormatException e) {
                error("«" + line + "» не є цілим числом. Спробуйте ще раз.");
                continue;
            }
            if (value < min || value > max) {
                error("Число має бути в межах від " + min + " до " + max + ".");
                continue;
            }
            return (int) value;
        }
    }

    /** Відповідь так/ні. Порожнє введення означає defaultValue. */
    public boolean readYesNo(String prompt, boolean defaultValue) {
        while (true) {
            String line = readLine(prompt).toLowerCase(Locale.ROOT);
            switch (line) {
                case "":
                    return defaultValue;
                case "y", "yes", "так", "+", "1":
                    return true;
                case "n", "no", "ні", "-", "0":
                    return false;
                default:
                    error("Введіть y (так) або n (ні).");
            }
        }
    }

    private static void error(String message) {
        System.out.println("  ! " + message);
    }
}
