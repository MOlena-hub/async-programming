package task1;

import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;

/** Генерація двовимірного масиву випадкових цілих чисел з діапазону [min; max]. */
public final class MatrixGenerator {

    private MatrixGenerator() {
    }

    public static int[][] generate(int rows, int cols, int min, int max) {
        if (rows < 1 || cols < 1) {
            throw new IllegalArgumentException("Розмірність має бути додатною");
        }
        if (min > max) {
            throw new IllegalArgumentException("Мінімальне значення більше за максимальне");
        }
        int[][] matrix = new int[rows][];
        long upperExclusive = (long) max + 1;          // long — щоб не було переповнення при max = Integer.MAX_VALUE
        // Рядки заповнюються паралельно, щоб генерація великого масиву не тривала довше за сам пошук
        IntStream.range(0, rows).parallel().forEach(i -> {
            ThreadLocalRandom random = ThreadLocalRandom.current();
            int[] row = new int[cols];
            for (int j = 0; j < cols; j++) {
                row[j] = (int) random.nextLong(min, upperExclusive);
            }
            matrix[i] = row;
        });
        return matrix;
    }
}
