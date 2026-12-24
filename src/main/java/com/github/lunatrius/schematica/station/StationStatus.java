package com.github.lunatrius.schematica.station;

import net.minecraft.network.chat.Component;

import java.util.Locale;

/** What a station is doing, or why it does not. */
public enum StationStatus {
    IDLE(Light.OFF),
    LOADING(Light.OFF),
    PRINTING(Light.GREEN),
    /** Takes away what is where the schematic has air. */
    CLEARING(Light.GREEN),
    PAUSED(Light.YELLOW),
    NO_FUEL(Light.YELLOW),
    NO_MATERIAL(Light.YELLOW),
    OBSTRUCTED(Light.YELLOW),
    ENTITY(Light.YELLOW),
    PROTECTED(Light.YELLOW),
    NOT_LOADED(Light.YELLOW),
    DISABLED(Light.YELLOW),
    NO_CABLE(Light.RED),
    NO_CHEST(Light.RED),
    CONFLICT(Light.RED),
    TOO_LARGE(Light.RED);

    public final Light light;

    StationStatus(final Light light) {
        this.light = light;
    }

    /** Waits for one certain block, which the player can leave out. */
    public boolean concernsBlock() {
        return this == NO_MATERIAL || this == OBSTRUCTED || this == ENTITY || this == PROTECTED;
    }

    public String key() {
        return "schematica.station.status." + name().toLowerCase(Locale.ROOT);
    }

    public Component title() {
        return Component.translatable(key());
    }
}
