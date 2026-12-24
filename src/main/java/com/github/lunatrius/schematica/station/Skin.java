package com.github.lunatrius.schematica.station;

import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/** What a station looks like. It works the same with each of them. */
public enum Skin implements StringRepresentable {
    INDUSTRIAL, FUTURISTIC;

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    Skin next() {
        return values()[(ordinal() + 1) % values().length];
    }
}
