package com.github.lunatrius.schematica.station;

import net.minecraft.util.StringRepresentable;

/** What a cable does on one of its sides. The first two names are those of a plain connection, as older worlds have them. */
public enum CableEnd implements StringRepresentable {
    NONE("false"),
    CABLE("true"),
    /** With a flange, where it meets a chest, a furnace or a station. */
    FLANGE("end");

    private final String name;

    CableEnd(final String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return this.name;
    }
}
