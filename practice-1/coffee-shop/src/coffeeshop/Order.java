package coffeeshop;

/**
 * Замовлення одного клієнта.
 * <p>
 * Замовлення — спільний об'єкт для кількох потоків: клієнт чекає на нього,
 * бариста починає готувати, потік кавомашини позначає готовим.
 * Тому всі методи, що читають чи змінюють статус, синхронізовані, а клієнт
 * чекає на зміну статусу через {@code wait()}, а потоки, що змінюють статус,
 * будять його через {@code notifyAll()}.
 */
public final class Order {

    /** Етапи життя замовлення. */
    public enum Status {
        QUEUED,       // оплачене, чекає своєї черги
        IN_PROGRESS,  // бариста його готує
        READY,        // напій готовий і виданий
        CANCELLED     // скасоване (клієнтом або кав'ярнею)
    }

    private final int number;
    private final String clientName;
    private final Drink drink;
    /** Час оформлення (хвилини від півночі) — щоб порахувати, скільки клієнт чекав. */
    private final int placedAtMinute;

    private Status status = Status.QUEUED;   // захищено монітором this
    private String cancelReason;             // захищено монітором this

    public Order(int number, String clientName, Drink drink, int placedAtMinute) {
        if (number <= 0) {
            throw new IllegalArgumentException("Номер замовлення має бути додатним");
        }
        if (clientName == null || clientName.isBlank() || drink == null) {
            throw new IllegalArgumentException("Замовлення має містити ім'я клієнта та напій");
        }
        this.number = number;
        this.clientName = clientName;
        this.drink = drink;
        this.placedAtMinute = placedAtMinute;
    }

    public int number() {
        return number;
    }

    public String clientName() {
        return clientName;
    }

    public Drink drink() {
        return drink;
    }

    public int placedAtMinute() {
        return placedAtMinute;
    }

    /** Короткий опис для журналу: "замовлення #5 (Богдан, капучино)". */
    public String describe() {
        return "замовлення #" + number + " (" + clientName + ", " + drink.lower() + ")";
    }

    public synchronized Status status() {
        return status;
    }

    public synchronized String cancelReason() {
        return cancelReason;
    }

    /**
     * Бариста береться за замовлення. Успішно лише тоді, коли замовлення ще в черзі
     * (клієнт міг встигнути його скасувати).
     */
    public synchronized boolean tryStartPreparation() {
        if (status != Status.QUEUED) {
            return false;
        }
        status = Status.IN_PROGRESS;
        return true;
    }

    /** Напій готовий — будимо клієнта, який чекає. */
    public synchronized void markReady() {
        if (status == Status.IN_PROGRESS) {
            status = Status.READY;
            notifyAll();
        }
    }

    /**
     * Скасувати замовлення (клієнтом або кав'ярнею).
     *
     * @param allowWhileInProgress чи можна скасувати замовлення, яке вже готується
     *                             (клієнт — не може, кав'ярня при аварії — може)
     * @return true, якщо замовлення справді скасовано цим викликом
     */
    public synchronized boolean cancel(String reason, boolean allowWhileInProgress) {
        boolean canCancel = status == Status.QUEUED
                || (allowWhileInProgress && status == Status.IN_PROGRESS);
        if (!canCancel) {
            return false;
        }
        status = Status.CANCELLED;
        cancelReason = reason;
        notifyAll();
        return true;
    }

    /**
     * Чекати, доки замовлення буде завершене (готове або скасоване), але не довше вказаного часу.
     * Потік, що чекає, перебуває у стані TIMED_WAITING.
     *
     * @return статус на момент повернення (може бути ще QUEUED/IN_PROGRESS, якщо час вийшов)
     */
    public synchronized Status awaitCompletion(long timeoutMillis) throws InterruptedException {
        long deadline = System.nanoTime() + timeoutMillis * 1_000_000L;
        while (!isFinished()) {
            long leftMillis = (deadline - System.nanoTime()) / 1_000_000L;
            if (leftMillis <= 0) {
                break;
            }
            wait(leftMillis);
        }
        return status;
    }

    /**
     * Чекати завершення замовлення без обмеження часу.
     * Потік, що чекає, перебуває у стані WAITING.
     */
    public synchronized Status awaitCompletion() throws InterruptedException {
        while (!isFinished()) {
            wait();
        }
        return status;
    }

    private boolean isFinished() {
        return status == Status.READY || status == Status.CANCELLED;
    }
}
