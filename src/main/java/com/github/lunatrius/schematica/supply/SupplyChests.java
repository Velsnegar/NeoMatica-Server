package com.github.lunatrius.schematica.supply;

import com.github.lunatrius.schematica.station.Stations;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Tells players which chests the cables of their own stations reach, and takes them there. */
final class SupplyChests {
    private static final int MIN_TICKS_BETWEEN_REQUESTS = 4;
    private static final Map<ServerPlayer, Integer> LAST_QUERY = new WeakHashMap<>();
    private static final Map<ServerPlayer, Integer> LAST_TELEPORT = new WeakHashMap<>();

    private SupplyChests() {}

    static void query(final ServerPlayer player) {
        if (isAllowed(player) && !isTooSoon(LAST_QUERY, player)) {
            sendStatus(player);
        }
    }

    /** For players who could use /tp as well, and only to their own chests. */
    static void teleport(final ServerPlayer player, final BlockPos pos) {
        if (!isAllowed(player) || isTooSoon(LAST_TELEPORT, player) || !player.hasPermissions(SupplyNetwork.TELEPORT_PERMISSION) || !chests(player).contains(pos)) {
            return;
        }
        final ServerLevel level = player.serverLevel();
        final Vec3 spot = standingSpot(player, level, pos);
        if (spot == null) {
            tell(player, Component.translatable("schematica.message.supplyNoSpace", pos.toShortString()));
            return;
        }
        final Vec3 way = pos.getCenter().subtract(spot.add(0, player.getEyeHeight(), 0));
        player.stopRiding();
        player.teleportTo(level, spot.x, spot.y, spot.z, (float) Math.toDegrees(Math.atan2(-way.x, way.z)),
                (float) Math.toDegrees(-Math.atan2(way.y, way.horizontalDistance())));
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        sendStatus(player);
    }

    /** Beside the chest or on it, with solid ground and room for the player. This also loads the chunk. */
    @Nullable
    private static Vec3 standingSpot(final ServerPlayer player, final ServerLevel level, final BlockPos pos) {
        final List<BlockPos> spots = new ArrayList<>();
        for (final int height : new int[] { 0, -1, 1 }) {
            Direction.Plane.HORIZONTAL.forEach(side -> spots.add(pos.relative(side).above(height)));
            if (height == 0) {
                spots.add(pos.above());
            }
        }
        for (final BlockPos feet : spots) {
            final Vec3 spot = Vec3.atBottomCenterOf(feet);
            final AABB body = player.getDimensions(Pose.STANDING).makeBoundingBox(spot);
            if (!level.getBlockState(feet.below()).getCollisionShape(level, feet.below()).isEmpty() && level.noCollision(player, body)
                    && !level.containsAnyLiquid(body) && level.getWorldBorder().isWithinBounds(feet)) {
                return spot;
            }
        }
        return null;
    }

    private static List<BlockPos> chests(final ServerPlayer player) {
        return Stations.ownedBy(player.serverLevel(), player.getUUID()).stream().flatMap(station -> station.getChests().stream()).distinct().toList();
    }

    private static void sendStatus(final ServerPlayer player) {
        final Map<Item, Integer> items = new HashMap<>();
        // Two stations with one chest only count it twice while they are in conflict anyway.
        Stations.ownedBy(player.serverLevel(), player.getUUID()).forEach(station -> station.countItems()
                .forEach((item, count) -> items.merge(item, count, (a, b) -> (int) Math.min(Integer.MAX_VALUE, (long) a + b))));
        PacketDistributor.sendToPlayer(player, new SupplyNetwork.Status(chests(player), items));
    }

    private static boolean isAllowed(final ServerPlayer player) {
        return player.isAlive() && !player.isSpectator();
    }

    private static boolean isTooSoon(final Map<ServerPlayer, Integer> requests, final ServerPlayer player) {
        final Integer last = requests.get(player);
        if (last != null && player.tickCount >= last && player.tickCount - last < MIN_TICKS_BETWEEN_REQUESTS) {
            return true;
        }
        requests.put(player, player.tickCount);
        return false;
    }

    private static void tell(final ServerPlayer player, final Component message) {
        player.displayClientMessage(message, true);
    }
}
