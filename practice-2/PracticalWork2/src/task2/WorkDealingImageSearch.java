package task2;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Альтернатива для порівняння (використовується лише в task2.Benchmark) — WORK DEALING.
 *
 * Головний потік читає кореневий каталог і заздалегідь роздає його підкаталоги
 * потокам FixedThreadPool по черзі (round-robin). Кожен потік обходить свої
 * піддерева послідовно. Розмір піддерев наперед невідомий, тому роздача може бути
 * дуже нерівною, а перерозподілу під час роботи немає.
 */
public final class WorkDealingImageSearch implements ImageSearch {

    private final ExecutorService pool;
    private final int threads;

    public WorkDealingImageSearch(int threads) {
        this.pool = Executors.newFixedThreadPool(threads);
        this.threads = threads;
    }

    @Override
    public String name() {
        return "Work dealing (FixedThreadPool, потоків: " + threads + ")";
    }

    @Override
    public SearchResult search(Path root) {
        SearchStats stats = new SearchStats();
        List<Path> images = new ArrayList<>();
        List<Path> topLevel = new ArrayList<>();
        DirectoryScanner.scanDirectory(root, stats, images, topLevel::add);   // файли кореня — у головному потоці

        // Роздача підкаталогів верхнього рівня: потік k отримує k-й, (k+threads)-й, ...
        List<Future<List<Path>>> futures = new ArrayList<>();
        for (int k = 0; k < threads; k++) {
            List<Path> portion = new ArrayList<>();
            for (int d = k; d < topLevel.size(); d += threads) {
                portion.add(topLevel.get(d));
            }
            if (portion.isEmpty()) {
                continue;
            }
            futures.add(pool.submit(() -> {
                List<Path> found = new ArrayList<>();
                for (Path dir : portion) {
                    DirectoryScanner.scanTreeSequentially(dir, stats, found);
                }
                return found;
            }));
        }
        for (Future<List<Path>> future : futures) {
            try {
                images.addAll(future.get());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Пошук перервано", e);
            } catch (ExecutionException e) {
                throw new IllegalStateException("Помилка в робочому потоці: " + e.getCause(), e.getCause());
            }
        }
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
}
