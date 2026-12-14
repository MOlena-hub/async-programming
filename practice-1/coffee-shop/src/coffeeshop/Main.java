package coffeeshop;

import java.util.ArrayList;
import java.util.List;

/**
 * Лабораторна робота «Багатопотоковість у Java». Варіант 5 — «Кав'ярня».
 * <p>
 * Точка входу програми. Головний потік (main) виконує роль "розкладу дня":
 * <ol>
 *   <li>створює кав'ярню, баристу і клієнтів та їхні потоки (стан NEW);</li>
 *   <li>запускає потоки ({@code start()});</li>
 *   <li>у визначені моменти друкує табло стану потоків;</li>
 *   <li>о 10:00 зачиняє кав'ярню;</li>
 *   <li>чекає завершення всіх потоків ({@code join()}) і друкує підсумки дня.</li>
 * </ol>
 */
public final class Main {

    /** За замовчуванням одна хвилина в кав'ярні = 100 мс реального часу. */
    private static final long DEFAULT_MILLIS_PER_MINUTE = 100;
    /** Допустимі межі для швидкості симуляції, яку можна задати аргументом командного рядка. */
    private static final long MIN_MILLIS_PER_MINUTE = 20;
    private static final long MAX_MILLIS_PER_MINUTE = 1_000;

    private static final String SIMULATION_START = "07:50";
    private static final String OPENING_TIME = "08:00";
    private static final String CLOSING_TIME = "10:00";

    /** Моменти для табло стану — підібрані так, щоб показати ранковий наплив і повністю зайняту кавомашину. */
    private static final String RUSH_SNAPSHOT_TIME = "08:33";
    private static final String BUSY_MACHINE_SNAPSHOT_TIME = "08:42";

    /** Скільки максимум (реальних мс) чекати завершення всіх потоків, перш ніж зупиняти їх примусово. */
    private static final long JOIN_TIMEOUT_MILLIS = 60_000;

    /**
     * Список відвідувачів на день: ім'я, час приходу, бажаний напій, терпіння (хв).
     * Деякі записи навмисно демонструють особливі ситуації.
     */
    private static final String[][] CLIENT_SCHEDULE = {
            {"Олена",     "07:55", "Капучино",  "30"},  // прийде, коли ще зачинено
            {"Андрій",    "08:05", "Американо", "30"},
            {"Марія",     "08:12", "Лате",      "30"},
            {"Тарас",     "08:30", "Раф",       "45"},  // ранковий наплив: кілька людей майже одночасно
            {"Ірина",     "08:30", "Лате",      "45"},
            {"Богдан",    "08:31", "Капучино",  "45"},
            {"Софія",     "08:31", "Матча",     "45"},  // такого напою немає в меню
            {"Максим",    "08:33", "Еспресо",   "5"},   // поспішає: чекатиме лише 5 хв
            {"Невідомий", "25:70", "Лате",      "30"},  // помилка в даних: такого часу не існує
            {"Катерина",  "09:15", "Еспресо",   "30"},
            {"Дмитро",    "09:55", "Капучино",  "30"},  // встигає перед закриттям
            {"Юлія",      "10:05", "Лате",      "30"},  // прийде, коли вже зачинено
    };

    private Main() {
        // утилітний клас: об'єкти не створюються
    }

