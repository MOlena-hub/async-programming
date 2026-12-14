package coffeeshop;

/**
 * Бариста — єдиний працівник кав'ярні, працює в окремому потоці.
 * <p>
 * Робочий день баристи:
 * <ol>
 *   <li>приходить заздалегідь, готує кав'ярню і о 08:00 відчиняє двері;</li>
 *   <li>бере замовлення з черги; перед початком приготування займає дозвіл семафора
 *       (місце на кавомашині). Якщо обидва місця зайняті — чекає (WAITING);</li>
 *   <li>меле й утрамбовує каву (2 хв), після чого ставить напій на кавомашину —
 *       окремий потік {@link BrewingTask}, а сам береться за наступне замовлення;</li>
 *   <li>після закриття не приймає нових гостей, але доробляє замовлення тих, хто встиг увійти,
 *       дочікується кавомашини, прибирає і йде додому.</li>
 * </ol>
 */
public final class Barista extends ShopActor {

    private static final int GRIND_MINUTES = 2;        // помол і утрамбовка для одного замовлення
    private static final int CLEANUP_MINUTES = 10;     // прибирання після закриття
    private static final int QUEUE_CHECK_MINUTES = 1;  // як часто бариста перевіряє, чи не закінчився день

    private final CoffeeShop shop;

    public Barista(String name, CoffeeShop shop) {
        super(name);
        if (shop == null) {
            throw new IllegalArgumentException("Бариста має працювати в якійсь кав'ярні");
        }
        this.shop = shop;
    }

    @Override
    public void run() {
        Journal journal = shop.journal();
        try {
            setActivity("підготовка кав'ярні до відкриття");
            journal.event(getName() + " приходить на роботу: вмикає кавомашину, розставляє чашки.");
            shop.clock().sleepUntil(shop.openingMinute());      // TIMED_WAITING
            shop.open();

            serveOrders();
            finishDay();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            journal.event("Роботу баристи терміново перервано.");
            shop.emergencyStop("бариста змушений терміново піти");
        } catch (RuntimeException e) {
            // Непередбачена помилка: зачиняємо кав'ярню, щоб клієнти не чекали вічно,
            // і передаємо помилку далі — її повідомить UncaughtExceptionHandler.
            shop.emergencyStop("у баристи сталася непередбачена помилка");
            throw e;
        } finally {
            setActivity("робочий день завершено");
        }
    }

    /** Головний цикл: обслуговувати замовлення, доки день не закінчиться. */
    private void serveOrders() throws InterruptedException {
        while (true) {
            setActivity("очікування нових замовлень");
            // Чекаємо замовлення не довше хвилини, щоб регулярно перевіряти, чи не закінчився день.
            Order order = shop.nextOrder(shop.clock().toMillis(QUEUE_CHECK_MINUTES));   // TIMED_WAITING
            if (order == null) {
                if (shop.isDayOver()) {
                    return;
                }
                continue;
            }
            prepare(order);
        }
    }

    /** Приготування одного замовлення з використанням семафора. */
    private void prepare(Order order) throws InterruptedException {
        Journal journal = shop.journal();

        if (order.status() == Order.Status.CANCELLED) {
            journal.event("Замовлення #" + order.number() + " вже скасоване клієнтом — " + getName() + " його пропускає.");
            return;
        }

        if (!shop.hasFreePreparationSlot()) {
            journal.event("На кавомашині вже готуються " + CoffeeShop.MAX_ORDERS_IN_PREPARATION
                    + " замовлення — це максимум. " + getName() + " чекає, поки одне з них буде готове, щоб узятися за #"
                    + order.number() + ".");
        }
        setActivity("чекає вільне місце на кавомашині (#" + order.number() + ")");
        try {
            shop.acquirePreparationSlot();      // СЕМАФОР: WAITING, якщо обидва місця зайняті
        } catch (InterruptedException e) {
            // Баристу перервали, поки він чекав: замовлення в його руках треба скасувати й повернути гроші.
            shop.cancelByShop(order, "бариста змушений терміново піти");
            throw e;
        }

        boolean slotHandedToMachine = false;
        try {
            // Поки бариста чекав, клієнт міг скасувати замовлення.
            if (!order.tryStartPreparation()) {
                journal.event("Замовлення #" + order.number() + " вже скасоване клієнтом — " + getName() + " його пропускає.");
                return;                           // дозвіл семафора повернеться у finally
            }
            int nowPreparing = shop.stats().preparationStarted();
            try {
                setActivity("готує #" + order.number() + ": меле зерна, утрамбовує");
                journal.event(getName() + " береться за " + order.describe() + ": меле зерна, утрамбовує. "
                        + "Зараз готується замовлень: " + nowPreparing + " з " + CoffeeShop.MAX_ORDERS_IN_PREPARATION + ".");
                shop.clock().sleepMinutes(GRIND_MINUTES);                 // TIMED_WAITING

                journal.event(getName() + " ставить " + order.drink().lower() + " на кавомашину (~"
                        + order.drink().brewMinutes() + " хв) і переходить до наступного замовлення.");
                shop.startBrewing(order);         // окремий потік; далі дозвіл звільнить уже він
                slotHandedToMachine = true;
            } finally {
                if (!slotHandedToMachine) {
                    // Приготування зірвалося (переривання або помилка) — скасовуємо з поверненням коштів.
                    shop.stats().preparationFinished();
                    shop.cancelByShop(order, "приготування перервано");
                }
            }
        } finally {
            if (!slotHandedToMachine) {
                shop.releasePreparationSlot();    // дозвіл семафора не можна "загубити"
            }
        }
    }

    /** Кінець робочого дня: дочекатися кавомашини, прибрати, піти додому. */
    private void finishDay() throws InterruptedException {
        Journal journal = shop.journal();
        setActivity("чекає, поки кавомашина доробить напої");
        shop.awaitAllPreparationsFinished();     // забирає всі дозволи семафора = нічого не готується

        setActivity("прибирання після закриття");
        journal.event("Усі замовлення виконано. " + getName() + " вимикає кавомашину й прибирає.");
        shop.clock().sleepMinutes(CLEANUP_MINUTES);

        journal.event(getName() + " іде додому. Робочий день завершено.");
    }
}
