package com.github.lunatrius.schematica.station;

import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/** The lamp of a station. */
public enum Light implements StringRepresentable {
    OFF, GREEN, YELLOW, RED;

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
