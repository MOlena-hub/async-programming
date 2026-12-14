package coffeeshop;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Статистика робочого дня.
 * <p>
 * Лічильники оновлюються з різних потоків одночасно, тому використано атомарні
 * змінні ({@link AtomicInteger}) — вони гарантують, що жодне збільшення не загубиться.
 */
public final class Statistics {

    private final AtomicInteger served = new AtomicInteger();
    private final AtomicInteger cancelledByClient = new AtomicInteger();
    /** Клієнти, яких не обслужили через збій: замовлення скасовано кав'ярнею або його не прийняли. */
    private final AtomicInteger cancelledByShop = new AtomicInteger();
    private final AtomicInteger refusedAtDoor = new AtomicInteger();
    private final AtomicInteger revenueUah = new AtomicInteger();

    /** Скільки замовлень готується саме зараз і який був максимум за день. */
    private final AtomicInteger inPreparation = new AtomicInteger();
    private final AtomicInteger maxInPreparation = new AtomicInteger();

    private final List<Integer> waitMinutes = new ArrayList<>();   // захищено монітором this

    void recordPaid(int amountUah) {
        revenueUah.addAndGet(amountUah);
    }

    void recordRefund(int amountUah) {
        revenueUah.addAndGet(-amountUah);
    }

    void recordRefusedAtDoor() {
        refusedAtDoor.incrementAndGet();
    }

    void recordCancelledByClient() {
        cancelledByClient.incrementAndGet();
    }

    void recordCancelledByShop() {
        cancelledByShop.incrementAndGet();
    }

    synchronized void recordServed(int waitedMinutes) {
        served.incrementAndGet();
        waitMinutes.add(waitedMinutes);
    }

    /** Почалося приготування ще одного замовлення. Повертає, скільки їх готується тепер. */
    int preparationStarted() {
        int now = inPreparation.incrementAndGet();
        maxInPreparation.accumulateAndGet(now, Math::max);
        return now;
    }

    void preparationFinished() {
        inPreparation.decrementAndGet();
    }

    public int inPreparation() {
        return inPreparation.get();
    }

    public int maxInPreparation() {
        return maxInPreparation.get();
    }

    public int served() {
        return served.get();
    }

    public int cancelledByClient() {
        return cancelledByClient.get();
    }

    public int cancelledByShop() {
        return cancelledByShop.get();
    }

    public int refusedAtDoor() {
        return refusedAtDoor.get();
    }

    public int revenueUah() {
        return revenueUah.get();
    }

    public synchronized int averageWaitMinutes() {
        if (waitMinutes.isEmpty()) {
            return 0;
        }
        int sum = 0;
        for (int w : waitMinutes) {
            sum += w;
        }
        return Math.round((float) sum / waitMinutes.size());
    }

    public synchronized int longestWaitMinutes() {
        int max = 0;
        for (int w : waitMinutes) {
            max = Math.max(max, w);
        }
        return max;
    }
}
