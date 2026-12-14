package coffeeshop;

/**
 * Виняток: спроба увійти до кав'ярні, коли вона зачинена
 * (ще не відчинилась або вже закінчила робочий день).
 */
public class ShopClosedException extends Exception {

    private static final long serialVersionUID = 1L;

    public ShopClosedException(String message) {
        super(message);
    }
}
