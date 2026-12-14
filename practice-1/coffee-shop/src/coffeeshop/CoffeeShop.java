package coffeeshop;

import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Кав'ярня — спільний ресурс, з яким працюють усі потоки.
 * <p>
 * Що тут є:
 * <ul>
 *   <li><b>двері</b> — відчинені лише в робочі години; коли зачинено, увійти не можна;</li>
 *   <li><b>термінал замовлень</b> — один на всіх, тому клієнти користуються ним по черзі
 *       (synchronized-блок; ті, хто чекає, перебувають у стані BLOCKED);</li>
 *   <li><b>черга замовлень</b> — оплачені замовлення, які бариста бере в роботу;</li>
 *   <li><b>семафор {@code preparationSlots}</b> на 2 дозволи — кавомашина з двома групами,
 *       тому одночасно готуються не більше двох замовлень.</li>
 * </ul>
 */
public final class CoffeeShop {

    /** Скільки замовлень може готуватися одночасно (у кавомашини дві групи). */
    public static final int MAX_ORDERS_IN_PREPARATION = 2;
    /** Скільки симульованих хвилин клієнт оформлює й оплачує замовлення на терміналі. */
    private static final int TERMINAL_MINUTES = 2;

    /** Стан дверей кав'ярні. */
    private enum DoorState { NOT_OPENED_YET, OPEN, CLOSED }

    private final String name;
    private final int openingMinute;
    private final int closingMinute;
    private final SimulationClock clock;
    private final Journal journal;
    private final StatusBoard board;
    private final Statistics stats = new Statistics();

    /**
     * СЕМАФОР — головний механізм завдання.
     * Кожен дозвіл = одне місце для приготування замовлення. Поки замовлення готується, воно
     * тримає дозвіл; щоб почати третє, треба дочекатися, поки одне з двох звільниться.
     * fair = true: хто раніше почав чекати, той раніше отримає дозвіл.
     */
    private final Semaphore preparationSlots = new Semaphore(MAX_ORDERS_IN_PREPARATION, true);

    /** Потокобезпечна черга оплачених замовлень, з якої бариста бере роботу. */
    private final BlockingQueue<Order> orderQueue = new LinkedBlockingQueue<>();
    private final AtomicInteger orderNumbers = new AtomicInteger();

    /** Монітор терміналу замовлень: одночасно ним користується лише один клієнт. */
    private final Object orderTerminal = new Object();

    /** Потоки кавомашини (по одному на кожен напій) — щоб наприкінці дочекатися їх усіх. */
    private final List<Thread> machineThreads = new CopyOnWriteArrayList<>();

    /** Обробник непередбачених помилок для всіх потоків: повідомляє про збій зрозумілою мовою. */
    private final Thread.UncaughtExceptionHandler errorHandler;

    private DoorState door = DoorState.NOT_OPENED_YET;   // захищено монітором this
    private int clientsInside = 0;                       // захищено монітором this
    /** Чи була аварійна зупинка (тоді термінал більше не приймає замовлень). */
    private boolean emergencyStopped = false;            // захищено монітором this

    public CoffeeShop(String name, int openingMinute, int closingMinute,
                      SimulationClock clock, Journal journal, StatusBoard board) {
        if (openingMinute >= closingMinute) {
            throw new IllegalArgumentException("Час відкриття має бути раніше за час закриття");
        }
        this.name = name;
        this.openingMinute = openingMinute;
        this.closingMinute = closingMinute;
        this.clock = clock;
        this.journal = journal;
        this.board = board;
        this.errorHandler = (thread, error) -> journal.event(
                "НЕПЕРЕДБАЧЕНА ПОМИЛКА у потоці «" + thread.getName() + "»: " + error
                        + ". Цей учасник вибуває, решта кав'ярні працює далі.");
    }

    // ------------------------------------------------------------------ двері та робочі години

