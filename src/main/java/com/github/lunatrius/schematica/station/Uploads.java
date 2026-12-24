package com.github.lunatrius.schematica.station;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.config.ServerConfig;
import net.minecraft.ChatFormatting;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;

/** Schematics on their way from a player to a station. Each player can only send one at a time. */
final class Uploads {
    private static final int MAX_BYTES = 32 << 20;
    private static final Map<ServerPlayer, Upload> RUNNING = new WeakHashMap<>();
    /** Players whose last schematic is still being prepared. */
    private static final Set<UUID> PREPARING = new HashSet<>();

    private record Upload(ServerLevel level, BlockPos station, StationNetwork.UploadStart start, boolean operator, ByteArrayOutputStream bytes) {}

    private Uploads() {}

    static void start(final ServerPlayer player, final StationNetwork.UploadStart start) {
        RUNNING.remove(player);
        if (!(player.containerMenu instanceof StationMenu menu) || menu.containerId != start.containerId() || !menu.stillValid(player)
                || menu.getStation() == null || player.isSpectator()) {
            return;
        }
        if (!ServerConfig.PRINTER_ENABLED.get()) {
            refuse(player, Component.translatable("schematica.message.printerDisabled"));
        } else if (!player.mayBuild()) {
            refuse(player, Component.translatable("schematica.station.notallowed"));
        } else if (PREPARING.contains(player.getUUID())) {
            refuse(player, Component.translatable("schematica.station.wait"));
        } else if (menu.getStation().hasJob()) {
            refuse(player, Component.translatable("schematica.station.busy"));
        } else if (start.bytes() <= 0 || start.bytes() > MAX_BYTES) {
            refuse(player, Component.translatable("schematica.station.toobig"));
        } else {
            RUNNING.put(player, new Upload(player.serverLevel(), menu.pos, start, player.canUseGameMasterBlocks(), new ByteArrayOutputStream()));
        }
    }

    static void add(final ServerPlayer player, final byte[] bytes) {
        final Upload upload = RUNNING.get(player);
        if (upload == null) {
            return;
        }
        upload.bytes.writeBytes(bytes);
        if (upload.bytes.size() < upload.start.bytes()) {
            return;
        }
        RUNNING.remove(player);
        if (upload.bytes.size() > upload.start.bytes()) {
            return;
        }
        final byte[] all = upload.bytes.toByteArray();
        final UUID id = UUID.randomUUID();
        final int maxVolume = ServerConfig.MAX_VOLUME.get();
        PREPARING.add(player.getUUID());
        CompletableFuture.supplyAsync(() -> {
            try {
                final PrintData data = PrintData.decode(all, maxVolume);
                final int[] order = PrintOrder.compute(data, upload.start.origin());
                PrintJob.write(player.server, id, all);
                return new PrintJob.Loaded(data, order);
            } catch (final IOException e) {
                throw new UncheckedIOException(e);
            }
        }, PrintJob.PREPARER).whenCompleteAsync((loaded, error) -> {
            PREPARING.remove(player.getUUID());
            final PrintJob job = new PrintJob(id, upload.start.name(), upload.start.origin(), player.getUUID(), player.getGameProfile().getName(), upload.operator);
            if (error != null) {
                Schematica.LOGGER.warn("Refused a schematic from {}", player.getGameProfile().getName(), error);
                refuse(player, Component.translatable("schematica.station.toobig"));
                return;
            }
            final Component problem = begin(upload, job, loaded);
            if (problem != null) {
                job.deleteFile(player.server);
                refuse(player, problem);
            }
        }, player.server);
    }

    private static Component begin(final Upload upload, final PrintJob job, final PrintJob.Loaded loaded) {
        if (!upload.level.isLoaded(upload.station) || !(upload.level.getBlockEntity(upload.station) instanceof StationBlockEntity station)) {
            return Component.translatable("schematica.station.gone");
        }
        if (station.hasJob()) {
            return Component.translatable("schematica.station.busy");
        }
        if (loaded.order().length == 0) {
            return Component.translatable("schematica.station.empty");
        }
        final BlockPos origin = job.origin;
        final BoundingBox box = BoundingBox.fromCorners(origin, origin.offset(loaded.data().getWidth() - 1, loaded.data().getHeight() - 1, loaded.data().getLength() - 1));
        final int range = ServerConfig.PRINT_RANGE.get();
        final BlockPos at = upload.station;
        final long x = Math.max(0, Math.max((long) box.minX() - at.getX(), (long) at.getX() - box.maxX()));
        final long z = Math.max(0, Math.max((long) box.minZ() - at.getZ(), (long) at.getZ() - box.maxZ()));
        if (x * x + z * z > (long) range * range) {
            return Component.translatable("schematica.station.toofar", range);
        }
        job.data = loaded.data();
        job.order = loaded.order();
        station.start(job);
        return null;
    }

    private static void refuse(final ServerPlayer player, final Component message) {
        player.displayClientMessage(message.copy().withStyle(ChatFormatting.RED), false);
    }
}
