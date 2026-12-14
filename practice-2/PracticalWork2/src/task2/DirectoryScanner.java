package task2;

import java.io.IOException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Обробка вмісту каталогу — спільна для всіх версій пошуку. */
final class DirectoryScanner {

    private DirectoryScanner() {
    }

    /**
     * Читає ОДИН каталог (без заглиблення): зображення додає в images,
     * а кожен підкаталог передає в onSubdirectory — що з ним робити, вирішує версія пошуку.
     * Символічні посилання не відкриваються, щоб уникнути зациклення.
     */
    static void scanDirectory(Path dir, SearchStats stats, List<Path> images, Consumer<Path> onSubdirectory) {
        stats.directoryVisited();
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(dir)) {
            for (Path entry : entries) {
                BasicFileAttributes attrs;
                try {
                    attrs = Files.readAttributes(entry, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                } catch (IOException e) {
                    stats.recordError(entry, e);
                    continue;
                }
                if (attrs.isDirectory()) {
                    onSubdirectory.accept(entry);
                } else if (attrs.isRegularFile()) {
                    stats.fileVisited();
                    if (ImageFormats.isImage(entry)) {
                        images.add(entry);
                    }
                }
            }
        } catch (IOException e) {
            stats.recordError(dir, e);
        } catch (DirectoryIteratorException e) {
            stats.recordError(dir, e.getCause());
        }
    }

    /** Повний обхід піддерева в поточному потоці. */
    static void scanTreeSequentially(Path dir, SearchStats stats, List<Path> images) {
        List<Path> subdirectories = new ArrayList<>();
        scanDirectory(dir, stats, images, subdirectories::add);
        for (Path sub : subdirectories) {
            scanTreeSequentially(sub, stats, images);
        }
    }
}