    /** Бариста відчиняє кав'ярню. */
    public synchronized void open() {
        if (door != DoorState.NOT_OPENED_YET) {
            return;
        }
        door = DoorState.OPEN;
        journal.event(name + " відчиняє двері! Ласкаво просимо до " + SimulationClock.format(closingMinute) + ".");
    }

    /** Закінчення робочого дня: нових відвідувачів не впускають, тих, хто всередині, обслуговують. */
    public synchronized void close() {
        if (door == DoorState.CLOSED) {
            return;
        }
        door = DoorState.CLOSED;
        String inside = clientsInside == 0
                ? "Усередині нікого немає."
                : "Усередині ще " + Journal.plural(clientsInside, "відвідувач", "відвідувачі", "відвідувачів")
                        + " — усіх, хто встиг зайти, обов'язково обслужать.";
        journal.event("Робочий день скінчився: " + name + " зачиняє двері. Нових відвідувачів більше не впускають. " + inside);
    }

    /**
     * Клієнт намагається увійти.
     *
     * @throws ShopClosedException якщо кав'ярня ще не відчинилась або вже зачинена
     */
    void enter(Client client) throws ShopClosedException {
        synchronized (this) {
            boolean timeIsOver = clock.nowMinutes() >= closingMinute;
            if (door == DoorState.OPEN && !timeIsOver) {
                clientsInside++;
                return;
            }
            stats.recordRefusedAtDoor();
            String reason;
            if (emergencyStopped) {
                reason = "кав'ярня аварійно зачинилась";
            } else if (door == DoorState.NOT_OPENED_YET && !timeIsOver) {
                reason = "кав'ярня ще не відчинилася";
            } else {
                reason = "кав'ярня вже зачинена";
            }
            throw new ShopClosedException(reason + " (працює з " + SimulationClock.format(openingMinute)
                    + " до " + SimulationClock.format(closingMinute) + ")");
        }
    }

    /** Клієнт виходить з кав'ярні. */
    synchronized void leave(Client client) {
        if (clientsInside > 0) {
            clientsInside--;
        }
    }

    /** День закінчено, коли двері зачинені, усередині нікого й немає замовлень у черзі. */
    synchronized boolean isDayOver() {
        return door == DoorState.CLOSED && clientsInside == 0 && orderQueue.isEmpty();
    }

    // ------------------------------------------------------------------ термінал замовлень

    /**
     * Клієнт оформлює й оплачує замовлення на терміналі.
     * <p>
     * Термінал один, тому вхід до нього — synchronized-блок. Поки один клієнт оформлює замовлення
     * (2 хв), інші клієнти, що підійшли, перебувають у стані BLOCKED: вони чекають, поки
     * звільниться монітор терміналу.
     */
    Order placeOrder(Client client, Drink drink) throws InterruptedException, ShopClosedException {
        synchronized (orderTerminal) {
            client.setActivity("оформлення замовлення на терміналі");
            // Монітор утримується навмисно: це і є "термінал зайнятий".
            clock.sleepMinutes(TERMINAL_MINUTES);

            // Перевірка аварійної зупинки і додавання в чергу — атомарно (під монітором кав'ярні),
            // щоб замовлення не потрапило в чергу, яку вже ніхто не обслуговуватиме.
            synchronized (this) {
                if (emergencyStopped) {
                    stats.recordCancelledByShop();
                    throw new ShopClosedException("термінал вимкнено — кав'ярня аварійно зачинилась");
                }
                Order order = new Order(orderNumbers.incrementAndGet(), client.getName(), drink, clock.nowMinutes());
                stats.recordPaid(drink.priceUah());
                journal.event(client.getName() + " оплачує " + drink.lower() + " (" + drink.priceUah() + " грн) на терміналі. "
                        + "Замовлення #" + order.number() + " передано баристі (у черзі до баристи: "
                        + (orderQueue.size() + 1) + ").");
                orderQueue.add(order);
                return order;
            }
        }
    }

    // ------------------------------------------------------------------ робота баристи

