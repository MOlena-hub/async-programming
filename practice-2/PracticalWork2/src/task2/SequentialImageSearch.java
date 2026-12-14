package task2;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Однопотоковий обхід — еталон для перевірки та порівняння (task2.Benchmark). */
public final class SequentialImageSearch implements ImageSearch {

    @Override
    public String name() {
        return "Послідовний (1 потік)";
    }

    @Override
    public SearchResult search(Path root) {
        SearchStats stats = new SearchStats();
        List<Path> images = new ArrayList<>();
        DirectoryScanner.scanTreeSequentially(root, stats, images);
        return SearchResult.of(images, stats);
    }
}
