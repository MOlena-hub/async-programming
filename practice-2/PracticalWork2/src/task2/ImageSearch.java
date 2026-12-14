package task2;

import java.nio.file.Path;

/** Спільний інтерфейс версій пошуку зображень. */
public interface ImageSearch extends AutoCloseable {

    String name();

    /** Рекурсивно знаходить усі зображення в директорії root (включно з підпапками). */
    SearchResult search(Path root);

    @Override
    default void close() {
    }
}