    public static void main(String[] args) {
        ConsoleEncoding.setup();                 // українські літери в консолі Windows
        String speedWarning = null;
        long millisPerMinute = DEFAULT_MILLIS_PER_MINUTE;
        if (args.length > 0) {
            try {
                millisPerMinute = parseSpeed(args[0]);
            } catch (IllegalArgumentException e) {
                speedWarning = "  ! Аргумент «" + args[0] + "» не підходить: " + e.getMessage()
                        + ". Використовую стандартну швидкість — " + DEFAULT_MILLIS_PER_MINUTE + " мс на хвилину.";
            }
        }

        SimulationClock clock = new SimulationClock(SimulationClock.parse(SIMULATION_START), millisPerMinute);
        Journal journal = new Journal(clock);
        StatusBoard board = new StatusBoard(journal, clock);
        CoffeeShop shop = new CoffeeShop("Кав'ярня «Зерно»",
                SimulationClock.parse(OPENING_TIME), SimulationClock.parse(CLOSING_TIME), clock, journal, board);

        printIntro(shop, millisPerMinute);
        if (speedWarning != null) {
            journal.line(speedWarning);
        }

        // 1. Створюємо учасників (об'єкти Runnable) і потоки для них. Потоки ще не запущені — стан NEW.
        Barista barista = new Barista("Бариста Оксана", shop);
        List<Client> clients = createClients(shop);

        List<Thread> threads = new ArrayList<>();
        threads.add(createThread(barista, "Бариста", shop));
        for (Client client : clients) {
            threads.add(createThread(client, "Клієнт-" + client.getName(), shop));
        }
        board.print("потоки створено, але ще не запущено");

        // 2. Запускаємо годинник і всі потоки.
        clock.start();
        journal.event("Починається новий день. Запускаємо " + Journal.plural(threads.size(), "потік", "потоки", "потоків") + ".");
        for (Thread thread : threads) {
            thread.start();
        }

        // 3. Розклад дня: табло, закриття, очікування завершення.
        try {
            clock.sleepUntil(SimulationClock.parse(RUSH_SNAPSHOT_TIME));
            board.print("ранковий наплив, черга до терміналу");

            clock.sleepUntil(SimulationClock.parse(BUSY_MACHINE_SNAPSHOT_TIME));
            board.print("кавомашина зайнята повністю");

            clock.sleepUntil(shop.closingMinute());
            shop.close();
            board.print("щойно після закриття");

            waitForEveryone(threads, shop, journal);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            journal.event("Симуляцію перервано — зупиняємо всіх учасників.");
            for (Thread thread : threads) {
                thread.interrupt();
            }
        }

        board.print("кінець дня, усі потоки завершились");
        printSummary(shop, clients.size(), board);
    }

    /**
     * Створює клієнтів зі списку. Записи з помилками (неіснуючий час, нечислове терпіння тощо)
     * не зупиняють програму: про них повідомляється, і запис пропускається.
     */
    private static List<Client> createClients(CoffeeShop shop) {
        Journal journal = shop.journal();
        List<Client> clients = new ArrayList<>();
        for (String[] record : CLIENT_SCHEDULE) {
            String name = record.length > 0 ? record[0] : "?";
            try {
                if (record.length != 4) {
                    throw new IllegalArgumentException("запис має містити 4 поля, а містить " + record.length);
                }
                int arrival = SimulationClock.parse(record[1]);
                int patience = parsePatience(record[3]);
                clients.add(new Client(name, shop, arrival, record[2], patience));
            } catch (IllegalArgumentException e) {
                journal.line("  ! Помилка у списку відвідувачів: запис «" + name + "» пропущено, бо " + e.getMessage() + ".");
            }
        }
        journal.line("");
        return clients;
    }

