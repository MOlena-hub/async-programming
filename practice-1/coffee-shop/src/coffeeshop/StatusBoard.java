package coffeeshop;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Табло стану: показує, чим зайнятий кожен учасник і в якому стані (Thread.State) перебуває його потік.
 * <p>
 * Стан потоку читається методом {@link Thread#getState()}. Табло також запам'ятовує,
 * які стани траплялися за день, щоб у підсумках показати, що всі стани потоків були задіяні.
 */
public final class StatusBoard {

    private static final int NAME_WIDTH = 20;
    private static final int ACTIVITY_WIDTH = 44;

    /** Запис табло: потік + учасник, який у ньому працює. */
    private static final class Entry {
        final Thread thread;
        final ShopActor actor;
        /** Тимчасові потоки (кавомашина) після завершення ховаємо, щоб не захаращувати табло. */
        final boolean temporary;

        Entry(Thread thread, ShopActor actor, boolean temporary) {
            this.thread = thread;
            this.actor = actor;
            this.temporary = temporary;
        }
    }

    private final Journal journal;
    private final SimulationClock clock;
    /** CopyOnWriteArrayList: потоки кавомашини додаються під час роботи, а табло читає список паралельно. */
    private final List<Entry> entries = new CopyOnWriteArrayList<>();
    private final Set<Thread.State> observedStates = EnumSet.noneOf(Thread.State.class); // захищено this

    public StatusBoard(Journal journal, SimulationClock clock) {
        this.journal = journal;
        this.clock = clock;
    }

    /** Зареєструвати постійного учасника (бариста, клієнт). */
    public void register(Thread thread, ShopActor actor) {
        entries.add(new Entry(thread, actor, false));
    }

    /** Зареєструвати тимчасовий потік (приготування одного напою на кавомашині). */
    public void registerTemporary(Thread thread, ShopActor actor) {
        entries.add(new Entry(thread, actor, true));
    }

    /** Надрукувати табло з поточним станом усіх потоків. */
    public void print(String title) {
        List<String> lines = new ArrayList<>();
        String separator = "+" + "-".repeat(NAME_WIDTH + 2) + "+" + "-".repeat(ACTIVITY_WIDTH + 2) + "+" + "-".repeat(48);
        lines.add("");
        lines.add("=== ТАБЛО СТАНУ о " + clock.now() + " — " + title + " ===");
        lines.add(separator);
        lines.add(row("Учасник", "Чим зайнятий зараз", "Стан потоку (що це означає)"));
        lines.add(separator);

        // Перший рядок — сам головний потік програми, який зараз друкує табло (тому він RUNNABLE).
        lines.add(stateRow("Розклад дня (main)", "оновлює це табло", Thread.currentThread().getState()));

        int hiddenFinished = 0;
        for (Entry e : entries) {
            Thread.State state = e.thread.getState();
            if (e.temporary && state == Thread.State.TERMINATED) {
                hiddenFinished++;
                continue;
            }
            lines.add(stateRow(e.actor.getName(), e.actor.getActivity(), state));
        }
        lines.add(separator);
        if (hiddenFinished > 0) {
            lines.add("  Потоків кавомашини, що вже приготували свій напій і завершились: " + hiddenFinished);
        }
        lines.add("");
        journal.block(lines);
    }

    /** Які стани потоків траплялися на табло за весь день. */
    public synchronized Set<Thread.State> observedStates() {
        return EnumSet.copyOf(observedStates);
    }

    private String stateRow(String who, String activity, Thread.State state) {
        synchronized (this) {
            observedStates.add(state);
        }
        return row(who, activity, state + " (" + meaning(state) + ")");
    }

    private static String row(String who, String activity, String state) {
        return String.format("| %-" + NAME_WIDTH + "s | %-" + ACTIVITY_WIDTH + "s | %s",
                fit(who, NAME_WIDTH), fit(activity, ACTIVITY_WIDTH), state);
    }

    /** Обрізає надто довгий текст, щоб таблиця не "роз'їжджалася". */
    private static String fit(String text, int width) {
        if (text == null) {
            return "";
        }
        return text.length() <= width ? text : text.substring(0, width - 1) + "…";
    }

    /** Коротке пояснення стану потоку для людини, яка не програмує. */
    public static String meaning(Thread.State state) {
        switch (state) {
            case NEW:           return "створений, ще не запущений";
            case RUNNABLE:      return "виконується просто зараз";
            case BLOCKED:       return "чекає, поки звільниться зайнятий ресурс";
            case WAITING:       return "чекає сигналу від іншого потоку";
            case TIMED_WAITING: return "зайнятий справою або чекає певний час";
            case TERMINATED:    return "завершив роботу";
            default:            return "невідомий стан";
        }
    }

    /** Розгорнута легенда для початку програми: як читати табло. */
    public static List<String> legend() {
        List<String> lines = new ArrayList<>();
        lines.add("Як читати табло стану (кожен учасник — окремий потік програми):");
        lines.add("  NEW           — потік створено, але ще не запущено: учасник ще не почав діяти;");
        lines.add("  RUNNABLE      — потік виконується: учасник щось робить прямо зараз;");
        lines.add("  BLOCKED       — потік чекає ресурс, зайнятий іншим потоком: клієнт стоїть біля зайнятого терміналу;");
        lines.add("  WAITING       — потік чекає сигналу без обмеження часу: бариста чекає, поки звільниться кавомашина;");
        lines.add("  TIMED_WAITING — потік зайнятий справою певний час або чекає з обмеженням: варить каву, йде до кав'ярні;");
        lines.add("  TERMINATED    — потік завершив роботу: учасник пішов.");
        return lines;
    }
}
