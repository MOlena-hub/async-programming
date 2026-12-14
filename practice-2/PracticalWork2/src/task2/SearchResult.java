package task2;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Результат пошуку. Паралельний обхід не має фіксованого порядку, тому список
 * сортується за шляхом — так «останній файл» однозначно визначений і не змінюється від запуску до запуску.
 */
public record SearchResult(List<Path> images, SearchStats stats) {

    private static final Comparator<Path> BY_PATH =
            Comparator.comparing((Path p) -> p.toString(), String.CASE_INSENSITIVE_ORDER)
                      .thenComparing(Path::toString);

    public static SearchResult of(List<Path> images, SearchStats stats) {
        List<Path> sorted = new ArrayList<>(images);
        sorted.sort(BY_PATH);
        return new SearchResult(List.copyOf(sorted), stats);
    }

    public int count() {
        return images.size();
    }

    /** Останній файл у відсортованому списку або null, якщо нічого не знайдено. */
    public Path last() {
        return images.isEmpty() ? null : images.get(images.size() - 1);
    }

    /** Кількість знайдених файлів за кожним розширенням. */
    public Map<String, Integer> countByExtension() {
        Map<String, Integer> counts = new TreeMap<>();
        for (Path image : images) {
            counts.merge(ImageFormats.extension(image), 1, Integer::sum);
        }
        return counts;
    }
}
