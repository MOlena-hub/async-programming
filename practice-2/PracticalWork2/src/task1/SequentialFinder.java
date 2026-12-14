package task1;

import java.util.List;

/** Однопотоковий пошук — еталон для перевірки результатів і для оцінки прискорення. */
public final class SequentialFinder implements MatchFinder {

    @Override
    public String name() {
        return "Послідовний (1 потік, еталон)";
    }

    @Override
    public List<Match> find(int[][] matrix) {
        int cols = matrix[0].length;
        return MatrixScanner.scanRange(matrix, cols, 0, (long) matrix.length * cols);
    }
}
