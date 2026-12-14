package task2;

import common.ConsoleEncoding;
import common.ConsoleInput;
import common.InputClosedException;
import common.TimeStats;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ForkJoinTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Практична робота 2, варіант 5, завдання 2.
 *
 * Програма проходить по файлах обраної користувачем директорії (включно з усіма
 * підпапками), знаходить усі зображення, виводить їх кількість і відкриває останнє.
 * Підзадачі (по одній на каталог) виконуються асинхронно у ForkJoinPool — підхід Work stealing.
 */
public final class Main {

    private static final int PRINT_ALL_LIMIT = 30;
    private static final int TAIL_SIZE = 10;
    private static final long PROGRESS_INTERVAL_MS = 300;

    private Main() {
    }

    public static void main(String[] args) {
        ConsoleEncoding.setup();               // українські літери в консолі Windows
        ConsoleInput in = new ConsoleInput();
        printHeader();
        int threads = Runtime.getRuntime().availableProcessors();
        try (WorkStealingImageSearch search = new WorkStealingImageSearch(threads)) {
            do {
                runOnce(in, search);
            } while (in.readYesNo("\nШукати в іншій директорії? (y/n, Enter = n): ", false));
            System.out.println("Роботу завершено.");
        } catch (InputClosedException e) {
            System.out.println();
            System.out.println("Введення закрито — програму завершено.");
        }
        System.exit(0);     // завершує й службові потоки AWT/Swing (діалог вибору папки, Desktop)
    }

    private static void printHeader() {
        System.out.println("==============================================================");
        System.out.println(" Практична робота 2 · Варіант 5 · Завдання 2");
        System.out.println(" Пошук усіх зображень у директорії (включно з підпапками)");
        System.out.println(" Підхід: Work stealing (Fork/Join Framework, асинхронні підзадачі)");
        System.out.println(" Формати: " + ImageFormats.describe());
        System.out.println("==============================================================");
    }

    private static void runOnce(ConsoleInput in, WorkStealingImageSearch search) {
        Path root = askDirectory(in);

        System.out.println("\nПошук зображень у: " + root);
        SearchStats stats = new SearchStats();
        long start = System.nanoTime();
        ForkJoinTask<List<Path>> task = search.submit(root, stats);     // пошук іде асинхронно у пулі
        List<Path> found = waitWithProgress(task, stats);                // а головний потік показує прогрес
        long nanos = System.nanoTime() - start;

        SearchResult result = SearchResult.of(found, stats);
        printResult(in, result, nanos, search.name());
        openLast(result);
    }

    // ---------------------------------------------------------------- вибір директорії

    private static Path askDirectory(ConsoleInput in) {
        boolean dialogAvailable = DirectoryChooser.isAvailable();
        while (true) {
            Path candidate;
            if (dialogAvailable) {
                System.out.println("\nЯк обрати директорію?");
                System.out.println("  1 — ввести шлях вручну");
                System.out.println("  2 — обрати у вікні");
                int choice = in.readInt("Ваш вибір (1-2, Enter = 2): ", 1, 2, 2);
                candidate = choice == 1 ? readPath(in) : chooseInDialog();
                if (candidate == null && choice == 2) {
                    continue;
                }
            } else {
                System.out.println();
                candidate = readPath(in);
            }
            if (candidate == null) {
                continue;
            }
            String problem = validateDirectory(candidate);
            if (problem == null) {
                return candidate.toAbsolutePath().normalize();
            }
            System.out.println("  ! " + problem);
        }
    }

    private static Path readPath(ConsoleInput in) {
        String text = in.readNonEmptyLine("Шлях до директорії: ");
        if (text.length() >= 2 && (text.startsWith("\"") && text.endsWith("\"")
                || text.startsWith("'") && text.endsWith("'"))) {
            text = text.substring(1, text.length() - 1);       // «Копіювати як шлях» у Windows додає лапки
        }
        if (text.equals("~") || text.startsWith("~/") || text.startsWith("~\\")) {
            text = System.getProperty("user.home") + text.substring(1);
        }
        try {
            return Paths.get(text);
        } catch (InvalidPathException e) {
            System.out.println("  ! Некоректний шлях: " + e.getReason());
            return null;
        }
    }

