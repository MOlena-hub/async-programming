package task2;

import java.nio.file.AccessDeniedException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;

/** Потокобезпечні лічильники обходу (оновлюються одночасно з різних потоків). */
public final class SearchStats {

    private static final int MAX_ERROR_SAMPLES = 5;

    private final LongAdder directories = new LongAdder();
    private final LongAdder files = new LongAdder();
    private final AtomicInteger errors = new AtomicInteger();
    private final Queue<String> errorSamples = new ConcurrentLinkedQueue<>();

    void directoryVisited() {
        directories.increment();
    }

    void fileVisited() {
        files.increment();
    }

    void recordError(Path path, Exception e) {
        if (errors.incrementAndGet() <= MAX_ERROR_SAMPLES) {
            String reason = e instanceof AccessDeniedException ? "немає доступу" : e.getClass().getSimpleName();
            errorSamples.add(path + " (" + reason + ")");
        }
    }

    public long directories() {
        return directories.sum();
    }

    public long files() {
        return files.sum();
    }

    public int errors() {
        return errors.get();
    }

    public List<String> errorSamples() {
        return new ArrayList<>(errorSamples);
    }
}
