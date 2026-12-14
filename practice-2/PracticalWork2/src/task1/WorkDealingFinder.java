package task1;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Версія 2 — WORK DEALING (ExecutorService + Thread Pool).
 *
 * Головний потік («роздавальник») ще ДО початку обчислень ділить масив на
 * рівні частини — по одній на кожен потік пулу — і роздає їх через submit().
 * Під час виконання робота між потоками більше не перерозподіляється:
 * кожен потік опрацьовує рівно ту частину, яку йому видали.
 */
public final class WorkDealingFinder implements MatchFinder {

    private final ExecutorService pool;
    private final int parts;

    public WorkDealingFinder(int threads) {
        if (threads < 1) {
            throw new IllegalArgumentException("Кількість потоків має бути додатною");
        }
        this.pool = Executors.newFixedThreadPool(threads);
        this.parts = threads;
    }

    @Override
    public String name() {
        return "Work dealing (FixedThreadPool, " + parts + " рівн. част.)";
    }

    @Override
    public List<Match> find(int[][] matrix) {
        int cols = matrix[0].length;
        long total = (long) matrix.length * cols;

        // 1. Роздача: k-та частина = [total*k/parts; total*(k+1)/parts) — розміри відрізняються максимум на 1
        List<Future<List<Match>>> futures = new ArrayList<>(parts);
        for (int k = 0; k < parts; k++) {
            long from = total * k / parts;
            long to = total * (k + 1) / parts;
            if (from < to) {
                futures.add(pool.submit(() -> MatrixScanner.scanRange(matrix, cols, from, to)));
            }
        }

        // 2. Збирання результатів у порядку частин (тобто в порядку обходу масиву)
        List<Match> result = new ArrayList<>();
        for (Future<List<Match>> future : futures) {
            try {
                result.addAll(future.get());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Пошук перервано", e);
            } catch (ExecutionException e) {
                throw new IllegalStateException("Помилка в робочому потоці: " + e.getCause(), e.getCause());
            }
        }
        return result;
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
}
