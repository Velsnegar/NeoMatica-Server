package com.github.lunatrius.schematica.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.ArrayList;
import java.util.List;

/** Per-world settings that let a server restrict its players. */
public final class ServerConfig {
    private static final String LANG = "schematica.config.";
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue PRINTER_ENABLED = BUILDER
            .comment("Allow players to use the printer.")
            .translation(LANG + "printerEnabled").define("printerEnabled", true);
    public static final ModConfigSpec.BooleanValue SAVE_ENABLED = BUILDER
            .comment("Allow players to save schematics.")
            .translation(LANG + "saveEnabled").define("saveEnabled", true);
    public static final ModConfigSpec.BooleanValue LOAD_ENABLED = BUILDER
            .comment("Allow players to load schematics.")
            .translation(LANG + "loadEnabled").define("loadEnabled", true);
    public static final ModConfigSpec.IntValue HEAT_PER_BLOCK = BUILDER
            .comment("Heat used for each printed block, in ticks of a furnace. Coal burns for 1600 and a lava bucket for 20000.")
            .translation(LANG + "heatPerBlock").defineInRange("heatPerBlock", 20, 0, 20000);
    public static final ModConfigSpec.IntValue STRESS_PER_RPM = BUILDER
            .comment("With Create: the stress of a rotation hitch for each RPM without an upgrade. The upgrades raise it to 1.5, 2, 3, 4 and 6 times as much.")
            .translation(LANG + "stressPerRpm").defineInRange("stressPerRpm", 4, 0, 10000);
    public static final ModConfigSpec.IntValue PRINT_RANGE = BUILDER
            .comment("How far from the station it may build, in blocks.")
            .translation(LANG + "printRange").defineInRange("printRange", 512, 16, 10000);
    public static final ModConfigSpec.IntValue MAX_VOLUME = BUILDER
            .comment("The largest schematic a station accepts, as width x height x length.")
            .translation(LANG + "maxVolume").defineInRange("maxVolume", 16_000_000, 1000, 100_000_000);
    public static final ModConfigSpec.BooleanValue KEEP_LOADED = BUILDER
            .comment("While it prints, a station keeps the chunks it needs loaded, even when no player is near.")
            .translation(LANG + "keepLoaded").define("keepLoaded", true);
    public static final ModConfigSpec.IntValue MAX_CABLES = BUILDER
            .comment("How many cables one station can use.")
            .translation(LANG + "maxCables").defineInRange("maxCables", 1024, 16, 8192);
    /** Blocks per second without an upgrade and with each of the five. */
    private static final List<ModConfigSpec.IntValue> SPEEDS;

    static {
        BUILDER.comment("Blocks per second.").translation(LANG + "category.speed").push("speed");
        final int[] defaults = { 2, 4, 8, 16, 32, 64 };
        final List<ModConfigSpec.IntValue> speeds = new ArrayList<>();
        for (int level = 0; level < defaults.length; level++) {
            speeds.add(BUILDER.comment(level == 0 ? "Without an upgrade." : "With speed upgrade " + level + ".")
                    .translation(LANG + "speed" + level).defineInRange("speed" + level, defaults[level], 1, 1000));
        }
        SPEEDS = List.copyOf(speeds);
        BUILDER.pop();
    }

    public static final ModConfigSpec SPEC = BUILDER.build();

    /** Faster stations burn more for each block, not only more blocks in the same time. */
    private static final double[] HEAT_FACTORS = { 1, 1.2, 1.5, 2, 2.5, 3 };

    private static final float[] STRESS_FACTORS = { 1, 1.5F, 2, 3, 4, 6 };
    /** Without an upgrade and with each of them. */
    public static final int LEVELS = STRESS_FACTORS.length;

    /** What a hitch asks of the network of Create for each RPM. */
    public static float stress(final int level) {
        return (SPEC.isLoaded() ? STRESS_PER_RPM.get() : STRESS_PER_RPM.getDefault()) * STRESS_FACTORS[level];
    }

    /** @param level of the upgrade, or 0 */
    public static int heatPerBlock(final int level) {
        return (int) Math.ceil(HEAT_PER_BLOCK.get() * HEAT_FACTORS[level]);
    }

    /** @param level of the upgrade, or 0 */
    public static int blocksPerSecond(final int level) {
        return SPEEDS.get(level).get();
    }

    private ServerConfig() {}
}
