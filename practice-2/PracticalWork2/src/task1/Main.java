package task1;

import common.ConsoleEncoding;
import common.ConsoleInput;
import common.InputClosedException;
import common.TimeStats;

import java.util.List;
import java.util.Locale;

/**
 * Практична робота 2, варіант 5, завдання 1.
 *
 * Знайти у двовимірному великому масиві елемент, значення якого співпадає
 * з сумою його індексів (a[i][j] == i + j, індекси рахуються з 0).
 * Такого елемента може й не бути.
 *
 * Дві версії паралельного рішення: Work stealing (Fork/Join) і Work dealing
 * (ExecutorService з фіксованим пулом), а також послідовна версія для перевірки.
 */
public final class Main {

    private static final int MAX_DIMENSION = 50_000;
    private static final long MAX_ELEMENTS = 100_000_000L;          // ~400 МБ пам'яті
    private static final int VALUE_LIMIT = 1_000_000_000;
    private static final int MAX_THREADS = 64;

    private static final long AUTO_FULL_PRINT = 400;                // до 20x20 друкуємо одразу повністю
    private static final long MAX_FULL_PRINT = 250_000;             // більше — лише фрагмент
    private static final int PREVIEW_SIZE = 10;
    private static final int MAX_PRINTED_MATCHES = 20;

    private static final int WARMUP_ROUNDS = 3;
    private static final int MEASURED_ROUNDS = 7;

    private Main() {
    }

    public static void main(String[] args) {
        ConsoleEncoding.setup();               // українські літери в консолі Windows
        ConsoleInput in = new ConsoleInput();
        printHeader();
        try {
            do {
                runOnce(in);
            } while (in.readYesNo("\nПовторити з іншими параметрами? (y/n, Enter = n): ", false));
            System.out.println("Роботу завершено.");
        } catch (InputClosedException e) {
            System.out.println();
            System.out.println("Введення закрито — програму завершено.");
        }
    }

    private static void printHeader() {
        System.out.println("==============================================================");
        System.out.println(" Практична робота 2 · Варіант 5 · Завдання 1");
        System.out.println(" Пошук у двовимірному масиві елементів, значення яких");
        System.out.println(" дорівнює сумі їхніх індексів: a[i][j] == i + j (індекси з 0)");
        System.out.println(" Підходи: Work stealing (Fork/Join) і Work dealing (ExecutorService)");
        System.out.println("==============================================================");
    }

