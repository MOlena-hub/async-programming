package task2;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinTask;
import java.util.concurrent.RecursiveTask;
import java.util.concurrent.TimeUnit;

/**
 * ОБРАНИЙ ПІДХІД — WORK STEALING (Fork/Join Framework).
 *
 * Кожен каталог — окрема підзадача RecursiveTask. Знайшовши підкаталог,
 * задача одразу асинхронно запускає для нього нову підзадачу через fork()
 * і продовжує читати свій каталог. Підзадачі потрапляють у чергу поточного
 * потоку, а потоки, які вже звільнилися, «крадуть» їх. Тому навіть якщо
 * одна гілка дерева значно більша за інші, усі потоки лишаються зайнятими.
 */
public final class WorkStealingImageSearch implements ImageSearch {

    private final ForkJoinPool pool;

    public WorkStealingImageSearch(int parallelism) {
        this.pool = new ForkJoinPool(parallelism);
    }

    @Override
    public String name() {
        return "Work stealing (ForkJoinPool, потоків: " + pool.getParallelism() + ")";
    }

    /**
     * Асинхронний запуск: метод одразу повертає ForkJoinTask, а пошук іде у пулі.
     * Поки він триває, викликач може, наприклад, показувати прогрес за stats.
     */
    public ForkJoinTask<List<Path>> submit(Path root, SearchStats stats) {
        return pool.submit(new DirectoryTask(root, stats));
    }

    @Override
    public SearchResult search(Path root) {
        SearchStats stats = new SearchStats();
        List<Path> images = submit(root, stats).join();
        return SearchResult.of(images, stats);
    }

    @Override
    public void close() {
        pool.shutdown();
        try {
            pool.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Підзадача: зображення в одному каталозі + результати підзадач його підкаталогів. */
    private static final class DirectoryTask extends RecursiveTask<List<Path>> {
        private static final long serialVersionUID = 1L;

        private final transient Path directory;      // задачі не серіалізуються
        private final transient SearchStats stats;

        DirectoryTask(Path directory, SearchStats stats) {
            this.directory = directory;
            this.stats = stats;
        }

        @Override
        protected List<Path> compute() {
            List<Path> images = new ArrayList<>();
            List<DirectoryTask> subtasks = new ArrayList<>();

            DirectoryScanner.scanDirectory(directory, stats, images, subdirectory -> {
                DirectoryTask task = new DirectoryTask(subdirectory, stats);
                task.fork();               // асинхронно: у чергу потоку, звідки її може вкрасти вільний потік
                subtasks.add(task);
            });

            // join у зворотному порядку: остання підзадача лежить на «верхівці» власної черги,
            // тож поточний потік, найімовірніше, виконає її сам без очікування
            for (int k = subtasks.size() - 1; k >= 0; k--) {
                images.addAll(subtasks.get(k).join());
            }
            return images;
        }
    }
}
