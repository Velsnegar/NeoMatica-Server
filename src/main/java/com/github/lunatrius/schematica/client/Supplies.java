package com.github.lunatrius.schematica.client;

import com.github.lunatrius.schematica.supply.SupplyNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Map;

/** What the client knows about its supply chests. */
public final class Supplies {
    private static List<BlockPos> chests = List.of();
    private static Map<Item, Integer> items = Map.of();

    private Supplies() {}

    static void register() {
        SupplyNetwork.statusHandler = status -> {
            chests = status.chests();
            items = status.items();
        };
    }

    /** The server needs the mod too. */
    public static boolean isAvailable() {
        final ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection != null && connection.hasChannel(SupplyNetwork.Query.TYPE);
    }

    public static List<BlockPos> getChests() {
        return chests;
    }

    public static int count(final Item item) {
        return items.getOrDefault(item, 0);
    }

    /** The server decides again. An older version of the mod there does not know this request. */
    public static boolean canTeleport() {
        final Minecraft minecraft = Minecraft.getInstance();
        return minecraft.player != null && minecraft.player.hasPermissions(SupplyNetwork.TELEPORT_PERMISSION)
                && minecraft.getConnection() != null && minecraft.getConnection().hasChannel(SupplyNetwork.Teleport.TYPE);
    }

    public static void teleport(final BlockPos pos) {
        if (canTeleport()) {
            PacketDistributor.sendToServer(new SupplyNetwork.Teleport(pos));
        }
    }

    public static void query() {
        if (isAvailable()) {
            PacketDistributor.sendToServer(new SupplyNetwork.Query());
        }
    }

    static void clear() {
        chests = List.of();
        items = Map.of();
    }
}
