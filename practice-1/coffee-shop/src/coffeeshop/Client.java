package coffeeshop;

/**
 * Клієнт кав'ярні. Кожен клієнт працює в окремому потоці.
 * <p>
 * Сценарій клієнта:
 * <ol>
 *   <li>йде до кав'ярні до свого часу приходу (TIMED_WAITING);</li>
 *   <li>намагається увійти — якщо зачинено, отримує {@link ShopClosedException} і йде;</li>
 *   <li>обирає напій у меню — якщо такого немає, отримує {@link UnknownDrinkException} і бере американо;</li>
 *   <li>оформлює замовлення на терміналі (поки термінал зайнятий — BLOCKED);</li>
 *   <li>чекає на каву не довше, ніж дозволяє терпіння (TIMED_WAITING); якщо замовлення ще
 *       не почали готувати — скасовує його, інакше дочікується (WAITING);</li>
 *   <li>забирає каву й іде (потік завершується — TERMINATED).</li>
 * </ol>
 */
public final class Client extends ShopActor {

    /** Напій, який пропонують замість відсутнього в меню. */
    private static final Drink FALLBACK_DRINK = Drink.AMERICANO;

    private final CoffeeShop shop;
    private final int arrivalMinute;
    /** Назва напою так, як її каже клієнт (може бути відсутня в меню). */
    private final String wantedDrink;
    /** Скільки хвилин клієнт готовий чекати, поки замовлення почнуть готувати. */
    private final int patienceMinutes;
    /** Чи завернули клієнта на вході (поле змінює і читає лише потік самого клієнта). */
    private boolean refusedAtDoor = false;

    public Client(String name, CoffeeShop shop, int arrivalMinute, String wantedDrink, int patienceMinutes) {
        super(name);
        if (shop == null) {
            throw new IllegalArgumentException("Клієнт має знати, до якої кав'ярні йде");
        }
        if (patienceMinutes <= 0) {
            throw new IllegalArgumentException("терпіння клієнта має бути додатним, а вказано " + patienceMinutes);
        }
        this.shop = shop;
        this.arrivalMinute = arrivalMinute;
        this.wantedDrink = wantedDrink;
        this.patienceMinutes = patienceMinutes;
    }

    @Override
    public void run() {
        Journal journal = shop.journal();
        try {
            setActivity("у дорозі до кав'ярні (о " + SimulationClock.format(arrivalMinute) + ")");
            shop.clock().sleepUntil(arrivalMinute);      // TIMED_WAITING
            visitShop();
        } catch (InterruptedException e) {
            // Потік попросили зупинитися — відновлюємо прапорець переривання і акуратно завершуємо роботу.
            Thread.currentThread().interrupt();
            journal.event(getName() + " терміново йде (роботу потоку перервано).");
        } finally {
            if (!refusedAtDoor) {
                setActivity("візит завершено");
            }
        }
    }

    /** Усе, що відбувається від спроби увійти до виходу з кав'ярні. */
    private void visitShop() throws InterruptedException {
        Journal journal = shop.journal();
        try {
            shop.enter(this);
        } catch (ShopClosedException e) {
            journal.event(getName() + " підходить до кав'ярні, але двері зачинені: " + e.getMessage()
                    + ". " + getName() + " іде деінде.");
            refusedAtDoor = true;
            setActivity("не вдалося увійти — було зачинено");
            return;
        }

        journal.event(getName() + " заходить до кав'ярні.");
        try {
            setActivity("вибір напою в меню");
            Drink drink = chooseDrink();

            setActivity("черга до терміналу замовлень");
            Order order;
            try {
                order = shop.placeOrder(this, drink);    // BLOCKED, поки термінал зайнятий
            } catch (ShopClosedException e) {
                journal.event(getName() + " не може оформити замовлення: " + e.getMessage() + ". "
                        + getName() + " іде з кав'ярні.");
                return;
            }

            waitForCoffee(order);
        } finally {
            shop.leave(this);                            // вихід — навіть якщо сталася помилка
        }
    }

    /** Шукає бажаний напій у меню; якщо його немає — обирає запасний варіант. */
    private Drink chooseDrink() {
        try {
            Drink drink = Drink.fromMenu(wantedDrink);
            journal().event(getName() + " обирає " + drink.lower() + ".");
            return drink;
        } catch (UnknownDrinkException e) {
            journal().event(getName() + " хоче «" + e.getRequestedName() + "», але такого напою немає в меню. "
                    + getName() + " обирає " + FALLBACK_DRINK.lower() + ".");
            return FALLBACK_DRINK;
        }
    }

    /** Очікування кави з урахуванням терпіння. */
    private void waitForCoffee(Order order) throws InterruptedException {
        setActivity("очікування кави, замовлення #" + order.number());
        Order.Status status;
        try {
            status = order.awaitCompletion(shop.clock().toMillis(patienceMinutes));   // TIMED_WAITING

            if (status == Order.Status.QUEUED || status == Order.Status.IN_PROGRESS) {
                // Терпіння скінчилося.
                if (shop.cancelByClient(order)) {
                    journal().event(getName() + " чекає вже " + patienceMinutes + " хв, а замовлення #" + order.number()
                            + " ще навіть не почали готувати. " + getName() + " скасовує його, отримує назад "
                            + order.drink().priceUah() + " грн і йде.");
                    return;
                }
                journal().event(getName() + " чекає вже " + patienceMinutes + " хв, але замовлення #" + order.number()
                        + " вже готується — " + getName() + " вирішує дочекатися.");
                setActivity("дочікується кави, замовлення #" + order.number());
                status = order.awaitCompletion();                                     // WAITING
            }
        } catch (InterruptedException e) {
            // Якщо клієнта перервали під час очікування — пробуємо скасувати замовлення, щоб повернути гроші.
            if (shop.cancelByClient(order)) {
                journal().event(getName() + " скасовує замовлення #" + order.number() + " і отримує назад "
                        + order.drink().priceUah() + " грн.");
            }
            throw e;
        }

        if (status == Order.Status.READY) {
            int waited = shop.clock().nowMinutes() - order.placedAtMinute();
            shop.stats().recordServed(waited);
            journal().event(getName() + " забирає " + order.drink().lower() + " (очікування — " + waited
                    + " хв) і йде з кав'ярні.");
        } else if (status == Order.Status.CANCELLED) {
            journal().event(getName() + " отримує назад " + order.drink().priceUah() + " грн (причина: "
                    + order.cancelReason() + ") і йде з кав'ярні.");
        }
    }

    private Journal journal() {
        return shop.journal();
    }
}
