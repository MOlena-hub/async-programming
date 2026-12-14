package task1;

import java.util.ArrayList;
import java.util.List;

/**
 * Спільна для всіх версій «елементарна робота»: перевірка ділянки масиву.
 *
 * Масив rows x cols розглядається як послідовність з rows * cols елементів
 * (лінійний індекс k = i * cols + j). Підзадача отримує напівінтервал [from; to)
 * лінійних індексів, тому масив можна ділити на частини будь-якого розміру —
 * навіть коли в ньому лише один дуже довгий рядок.
 */
public final class MatrixScanner {

    private MatrixScanner() {
    }

    /** Повертає всі елементи з [from; to), у яких значення дорівнює сумі індексів. */
    public static List<Match> scanRange(int[][] matrix, int cols, long from, long to) {
        List<Match> found = new ArrayList<>(0);
        int i = (int) (from / cols);
        int j0 = (int) (from % cols);
        long remaining = to - from;
        while (remaining > 0) {
            int[] row = matrix[i];
            int end = (int) Math.min(cols, j0 + remaining);
            for (int j = j0; j < end; j++) {
                if (row[j] == i + j) {
                    found.add(new Match(i, j, row[j]));
                }
            }
            remaining -= end - j0;
            i++;
            j0 = 0;
        }
        return found;
    }
}
