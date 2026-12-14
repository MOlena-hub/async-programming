package coffeeshop;

/**
 * Базовий клас для всіх учасників симуляції, що працюють в окремих потоках:
 * клієнтів, баристи та кавомашини.
 * <p>
 * Реалізує інтерфейс {@link Runnable}: кожен нащадок описує свою поведінку в методі {@code run()},
 * а сам потік створюється окремо — {@code new Thread(actor, name)}.
 * <p>
 * Крім того, учасник зберігає опис того, чим він зараз зайнятий, — його показує табло стану.
 */
public abstract class ShopActor implements Runnable {

    private final String name;
    /** volatile: поле змінює потік учасника, а читає потік табло. */
    private volatile String activity = "ще вдома";

    protected ShopActor(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Учасник симуляції повинен мати ім'я");
        }
        this.name = name.trim();
    }

    public String getName() {
        return name;
    }

    /** Чим учасник зайнятий зараз (людською мовою). */
    public String getActivity() {
        return activity;
    }

    /** Оновити опис поточного заняття. Доступно нащадкам і класам цього пакета (кав'ярні). */
    protected void setActivity(String activity) {
        this.activity = activity;
    }
}
