package task2;

import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.GraphicsEnvironment;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

/** Вибір директорії у стандартному діалоговому вікні (якщо є графічне середовище). */
final class DirectoryChooser {

    private DirectoryChooser() {
    }

    static boolean isAvailable() {
        return !GraphicsEnvironment.isHeadless();
    }

    /** Повертає обрану директорію або null, якщо користувач скасував вибір. */
    static Path choose() throws InterruptedException, InvocationTargetException {
        AtomicReference<Path> selected = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // залишаємо стандартний вигляд Swing
            }
            // Невидиме вікно-власник поверх інших, щоб діалог не сховався за консоллю
            JFrame owner = new JFrame();
            owner.setUndecorated(true);
            owner.setAlwaysOnTop(true);
            owner.setLocationRelativeTo(null);
            owner.setVisible(true);
            try {
                JFileChooser chooser = new JFileChooser();
                chooser.setDialogTitle("Оберіть директорію для пошуку зображень");
                chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
                if (chooser.showOpenDialog(owner) == JFileChooser.APPROVE_OPTION) {
                    selected.set(chooser.getSelectedFile().toPath());
                }
            } finally {
                owner.dispose();
            }
        });
        return selected.get();
    }
}
