package task1;

/** Знайдений елемент масиву: a[row][col] == row + col. */
public record Match(int row, int col, int value) {

    @Override
    public String toString() {
        return String.format("a[%d][%d] = %d   (%d + %d = %d)", row, col, value, row, col, row + col);
    }
}
