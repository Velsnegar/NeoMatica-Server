package com.github.lunatrius.schematica;

import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.atomic.LongAccumulator;
import java.util.concurrent.atomic.LongAdder;

/** Counts and times what is expensive, for measurements only. Start the game with -Dneomatica.perf=true to switch it on. */
public enum Perf {
    PREPARE, DRAW_SOLID, DRAW_TRANSLUCENT, MESH, MESH_UPLOAD, OVERLAY, FRAMES, WORLD_CHANGE, PASTE, STATION, SCAN, EXTRACT, COUNT_ITEMS, PLACE;

    /** A constant for the compiler, so that it costs nothing when it is off. */
    public static final boolean ON = Boolean.getBoolean("neomatica.perf");
    private static final int STEPS_PER_DOUBLING = 8;

    private final LongAdder count = new LongAdder();
    private final LongAdder nanos = new LongAdder();
    private final LongAccumulator max = new LongAccumulator(Math::max, 0);
    private final AtomicLongArray histogram = new AtomicLongArray(64 * STEPS_PER_DOUBLING);

    public static long begin() {
        return ON ? System.nanoTime() : 0;
    }

    public void end(final long begin) {
        if (ON) {
            add(System.nanoTime() - begin);
        }
    }

    private void add(final long time) {
        this.count.increment();
        this.nanos.add(time);
        this.max.accumulate(time);
        this.histogram.incrementAndGet(Math.clamp((int) (Math.log(Math.max(1, time)) / Math.log(2) * STEPS_PER_DOUBLING), 0, this.histogram.length() - 1));
    }

    public long totalNanos() {
        return this.nanos.sum();
    }

    public long count() {
        return this.count.sum();
    }

    /** @param part 0.95 for the time that 95% stay below, to within a tenth */
    public double percentileMicros(final double part) {
        long left = (long) Math.ceil(this.count.sum() * part);
        for (int i = 0; i < this.histogram.length(); i++) {
            left -= this.histogram.get(i);
            if (left <= 0) {
                return Math.pow(2, (i + 1) / (double) STEPS_PER_DOUBLING) / 1000;
            }
        }
        return 0;
    }

    public static void reset() {
        for (final Perf perf : values()) {
            perf.count.reset();
            perf.nanos.reset();
            perf.max.reset();
            for (int i = 0; i < perf.histogram.length(); i++) {
                perf.histogram.set(i, 0);
            }
        }
    }

    /** One entry for each thing that happened: how often, the sum, the mean, 95% and the longest. */
    public static String report() {
        final StringBuilder text = new StringBuilder();
        for (final Perf perf : values()) {
            final long count = perf.count.sum();
            if (count > 0) {
                text.append(String.format(java.util.Locale.ROOT, "%s n=%d sum=%.1fms avg=%.1fus p95=%.1fus max=%.2fms; ", perf, count,
                        perf.nanos.sum() / 1e6, perf.nanos.sum() / 1e3 / count, perf.percentileMicros(0.95), perf.max.get() / 1e6));
            }
        }
        return text.toString();
    }
}
