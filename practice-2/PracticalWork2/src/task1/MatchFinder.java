package task1;

import java.util.List;

/** Спільний інтерфейс для всіх версій пошуку. */
public interface MatchFinder extends AutoCloseable {

    /** Назва підходу для виводу на екран. */
    String name();

    /**
     * Знаходить усі елементи a[i][j] == i + j.
     * Результат упорядкований за рядками, а в межах рядка — за стовпцями.
     */
    List<Match> find(int[][] matrix);

    /** Звільнення ресурсів (пулу потоків). */
    @Override
    default void close() {
    }
}
