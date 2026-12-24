package com.github.lunatrius.schematica.station;

import net.minecraft.core.BlockPos;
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
    private static final Map<ServerLevel, Map<BlockPos, StationBlockEntity>> LOADED = new WeakHashMap<>();
    /** Changes whenever a cable or something beside one does. */
    private static int networkVersion;

    private Stations() {}

    static void networkChanged(final Level level) {
        if (!level.isClientSide) {
            networkVersion++;
        }
    }

    static int getNetworkVersion() {
        return networkVersion;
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
