package task1;

import java.util.List;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.RecursiveTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.LongAdder;

/**
 * Версія 1 — WORK STEALING (Fork/Join Framework).
 *
 * Задача рекурсивно ділиться навпіл (RecursiveTask), доки ділянка не стане меншою
 * за поріг. Кожен потік ForkJoinPool має власну двосторонню чергу (deque):
 * fork() кладе підзадачу у «свою» чергу, а потік, що звільнився, «краде»
 * найстаршу (найбільшу) підзадачу з хвоста черги іншого потоку.
 * Так навантаження вирівнюється динамічно, під час виконання.
 */
public final class WorkStealingFinder implements MatchFinder {

    /** Ділянка з такої кількості елементів перевіряється без подальшого поділу. */
    public static final long DEFAULT_THRESHOLD = 20_000;

    private final ForkJoinPool pool;
    private final long threshold;
    private final LongAdder leafTasks = new LongAdder();
    private long lastLeafTasks;
    private long lastSteals;

    public WorkStealingFinder(int parallelism) {
        this(parallelism, DEFAULT_THRESHOLD);
    }

    public WorkStealingFinder(int parallelism, long threshold) {
        if (threshold < 1) {
            throw new IllegalArgumentException("Поріг має бути додатним");
        }
        this.pool = new ForkJoinPool(parallelism);
        this.threshold = threshold;
    }

    @Override
    public String name() {
        return "Work stealing (ForkJoinPool + RecursiveTask)";
    }

    @Override
    public List<Match> find(int[][] matrix) {
        int cols = matrix[0].length;
        long total = (long) matrix.length * cols;
        leafTasks.reset();
        long stealsBefore = pool.getStealCount();
        List<Match> result = pool.invoke(new SearchTask(matrix, cols, 0, total));
        lastSteals = pool.getStealCount() - stealsBefore;
        lastLeafTasks = leafTasks.sum();
        return result;
    }

    /** Скільки листових підзадач (ділянок ≤ порогу) було виконано в останньому пошуку. */
    public long lastLeafTasks() {
        return lastLeafTasks;
    }

    /** Скільки підзадач у останньому пошуку виконали «чужі» потоки (оцінка ForkJoinPool). */
    public long lastSteals() {
        return lastSteals;
    }

    public long threshold() {
        return threshold;
    }

    public int parallelism() {
        return pool.getParallelism();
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

    /** Підзадача: пошук у ділянці [from; to) лінійних індексів масиву. */
    private final class SearchTask extends RecursiveTask<List<Match>> {
        private static final long serialVersionUID = 1L;
        private final int[][] matrix;
        private final int cols;
        private final long from;
        private final long to;

        SearchTask(int[][] matrix, int cols, long from, long to) {
            this.matrix = matrix;
            this.cols = cols;
            this.from = from;
            this.to = to;
        }

        @Override
        protected List<Match> compute() {
            long length = to - from;
            if (length <= threshold) {
                leafTasks.increment();
                return MatrixScanner.scanRange(matrix, cols, from, to);
            }
            long middle = from + length / 2;
            SearchTask left = new SearchTask(matrix, cols, from, middle);
            SearchTask right = new SearchTask(matrix, cols, middle, to);

            left.fork();                                  // ліва половина — у чергу, її може «вкрасти» вільний потік
            List<Match> rightResult = right.compute();    // праву половину поточний потік виконує сам
            List<Match> leftResult = left.join();         // чекаємо (або виконуємо самі, якщо ніхто не вкрав)

            leftResult.addAll(rightResult);               // зберігаємо порядок: спочатку ліва частина
            return leftResult;
        }
    }
}