    /** Розбирає швидкість симуляції (мс реального часу на одну хвилину кав'ярні) з аргументу командного рядка. */
    private static long parseSpeed(String text) {
        long value;
        try {
            value = Long.parseLong(text.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("потрібне ціле число мілісекунд");
        }
        if (value < MIN_MILLIS_PER_MINUTE || value > MAX_MILLIS_PER_MINUTE) {
            throw new IllegalArgumentException("значення має бути від " + MIN_MILLIS_PER_MINUTE
                    + " до " + MAX_MILLIS_PER_MINUTE);
        }
        return value;
    }

    private static int parsePatience(String text) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("терпіння «" + text + "» має бути цілим числом хвилин");
        }
    }

    /** Створює потік для учасника: Runnable передається в конструктор Thread. */
    private static Thread createThread(ShopActor actor, String threadName, CoffeeShop shop) {
        Thread thread = new Thread(actor, threadName);
        thread.setUncaughtExceptionHandler(shop.errorHandler());
        shop.board().register(thread, actor);
        return thread;
    }

    /**
     * Головний потік чекає завершення всіх інших (join). Якщо хтось "завис" довше за ліміт —
     * його переривають, щоб програма гарантовано завершилась.
     */
    private static void waitForEveryone(List<Thread> threads, CoffeeShop shop, Journal journal)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + JOIN_TIMEOUT_MILLIS;
        for (Thread thread : threads) {
            joinWithDeadline(thread, deadline, journal);
        }
        // Нові потоки кавомашини після завершення баристи вже не з'являться — чекаємо й на них.
        for (Thread thread : shop.machineThreads()) {
            joinWithDeadline(thread, deadline, journal);
        }
    }

    private static void joinWithDeadline(Thread thread, long deadline, Journal journal) throws InterruptedException {
        long left = deadline - System.currentTimeMillis();
        if (left > 0) {
            thread.join(left);
        }
        if (thread.isAlive()) {
            journal.event("Учасник «" + thread.getName() + "» не завершився вчасно — зупиняємо його примусово.");
            thread.interrupt();
            thread.join(1_000);
        }
    }

    private static void printIntro(CoffeeShop shop, long millisPerMinute) {
        Journal journal = shop.journal();
        List<String> lines = new ArrayList<>();
        String rule = "=".repeat(100);
        lines.add(rule);
        lines.add("  СИМУЛЯЦІЯ РОБОТИ: " + shop.name().toUpperCase() + "   (лабораторна робота, варіант 5)");
        lines.add(rule);
        lines.add("Режим роботи: " + SimulationClock.format(shop.openingMinute()) + "–"
                + SimulationClock.format(shop.closingMinute())
                + ". Коли кав'ярня зачинена, ніхто не може увійти; після закриття бариста");
        lines.add("лише доробляє замовлення тих, хто встиг зайти, прибирає і йде додому.");
        lines.add("Кавомашина має дві групи: одночасно готуються не більше " + CoffeeShop.MAX_ORDERS_IN_PREPARATION
                + " замовлень (це контролює семафор).");
        lines.add("Термінал замовлень один: клієнти користуються ним по черзі.");
        lines.add("Меню: " + Drink.menuAsText() + ".");
        lines.add("Час прискорено: 1 хвилина в кав'ярні = " + millisPerMinute + " мс реального часу.");
        lines.add("");
        lines.addAll(StatusBoard.legend());
        lines.add("");
        journal.block(lines);
    }

    private static void printSummary(CoffeeShop shop, int clientsTotal, StatusBoard board) {
        Statistics s = shop.stats();
        List<String> lines = new ArrayList<>();
        String rule = "=".repeat(100);
        lines.add(rule);
        lines.add("  ПІДСУМКИ ДНЯ");
        lines.add(rule);
        lines.add(String.format("Відвідувачів у списку:                       %d", clientsTotal));
        lines.add(String.format("  отримали свою каву:                        %d", s.served()));
        lines.add(String.format("  не дочекались і скасували замовлення:      %d", s.cancelledByClient()));
        if (s.cancelledByShop() > 0) {
            lines.add(String.format("  не обслужені через збій у кав'ярні:        %d", s.cancelledByShop()));
        }
        lines.add(String.format("  не змогли увійти, бо було зачинено:        %d", s.refusedAtDoor()));
        int accounted = s.served() + s.cancelledByClient() + s.cancelledByShop() + s.refusedAtDoor();
        if (accounted != clientsTotal) {
            lines.add("  Увага: долю " + (clientsTotal - accounted) + " відвідувачів не вдалося відстежити (див. журнал помилок).");
        }
        lines.add(String.format("Виручка (з урахуванням повернень):           %d грн", s.revenueUah()));
        lines.add(String.format("Середній час очікування кави:                %d хв (найдовше — %d хв)",
                s.averageWaitMinutes(), s.longestWaitMinutes()));
        boolean limitRespected = s.maxInPreparation() <= CoffeeShop.MAX_ORDERS_IN_PREPARATION;
        lines.add(String.format("Найбільше замовлень готувалось одночасно:    %d (дозволено %d) — %s",
                s.maxInPreparation(), CoffeeShop.MAX_ORDERS_IN_PREPARATION,
                limitRespected ? "обмеження семафора дотримано." : "ОБМЕЖЕННЯ ПОРУШЕНО!"));
        lines.add("");
        lines.add("Стани потоків, які зафіксувало табло протягом дня:");
        for (Thread.State state : Thread.State.values()) {
            String mark = board.observedStates().contains(state) ? "[так]" : "[ні] ";
            lines.add(String.format("  %s %-13s — %s", mark, state, StatusBoard.meaning(state)));
        }
        lines.add(rule);
        shop.journal().block(lines);
    }
}