    private static Path chooseInDialog() {
        try {
            Path selected = DirectoryChooser.choose();
            if (selected == null) {
                System.out.println("  Вибір скасовано.");
            }
            return selected;
        } catch (Exception e) {
            System.out.println("  ! Не вдалося відкрити вікно вибору (" + e + "). Введіть шлях вручну.");
            return null;
        }
    }

    private static String validateDirectory(Path path) {
        if (!Files.exists(path)) {
            return "Директорію не знайдено: " + path;
        }
        if (!Files.isDirectory(path)) {
            return "Це файл, а не директорія: " + path;
        }
        if (!Files.isReadable(path)) {
            return "Немає доступу на читання: " + path;
        }
        return null;
    }

    // ---------------------------------------------------------------- пошук і результат

    private static List<Path> waitWithProgress(ForkJoinTask<List<Path>> task, SearchStats stats) {
        boolean progressShown = false;
        while (true) {
            try {
                List<Path> images = task.get(PROGRESS_INTERVAL_MS, TimeUnit.MILLISECONDS);
                if (progressShown) {
                    System.out.println();
                }
                return images;
            } catch (TimeoutException e) {
                System.out.printf(Locale.ROOT, "\r  ...переглянуто директорій: %,d, файлів: %,d",
                        stats.directories(), stats.files());
                System.out.flush();
                progressShown = true;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Пошук перервано", e);
            } catch (ExecutionException e) {
                throw new IllegalStateException("Помилка під час пошуку: " + e.getCause(), e.getCause());
            }
        }
    }

    private static void printResult(ConsoleInput in, SearchResult result, long nanos, String approach) {
        SearchStats stats = result.stats();
        System.out.printf(Locale.ROOT, "Переглянуто директорій: %,d, файлів: %,d%n", stats.directories(), stats.files());
        if (stats.errors() > 0) {
            System.out.println("Не вдалося прочитати: " + stats.errors() + " (пропущено), напр.:");
            for (String sample : stats.errorSamples()) {
                System.out.println("    " + sample);
            }
        }
        System.out.println("Час пошуку: " + TimeStats.ms(nanos) + " — " + approach);
        System.out.println();
        System.out.println(">>> Знайдено зображень: " + result.count());
        if (result.count() == 0) {
            return;
        }

        StringJoiner byFormat = new StringJoiner(", ");
        for (Map.Entry<String, Integer> e : result.countByExtension().entrySet()) {
            byFormat.add(e.getKey() + " — " + e.getValue());
        }
        System.out.println("За форматами: " + byFormat);

        List<Path> images = result.images();
        boolean printAll = images.size() <= PRINT_ALL_LIMIT
                || in.readYesNo("Вивести повний список (" + images.size() + " файлів)? (y/n, Enter = n): ", false);
        int from = printAll ? 0 : images.size() - TAIL_SIZE;
        if (!printAll) {
            System.out.println("Останні " + TAIL_SIZE + " у списку (відсортовано за шляхом):");
        } else {
            System.out.println("Список (відсортовано за шляхом):");
        }
        for (int k = from; k < images.size(); k++) {
            System.out.printf("  %" + String.valueOf(images.size()).length() + "d. %s%n", k + 1, images.get(k));
        }
    }

    private static void openLast(SearchResult result) {
        Path last = result.last();
        if (last == null) {
            System.out.println("Зображень не знайдено, тому відкривати нічого.");
            return;
        }
        System.out.println("\nВідкриваю останній файл: " + last);
        try {
            FileOpener.open(last);
            System.out.println("Файл передано програмі перегляду за замовчуванням.");
        } catch (IOException | RuntimeException e) {
            System.out.println("  ! Не вдалося відкрити файл автоматично (" + e.getMessage() + ").");
            System.out.println("    Відкрийте його вручну: " + last);
        }
    }
}