    private static void runOnce(ConsoleInput in) {
        // ---------- 1. Введення параметрів з перевіркою ----------
        System.out.println();
        int rows = in.readInt("Кількість рядків (1.." + MAX_DIMENSION + "): ", 1, MAX_DIMENSION);
        int cols;
        while (true) {
            cols = in.readInt("Кількість стовпців (1.." + MAX_DIMENSION + "): ", 1, MAX_DIMENSION);
            long total = (long) rows * cols;
            if (total <= MAX_ELEMENTS) {
                break;
            }
            System.out.printf(Locale.ROOT, "  ! Забагато елементів (%,d). Максимум — %,d. Зменшіть кількість стовпців.%n",
                    total, MAX_ELEMENTS);
        }
        int min = in.readInt("Початкове (мінімальне) значення елементів (" + -VALUE_LIMIT + ".." + VALUE_LIMIT + "): ",
                -VALUE_LIMIT, VALUE_LIMIT);
        int max = in.readInt("Кінцеве (максимальне) значення елементів (" + min + ".." + VALUE_LIMIT + "): ",
                min, VALUE_LIMIT);
        int cores = Runtime.getRuntime().availableProcessors();
        int threads = in.readInt("Кількість потоків у пулах (1.." + MAX_THREADS + ", Enter = " + cores + " — к-сть ядер): ",
                1, MAX_THREADS, cores);

        long maxIndexSum = (long) rows - 1 + cols - 1;
        if (max < 0 || min > maxIndexSum) {
            System.out.println("  Підказка: сума індексів лежить у межах 0.." + maxIndexSum
                    + ", тому з таким діапазоном значень збігів не буде (це допустимий результат).");
        }

        long programStart = System.nanoTime();

        // ---------- 2. Генерація масиву ----------
        int[][] matrix;
        long genStart = System.nanoTime();
        try {
            matrix = MatrixGenerator.generate(rows, cols, min, max);
        } catch (OutOfMemoryError e) {
            System.out.println("  ! Недостатньо пам'яті для такого масиву. Зменшіть розмірність"
                    + " або запустіть програму з більшим heap, напр.: java -Xmx4g -cp out task1.Main");
            return;
        }
        long genNanos = System.nanoTime() - genStart;
        System.out.println("\nМасив " + rows + " x " + cols + " згенеровано за " + TimeStats.ms(genNanos) + ".");

        printMatrix(in, matrix);

        // ---------- 3. Пошук: перший запуск кожної версії ----------
        try (WorkStealingFinder stealing = new WorkStealingFinder(threads);
             WorkDealingFinder dealing = new WorkDealingFinder(threads);
             SequentialFinder sequential = new SequentialFinder()) {

            System.out.printf(Locale.ROOT, "%nПошук (потоків у пулі: %d, поріг поділу для Work stealing: %,d елементів)%n",
                    threads, stealing.threshold());

            long t = System.nanoTime();
            List<Match> stealingResult = stealing.find(matrix);
            long stealingNanos = System.nanoTime() - t;

            t = System.nanoTime();
            List<Match> dealingResult = dealing.find(matrix);
            long dealingNanos = System.nanoTime() - t;

            t = System.nanoTime();
            List<Match> sequentialResult = sequential.find(matrix);
            long sequentialNanos = System.nanoTime() - t;

            printLine(stealing.name(), stealingNanos, stealingResult.size(),
                    String.format(Locale.ROOT, "листових підзадач: %,d, вкрадено: %,d",
                            stealing.lastLeafTasks(), stealing.lastSteals()));
            printLine(dealing.name(), dealingNanos, dealingResult.size(), "");
            printLine(sequential.name(), sequentialNanos, sequentialResult.size(), "");

            boolean same = stealingResult.equals(sequentialResult) && dealingResult.equals(sequentialResult);
            System.out.println(same
                    ? "  Результати всіх версій збігаються — OK."
                    : "  ! УВАГА: результати версій відрізняються!");

            // ---------- 4. Результат задачі ----------
            printMatches(stealingResult);

            // ---------- 5. Повторні заміри для чесного порівняння ----------
            compareRepeatedly(matrix, stealing, dealing, sequential);
        }

        long programNanos = System.nanoTime() - programStart;
        System.out.println("\nЧас генерації масиву: " + TimeStats.ms(genNanos));
        System.out.println("Загальний час роботи програми (без очікування введення): " + TimeStats.ms(programNanos));
    }

    private static void printMatrix(ConsoleInput in, int[][] matrix) {
        long total = (long) matrix.length * matrix[0].length;
        if (total <= AUTO_FULL_PRINT) {
            System.out.println("Згенерований масив (рядки та стовпці пронумеровано з 0):");
            MatrixPrinter.print(matrix, matrix.length, matrix[0].length);
            return;
        }
        System.out.println("Згенерований масив — фрагмент " + Math.min(PREVIEW_SIZE, matrix.length) + " x "
                + Math.min(PREVIEW_SIZE, matrix[0].length) + " (рядки та стовпці пронумеровано з 0):");
        MatrixPrinter.print(matrix, PREVIEW_SIZE, PREVIEW_SIZE);
        if (total <= MAX_FULL_PRINT) {
            if (in.readYesNo(String.format(Locale.ROOT, "Вивести масив повністю (%,d елементів)? (y/n, Enter = n): ", total), false)) {
                MatrixPrinter.print(matrix, matrix.length, matrix[0].length);
            }
        } else {
            System.out.printf(Locale.ROOT, "(масив з %,d елементів завеликий для повного виводу в консоль)%n", total);
        }
    }

