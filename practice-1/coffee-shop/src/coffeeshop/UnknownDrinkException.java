package coffeeshop;

/**
 * Виняток: клієнт попросив напій, якого немає в меню.
 * Перевірюваний (checked), тому компілятор змушує обробити цю ситуацію.
 */
public class UnknownDrinkException extends Exception {

    private static final long serialVersionUID = 1L;

    private final String requestedName;

    public UnknownDrinkException(String requestedName) {
        super("Напою «" + requestedName + "» немає в меню");
        this.requestedName = requestedName;
    }

    public String getRequestedName() {
        return requestedName;
    }
}
