package common;

/**
 * Виникає, коли потік введення закрито (наприклад, Ctrl+D / Ctrl+Z),
 * і програма більше не може отримати дані від користувача.
 */
public class InputClosedException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public InputClosedException() {
        super("Потік введення закрито");
    }
}
