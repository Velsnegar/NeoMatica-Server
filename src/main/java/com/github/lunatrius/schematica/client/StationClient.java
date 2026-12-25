package com.github.lunatrius.schematica.client;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.schematic.PrintRules;
import com.github.lunatrius.schematica.schematic.Schematic;
import com.github.lunatrius.schematica.station.PrintData;
import com.github.lunatrius.schematica.station.StationNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/** Sends schematics to stations and keeps what the station whose menu is open says about itself. */
public final class StationClient {
    /** About 2 MB per second, so that a large schematic does not block everything else. */
    private static final int PARTS_PER_TICK = 4;

    @Nullable
    private static StationNetwork.Status status;
    private static StationNetwork.Materials materials = new StationNetwork.Materials(-1, List.of());
    @Nullable
    private static byte[] sending;
    private static int sent;
    private static boolean preparing;

    private StationClient() {}

    static void register() {
        StationNetwork.statusHandler = next -> status = next;
        StationNetwork.materialsHandler = next -> materials = next;
    }

    /** Null until the server has told it. */
    @Nullable
    public static List<StationNetwork.Material> getMaterials(final int containerId) {
        return materials.containerId() == containerId ? materials.list() : null;
    }

    @Nullable
    public static StationNetwork.Status getStatus(final int containerId) {
        return status != null && status.containerId() == containerId ? status : null;
    }

    public static boolean isSending() {
        return preparing || sending != null;
    }

    /** From 0 to 1. */
    public static float getProgress() {
        return sending == null ? 0 : (float) sent / sending.length;
    }

    /** Sends what the hologram shows, as it stands there, to the station of the open menu. */
    public static void print(final int containerId) {
        final Placement placement = ClientSchematic.get();
        if (placement == null || isSending()) {
            return;
        }
        if (placement.isChanging()) {
            ClientSchematic.tell(Component.translatable("schematica.message.changing").withStyle(ChatFormatting.YELLOW));
            return;
        }
        if (!placement.isHere()) {
            ClientSchematic.tell(Component.translatable("schematica.message.otherDimension").withStyle(ChatFormatting.YELLOW));
            return;
        }
        final Schematic schematic = placement.getSchematic();
        final BlockPos origin = placement.getOrigin();
        final LayerMode layerMode = placement.getLayerMode();
        final int layer = placement.getLayer();
        final Set<Item> ignored = placement.getMaterials().getItems().stream()
                .filter(item -> placement.getMaterials().has(Materials.Mark.IGNORED, item)).collect(Collectors.toSet());
        preparing = true;
        CompletableFuture.supplyAsync(() -> {
            try {
                return PrintData.encode(schematic, (pos, state) -> layerMode.shows(pos.getY(), layer)
                        && PrintRules.cost(state).keySet().stream().noneMatch(ignored::contains));
            } catch (final IOException e) {
                throw new UncheckedIOException(e);
            }
        }, Util.ioPool()).whenCompleteAsync((bytes, error) -> {
            if (!preparing) {
                return; // left the world
            }
            preparing = false;
            if (error != null) {
                Schematica.LOGGER.error("Cannot send the schematic", error);
                ClientSchematic.tell(Component.translatable("schematica.message.printFailed").withStyle(ChatFormatting.RED));
                return;
            }
            sending = bytes;
            sent = 0;
            PacketDistributor.sendToServer(new StationNetwork.UploadStart(containerId, origin, placement.getName(), bytes.length));
        }, Minecraft.getInstance());
    }

    static void onTick() {
        for (int i = 0; i < PARTS_PER_TICK && sending != null; i++) {
            final int end = Math.min(sending.length, sent + StationNetwork.PART_SIZE);
            PacketDistributor.sendToServer(new StationNetwork.UploadPart(Arrays.copyOfRange(sending, sent, end)));
            sent = end;
            if (sent == sending.length) {
                sending = null;
            }
        }
    }

    static void clear() {
        status = null;
        materials = new StationNetwork.Materials(-1, List.of());
        sending = null;
        preparing = false;
    }
}