    private static void printLine(String name, long nanos, int found, String extra) {
        System.out.printf(Locale.ROOT, "  %-46s %14s | знайдено: %d%s%n",
                name, TimeStats.ms(nanos), found, extra.isEmpty() ? "" : " | " + extra);
    }

    private static void printMatches(List<Match> matches) {
        System.out.println("\nРезультат:");
        if (matches.isEmpty()) {
            System.out.println("  Елементів, значення яких дорівнює сумі індексів, у масиві немає.");
            return;
        }
        System.out.println("  Знайдено елементів, у яких значення = сума індексів: " + matches.size());
        System.out.println("  Перший (у порядку обходу рядків): " + matches.get(0));
        int shown = Math.min(MAX_PRINTED_MATCHES, matches.size());
        for (int k = 0; k < shown; k++) {
            System.out.println("    " + matches.get(k));
        }
        if (matches.size() > shown) {
            System.out.println("    ... та ще " + (matches.size() - shown));
        }
    }

    /**
     * Перший запуск включає «прогрів» JVM (JIT-компіляцію), тому для порівняння
     * підходів версії запускаються ще кілька разів по черзі і береться медіана.
     */
    private static void compareRepeatedly(int[][] matrix, MatchFinder stealing, MatchFinder dealing, MatchFinder sequential) {
        MatchFinder[] finders = {stealing, dealing, sequential};
        long[][] samples = new long[finders.length][MEASURED_ROUNDS];
        for (int round = 0; round < WARMUP_ROUNDS + MEASURED_ROUNDS; round++) {
            for (int f = 0; f < finders.length; f++) {
                long t = System.nanoTime();
                finders[f].find(matrix);
                long nanos = System.nanoTime() - t;
                if (round >= WARMUP_ROUNDS) {
                    samples[f][round - WARMUP_ROUNDS] = nanos;
                }
            }
        }
        System.out.printf("%nПовторні заміри: %d прогони для прогріву JVM + %d вимірюваних прогонів кожної версії по черзі%n",
                WARMUP_ROUNDS, MEASURED_ROUNDS);
        System.out.printf("  %-46s %14s %14s %14s%n", "Версія", "мінімум", "медіана", "середнє");
        TimeStats[] stats = new TimeStats[finders.length];
        for (int f = 0; f < finders.length; f++) {
            stats[f] = new TimeStats(samples[f]);
            System.out.printf("  %-46s %14s %14s %14s%n", finders[f].name(),
                    TimeStats.ms(stats[f].min()), TimeStats.ms(stats[f].median()), TimeStats.ms(stats[f].average()));
        }
        double stealingMedian = stats[0].median();
        double dealingMedian = stats[1].median();
        double sequentialMedian = stats[2].median();
        System.out.printf(Locale.ROOT, "  Прискорення відносно послідовної версії: Work stealing ×%.2f, Work dealing ×%.2f%n",
                sequentialMedian / stealingMedian, sequentialMedian / dealingMedian);

        if (sequentialMedian < Math.min(stealingMedian, dealingMedian)) {
            System.out.println("  Послідовна версія швидша за обидві паралельні: масив замалий, і накладні витрати"
                    + " на запуск та координацію підзадач перевищують виграш від паралелізму.");
        }
        double diffPercent = Math.abs(stealingMedian - dealingMedian) / Math.min(stealingMedian, dealingMedian) * 100;
        String faster = stealingMedian < dealingMedian ? "Work stealing" : "Work dealing";
        if (diffPercent < 5) {
            System.out.printf(Locale.ROOT, "  Висновок: різниця між підходами %.1f%% — практично однаково.%n", diffPercent);
        } else {
            System.out.printf(Locale.ROOT, "  Висновок: %s швидший на %.1f%% (за медіаною).%n", faster, diffPercent);
        }
    }
}
