package task2;

import common.ConsoleEncoding;
import common.TimeStats;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Locale;

/**
 * Обґрунтування вибору підходу: порівняння Work stealing і Work dealing на двох
 * штучних деревах каталогів з однаковою кількістю файлів:
 *  - «рівномірне» — 8 однакових підкаталогів верхнього рівня;
 *  - «нерівномірне» — один величезний підкаталог і 7 маленьких (типова ситуація для реальних дисків).
 * Файли порожні — важливі лише імена. Після замірів тимчасові каталоги видаляються.
 *
 * Запуск: java -cp out task2.Benchmark [кількість_потоків]
 */
public final class Benchmark {

    private static final String[] EXTENSIONS = {"jpg", "txt", "png", "pdf", "docx", "gif", "java", "mp3"};
    private static final int WARMUP_ROUNDS = 3;
    private static final int MEASURED_ROUNDS = 9;

    private Benchmark() {
    }

    public static void main(String[] args) throws IOException {
        ConsoleEncoding.setup();
        int threads = args.length > 0 ? Integer.parseInt(args[0]) : Runtime.getRuntime().availableProcessors();
        Path root = Files.createTempDirectory("pw2-images-benchmark");
        try {
            Path balanced = root.resolve("balanced");
            for (int d = 0; d < 8; d++) {
                createFolder(balanced.resolve("dir_" + d), 20, 200);           // 8 × 4 000 = 32 000 файлів
            }
            Path skewed = root.resolve("skewed");
            createFolder(skewed.resolve("dir_0"), 80, 350);                    // 28 000 файлів
            for (int d = 1; d < 8; d++) {
                createFolder(skewed.resolve("dir_" + d), 4, 143);              // 7 × 572 = 4 004 файли
            }

            System.out.printf("Java %s, ядер: %d, потоків у пулах: %d, прогрів: %d, вимірів: %d (медіана)%n%n",
                    System.getProperty("java.version"), Runtime.getRuntime().availableProcessors(), threads,
                    WARMUP_ROUNDS, MEASURED_ROUNDS);
            System.out.println("| Дерево каталогів | Файлів | Зображень | Послідовно | Work stealing | Work dealing | Прискор. stealing | Прискор. dealing |");
            System.out.println("|---|---:|---:|---:|---:|---:|---:|---:|");

            try (SequentialImageSearch sequential = new SequentialImageSearch();
                 WorkStealingImageSearch stealing = new WorkStealingImageSearch(threads);
                 WorkDealingImageSearch dealing = new WorkDealingImageSearch(threads)) {
                ImageSearch[] searches = {sequential, stealing, dealing};
                measure("рівномірне (8 × 4 000)", balanced, searches);
                measure("нерівномірне (28 000 + 7 × 572)", skewed, searches);
            }
        } finally {
            deleteRecursively(root);
        }
    }

    private static void measure(String title, Path tree, ImageSearch[] searches) {
        SearchResult expected = searches[0].search(tree);
        long[][] samples = new long[searches.length][MEASURED_ROUNDS];
        for (int round = 0; round < WARMUP_ROUNDS + MEASURED_ROUNDS; round++) {
            for (int s = 0; s < searches.length; s++) {
                long t = System.nanoTime();
                SearchResult result = searches[s].search(tree);
                long nanos = System.nanoTime() - t;
                if (!result.images().equals(expected.images())) {
                    throw new IllegalStateException(searches[s].name() + " знайшов інший набір файлів");
                }
                if (round >= WARMUP_ROUNDS) {
                    samples[s][round - WARMUP_ROUNDS] = nanos;
                }
            }
        }
        double seq = new TimeStats(samples[0]).median();
        double ws = new TimeStats(samples[1]).median();
        double wd = new TimeStats(samples[2]).median();
        System.out.printf(Locale.ROOT, "| %s | %,d | %,d | %s | %s | %s | ×%.2f | ×%.2f |%n",
                title, expected.stats().files(), expected.count(),
                TimeStats.ms(seq), TimeStats.ms(ws), TimeStats.ms(wd), seq / ws, seq / wd);
    }

    /** Каталог з subfolders підкаталогами, у кожному filesEach порожніх файлів різних форматів. */
    private static void createFolder(Path folder, int subfolders, int filesEach) throws IOException {
        for (int s = 0; s < subfolders; s++) {
            Path sub = Files.createDirectories(folder.resolve("sub_" + s));
            for (int f = 0; f < filesEach; f++) {
                Files.createFile(sub.resolve("file_" + f + "." + EXTENSIONS[f % EXTENSIONS.length]));
            }
        }
    }

    private static void deleteRecursively(Path root) throws IOException {
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
