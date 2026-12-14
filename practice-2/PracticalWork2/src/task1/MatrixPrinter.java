package task1;

/** Вивід масиву (повністю або фрагментом) з номерами рядків і стовпців. */
public final class MatrixPrinter {

    private MatrixPrinter() {
    }

    /** Друкує ліву верхню частину масиву розміром не більше maxRows x maxCols. */
    public static void print(int[][] matrix, int maxRows, int maxCols) {
        int rows = matrix.length;
        int cols = matrix[0].length;
        int shownRows = Math.min(rows, maxRows);
        int shownCols = Math.min(cols, maxCols);
        boolean cutRows = shownRows < rows;
        boolean cutCols = shownCols < cols;

        int cellWidth = String.valueOf(shownCols - 1).length();
        for (int i = 0; i < shownRows; i++) {
            for (int j = 0; j < shownCols; j++) {
                cellWidth = Math.max(cellWidth, String.valueOf(matrix[i][j]).length());
            }
        }
        int indexWidth = String.valueOf(shownRows - 1).length() + 2;   // "[i]"
        String cellFormat = " %" + cellWidth + "s";
        String indexFormat = "%" + indexWidth + "s";

        StringBuilder out = new StringBuilder();
        // Заголовок із номерами стовпців
        out.append(String.format(indexFormat, "")).append(" |");
        for (int j = 0; j < shownCols; j++) {
            out.append(String.format(cellFormat, j));
        }
        if (cutCols) {
            out.append(" ...");
        }
        out.append(System.lineSeparator());
        out.append("-".repeat(indexWidth + 2 + shownCols * (cellWidth + 1) + (cutCols ? 4 : 0)))
           .append(System.lineSeparator());

        for (int i = 0; i < shownRows; i++) {
            out.append(String.format(indexFormat, "[" + i + "]")).append(" |");
            int[] row = matrix[i];
            for (int j = 0; j < shownCols; j++) {
                out.append(String.format(cellFormat, row[j]));
            }
            if (cutCols) {
                out.append(" ...");
            }
            out.append(System.lineSeparator());
        }
        if (cutRows) {
            out.append(String.format(indexFormat, "...")).append(System.lineSeparator());
        }
        System.out.print(out);
    }
}