    /** Взяти наступне замовлення з черги; якщо черга порожня — чекати не довше timeoutMillis. */
    Order nextOrder(long timeoutMillis) throws InterruptedException {
        return orderQueue.poll(timeoutMillis, TimeUnit.MILLISECONDS);
    }

    boolean hasFreePreparationSlot() {
        return preparationSlots.availablePermits() > 0;
    }

    /** Зайняти місце для приготування. Якщо обидва зайняті — потік чекає (WAITING). */
    void acquirePreparationSlot() throws InterruptedException {
        preparationSlots.acquire();
    }

    /** Звільнити місце для приготування. */
    void releasePreparationSlot() {
        preparationSlots.release();
    }

    /**
     * Дочекатися, поки завершаться всі замовлення, що готуються.
     * Хитрість: забираємо ВСІ дозволи семафора — це можливо лише тоді, коли жоден напій не готується.
     */
    void awaitAllPreparationsFinished() throws InterruptedException {
        preparationSlots.acquire(MAX_ORDERS_IN_PREPARATION);
        preparationSlots.release(MAX_ORDERS_IN_PREPARATION);
    }

    /** Запустити окремий потік кавомашини, який приготує напій для замовлення. */
    void startBrewing(Order order) {
        BrewingTask task = new BrewingTask(this, order);
        Thread thread = new Thread(task, "Кавомашина-" + order.number());   // потік створено: стан NEW
        thread.setUncaughtExceptionHandler(errorHandler);
        board.registerTemporary(thread, task);
        machineThreads.add(thread);
        thread.start();                                                     // потік запущено: RUNNABLE
    }

    // ------------------------------------------------------------------ скасування і аварії

    /** Клієнт скасовує замовлення (можливо лише поки його не почали готувати). Гроші повертаються. */
    boolean cancelByClient(Order order) {
        if (!order.cancel("клієнт не дочекався", false)) {
            return false;
        }
        stats.recordRefund(order.drink().priceUah());
        stats.recordCancelledByClient();
        return true;
    }

    /** Кав'ярня скасовує замовлення через збій. Гроші повертаються. */
    void cancelByShop(Order order, String reason) {
        // Тримаємо монітор замовлення, доки не запишемо подію в журнал: клієнт, якого розбудить cancel(),
        // не зможе продовжити роботу, поки монітор не звільниться, тож повідомлення йдуть у правильному порядку.
        synchronized (order) {
            if (order.cancel(reason, true)) {
                stats.recordRefund(order.drink().priceUah());
                stats.recordCancelledByShop();
                journal.event("Замовлення #" + order.number() + " скасовано: " + reason
                        + ". Гроші (" + order.drink().priceUah() + " грн) повернено.");
            }
        }
    }

    /**
     * Аварійна зупинка (наприклад, бариста змушений піти через помилку):
     * двері зачиняються, усі замовлення з черги скасовуються з поверненням коштів,
     * щоб жоден клієнт не чекав вічно.
     */
    synchronized void emergencyStop(String reason) {
        emergencyStopped = true;
        door = DoorState.CLOSED;
        journal.event("АВАРІЙНА ЗУПИНКА: " + reason + ". Кав'ярня зачиняється, замовлення з черги скасовуються.");
        Order order;
        while ((order = orderQueue.poll()) != null) {
            cancelByShop(order, reason);
        }
    }

    // ------------------------------------------------------------------ гетери

    public String name() {
        return name;
    }

    public int openingMinute() {
        return openingMinute;
    }

    public int closingMinute() {
        return closingMinute;
    }

    public SimulationClock clock() {
        return clock;
    }

    public Journal journal() {
        return journal;
    }

    public StatusBoard board() {
        return board;
    }

    public Statistics stats() {
        return stats;
    }

    public Thread.UncaughtExceptionHandler errorHandler() {
        return errorHandler;
    }

    public List<Thread> machineThreads() {
        return machineThreads;
    }
}
