package coffeeshop;

import java.util.Locale;
import java.util.StringJoiner;

/**
 * Меню кав'ярні: назва напою, скільки хвилин він готується на кавомашині та ціна.
 */
public enum Drink {
    ESPRESSO("Еспресо", 5, 45),
    AMERICANO("Американо", 7, 50),
    CAPPUCCINO("Капучино", 10, 65),
    LATTE("Лате", 12, 70),
    RAF("Раф", 15, 85);

    private final String title;
    private final int brewMinutes;
    private final int priceUah;

    Drink(String title, int brewMinutes, int priceUah) {
        this.title = title;
        this.brewMinutes = brewMinutes;
        this.priceUah = priceUah;
    }

    public String title() {
        return title;
    }

    /** Назва з малої літери — для використання всередині речення ("замовляє лате"). */
    public String lower() {
        return title.toLowerCase(Locale.ROOT);
    }

    public int brewMinutes() {
        return brewMinutes;
    }

    public int priceUah() {
        return priceUah;
    }

    /**
     * Шукає напій у меню за назвою (без урахування регістру).
     *
     * @throws UnknownDrinkException якщо такого напою в меню немає
     */
    public static Drink fromMenu(String name) throws UnknownDrinkException {
        if (name != null) {
            for (Drink drink : values()) {
                if (drink.title.equalsIgnoreCase(name.trim())) {
                    return drink;
                }
            }
        }
        throw new UnknownDrinkException(name);
    }

    /** Меню одним рядком для виводу на екран. */
    public static String menuAsText() {
        StringJoiner joiner = new StringJoiner("; ");
        for (Drink d : values()) {
            joiner.add(d.title + " — " + d.priceUah + " грн (~" + d.brewMinutes + " хв)");
        }
        return joiner.toString();
    }
}
