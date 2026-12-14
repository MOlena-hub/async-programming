package common;

import java.util.Arrays;
import java.util.Locale;

/** Статистика кількох замірів часу (у наносекундах) і форматування в мілісекунди. */
public final class TimeStats {

    private final long[] samples;

    public TimeStats(long[] samplesNanos) {
        if (samplesNanos.length == 0) {
            throw new IllegalArgumentException("Немає жодного заміру");
        }
        this.samples = samplesNanos.clone();
        Arrays.sort(this.samples);
    }

    public long min() {
        return samples[0];
    }

    public long max() {
        return samples[samples.length - 1];
    }

    public long median() {
        int n = samples.length;
        return n % 2 == 1 ? samples[n / 2] : (samples[n / 2 - 1] + samples[n / 2]) / 2;
    }

    public double average() {
        return Arrays.stream(samples).average().orElse(0);
    }

    /** Наносекунди → рядок у мілісекундах, напр. "12.345 мс". */
    public static String ms(double nanos) {
        return String.format(Locale.ROOT, "%.3f мс", nanos / 1_000_000.0);
    }
}
