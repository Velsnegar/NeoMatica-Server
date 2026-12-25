package com.github.lunatrius.schematica.station;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** All stations in loaded chunks. Only used on the server thread. */
public final class Stations {
    /** For all stations together, so that many of them do not slow down the server more than one. */
    private static final long NANOS_PER_TICK = 8_000_000;
    /** So much each one gets even when the others were slow. */
    private static final long AT_LEAST_NANOS = 50_000;
    private static final Map<ServerLevel, Map<BlockPos, StationBlockEntity>> LOADED = new WeakHashMap<>();

    private static int tick = -1;
    private static long nanosLeft;
    /** How many stations worked in the last tick and did not have their turn in this one yet. */
    private static int waiting;
    private static int worked;

    private Stations() {}

    /** A cable, or something beside one, appeared, disappeared or changed. */
    static void networkChanged(final Level level, final BlockPos pos) {
        if (level instanceof ServerLevel serverLevel) {
            LOADED.getOrDefault(serverLevel, Map.of()).values().forEach(station -> station.onNetworkChanged(pos));
        }
    }

    /** The turn of a station that has something to do. Returns when it has to stop. */
    static long beginTurn(final MinecraftServer server) {
        if (tick != server.getTickCount()) {
            tick = server.getTickCount();
            nanosLeft = NANOS_PER_TICK;
            waiting = worked;
            worked = 0;
        }
        worked++;
        return System.nanoTime() + Math.max(AT_LEAST_NANOS, nanosLeft / Math.max(1, waiting));
    }

    static void endTurn(final long nanos) {
        nanosLeft -= nanos;
        waiting--;
    }

    static void add(final ServerLevel level, final StationBlockEntity station) {
        LOADED.computeIfAbsent(level, key -> new HashMap<>()).put(station.getBlockPos(), station);
    }

    static void remove(final ServerLevel level, final StationBlockEntity station) {
        final Map<BlockPos, StationBlockEntity> stations = LOADED.get(level);
        if (stations != null) {
            stations.remove(station.getBlockPos(), station);
        }
    }

    public static List<StationBlockEntity> ownedBy(final ServerLevel level, final UUID player) {
        final List<StationBlockEntity> result = new ArrayList<>(LOADED.getOrDefault(level, Map.of()).values());
        result.removeIf(station -> !player.equals(station.getOwner()));
        return result;
    }
}
