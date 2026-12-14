package coffeeshop;

/**
 * Симульований годинник кав'ярні.
 * <p>
 * Щоб симуляція робочого дня не тривала годинами, час прискорено:
 * одна "кав'ярняна" хвилина триває {@code realMillisPerMinute} мілісекунд реального часу
 * (за замовчуванням 100 мс, тобто дві години роботи кав'ярні проходять за 12 секунд).
 * <p>
 * Усі потоки користуються одним годинником, тому їхні дії узгоджені в часі.
 * Клас незмінний (immutable) після створення, тож безпечний для багатьох потоків.
 */
public final class SimulationClock {

    private static final int MINUTES_PER_DAY = 24 * 60;

    /** Час доби (у хвилинах від півночі), з якого стартує симуляція. */
    private final int startMinuteOfDay;
    /** Скільки реальних мілісекунд триває одна симульована хвилина. */
    private final long realMillisPerMinute;
    /**
     * Момент реального часу, коли годинник було запущено ({@link #start()}).
     * volatile: значення записує головний потік, а читають усі інші.
     */
    private volatile long startNanos;
    private volatile boolean started = false;

    public SimulationClock(int startMinuteOfDay, long realMillisPerMinute) {
        if (startMinuteOfDay < 0 || startMinuteOfDay >= MINUTES_PER_DAY) {
            throw new IllegalArgumentException("Некоректний час старту симуляції: " + startMinuteOfDay);
        }
        if (realMillisPerMinute <= 0) {
            throw new IllegalArgumentException("Тривалість хвилини має бути додатною: " + realMillisPerMinute);
        }
        this.startMinuteOfDay = startMinuteOfDay;
        this.realMillisPerMinute = realMillisPerMinute;
    }

    /**
     * Запустити годинник. Викликається безпосередньо перед запуском потоків, щоб час,
     * витрачений на підготовку програми, не "з'їдав" робочий день кав'ярні.
     * До запуску годинник показує час старту симуляції.
     */
    public synchronized void start() {
        if (started) {
            throw new IllegalStateException("Годинник уже запущено");
        }
        startNanos = System.nanoTime();
        started = true;
    }

    /** Скільки реальних мілісекунд минуло від запуску годинника (0, якщо ще не запущено). */
    private long elapsedMillis() {
        return started ? (System.nanoTime() - startNanos) / 1_000_000L : 0;
    }

    /** Поточний симульований час у хвилинах від півночі. */
    public int nowMinutes() {
        return startMinuteOfDay + (int) (elapsedMillis() / realMillisPerMinute);
    }

    /** Поточний симульований час у форматі ГГ:ХХ. */
    public String now() {
        return format(nowMinutes());
    }

    /** Переводить симульовані хвилини в реальні мілісекунди. */
    public long toMillis(int minutes) {
        return minutes * realMillisPerMinute;
    }

    /**
     * Потік "займається справою" вказану кількість симульованих хвилин.
     * Під час сну потік перебуває у стані TIMED_WAITING.
     */
    public void sleepMinutes(int minutes) throws InterruptedException {
        if (minutes < 0) {
            throw new IllegalArgumentException("Тривалість не може бути від'ємною: " + minutes);
        }
        Thread.sleep(toMillis(minutes));
    }

    /**
     * Потік чекає, доки на годиннику не настане вказаний час.
     * Якщо цей час уже минув, метод повертається одразу.
     */
    public void sleepUntil(int minuteOfDay) throws InterruptedException {
        if (!started) {
            throw new IllegalStateException("Годинник ще не запущено — спершу викличте start()");
        }
        long targetMillis = toMillis(minuteOfDay - startMinuteOfDay);
        long delay = targetMillis - elapsedMillis();
        if (delay > 0) {
            Thread.sleep(delay);
        }
    }

    /** Форматує хвилини від півночі як ГГ:ХХ (наприклад, 485 -> "08:05"). */
    public static String format(int minuteOfDay) {
        int normalized = ((minuteOfDay % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY;
        return String.format("%02d:%02d", normalized / 60, normalized % 60);
    }

    /**
     * Розбирає рядок "ГГ:ХХ" у хвилини від півночі.
     *
     * @throws IllegalArgumentException якщо рядок має неправильний формат або час не існує (наприклад, "25:70")
     */
    public static int parse(String text) {
        if (text == null || !text.trim().matches("\\d{1,2}:\\d{2}")) {
            throw new IllegalArgumentException("час «" + text + "» має бути у форматі ГГ:ХХ");
        }
        String[] parts = text.trim().split(":");
        int hours = Integer.parseInt(parts[0]);
        int minutes = Integer.parseInt(parts[1]);
        if (hours > 23 || minutes > 59) {
            throw new IllegalArgumentException("часу «" + text + "» не існує");
        }
        return hours * 60 + minutes;
    }
}
