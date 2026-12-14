package task1;

import common.ConsoleEncoding;
import common.TimeStats;

import java.util.List;
import java.util.Locale;

/**
 * Автоматичний замір часу для таблиці в README.
 * Для кожного розміру масиву: прогрів JVM, потім кілька прогонів кожної версії по черзі, медіана.
 *
 * Запуск: java -cp out task1.Benchmark [кількість_потоків]
 */
public final class Benchmark {

    private static final int[][] SIZES = {
            {1_000, 1_000},
            {2_000, 2_000},
            {5_000, 5_000},
            {10_000, 10_000},
            {1, 20_000_000},        // один дуже довгий рядок
    };
    private static final int WARMUP_ROUNDS = 3;
    private static final int MEASURED_ROUNDS = 11;

    private Benchmark() {
    }

    public static void main(String[] args) {
        ConsoleEncoding.setup();
        int threads = args.length > 0 ? Integer.parseInt(args[0]) : Runtime.getRuntime().availableProcessors();
        System.out.printf("Java %s, ядер: %d, потоків у пулах: %d, прогрів: %d, вимірів: %d (медіана)%n%n",
                System.getProperty("java.version"), Runtime.getRuntime().availableProcessors(), threads,
                WARMUP_ROUNDS, MEASURED_ROUNDS);
        System.out.println("| Розмір масиву | Елементів | Послідовно | Work stealing | Work dealing | Прискор. stealing | Прискор. dealing | Знайдено |");
        System.out.println("|---|---:|---:|---:|---:|---:|---:|---:|");

        try (WorkStealingFinder stealing = new WorkStealingFinder(threads);
             WorkDealingFinder dealing = new WorkDealingFinder(threads);
             SequentialFinder sequential = new SequentialFinder()) {
            MatchFinder[] finders = {sequential, stealing, dealing};

            // Загальний прогрів JIT, щоб перший рядок таблиці не був «холодним»
            int[][] warmup = MatrixGenerator.generate(2_000, 2_000, 0, 4_000);
            for (int k = 0; k < 30; k++) {
                for (MatchFinder finder : finders) {
                    finder.find(warmup);
                }
            }

            for (int[] size : SIZES) {
                int rows = size[0];
                int cols = size[1];
                int[][] matrix = MatrixGenerator.generate(rows, cols, 0, rows + cols);
                List<Match> expected = sequential.find(matrix);

                long[][] samples = new long[finders.length][MEASURED_ROUNDS];
                for (int round = 0; round < WARMUP_ROUNDS + MEASURED_ROUNDS; round++) {
                    for (int f = 0; f < finders.length; f++) {
                        long t = System.nanoTime();
                        List<Match> result = finders[f].find(matrix);
                        long nanos = System.nanoTime() - t;
                        if (!result.equals(expected)) {
                            throw new IllegalStateException(finders[f].name() + " повернув інший результат");
                        }
                        if (round >= WARMUP_ROUNDS) {
                            samples[f][round - WARMUP_ROUNDS] = nanos;
                        }
                    }
                }
                double seq = new TimeStats(samples[0]).median();
                double ws = new TimeStats(samples[1]).median();
                double wd = new TimeStats(samples[2]).median();
                System.out.printf(Locale.ROOT, "| %,d x %,d | %,d | %s | %s | %s | ×%.2f | ×%.2f | %d |%n",
                        rows, cols, (long) rows * cols, TimeStats.ms(seq), TimeStats.ms(ws), TimeStats.ms(wd),
                        seq / ws, seq / wd, expected.size());
            }
        }
    }
}
