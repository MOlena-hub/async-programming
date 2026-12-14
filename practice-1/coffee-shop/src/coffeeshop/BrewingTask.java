package coffeeshop;

/**
 * Приготування одного напою на кавомашині — окремий короткоживучий потік.
 * <p>
 * Бариста запускає цей потік, коли вже зайняв для замовлення дозвіл семафора.
 * Коли напій готовий, потік будить клієнта ({@link Order#markReady()}) і
 * <b>обов'язково</b> повертає дозвіл семафора — у блоці {@code finally}, тобто навіть
 * якщо під час приготування станеться помилка. Інакше кавомашина "зависла" б назавжди.
 */
public final class BrewingTask extends ShopActor {

    private final CoffeeShop shop;
    private final Order order;

    public BrewingTask(CoffeeShop shop, Order order) {
        super("Кавомашина (#" + order.number() + ")");
        this.shop = shop;
        this.order = order;
    }

    @Override
    public void run() {
        boolean ready = false;
        try {
            setActivity("варить " + order.drink().lower() + " для замовлення #" + order.number());
            shop.clock().sleepMinutes(order.drink().brewMinutes());     // TIMED_WAITING

            shop.journal().event("Готово: " + order.describe() + " — можна забирати!");
            order.markReady();                                          // будимо клієнта
            ready = true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            shop.journal().event("Приготування " + order.describe() + " перервано.");
        } finally {
            if (!ready) {
                shop.cancelByShop(order, "кавомашина не змогла приготувати напій");
            }
            shop.stats().preparationFinished();
            shop.releasePreparationSlot();                              // місце на кавомашині вільне
            setActivity(ready ? "напій видано" : "приготування скасовано");
        }
    }
}
