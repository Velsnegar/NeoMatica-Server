package com.github.lunatrius.schematica.client;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.config.ServerConfig;
import com.github.lunatrius.schematica.schematic.Schematic;
import com.github.lunatrius.schematica.schematic.SchematicWriter;
import com.github.lunatrius.schematica.schematic.WorldCapture;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

public final class SchematicSaver {
    /** Mostly air is fine; {@link SchematicWriter#MAX_BLOCKS} limits the rest. */
    private static final long MAX_VOLUME = 32_000_000;

    private SchematicSaver() {}

    public static boolean isSaveAllowed() {
        return !ServerConfig.SPEC.isLoaded() || ServerConfig.SAVE_ENABLED.get();
    }

    public static void save(final BoundingBox box, final Path path) {
        final Minecraft minecraft = Minecraft.getInstance();
        final String name = path.getFileName().toString();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        if (!isSaveAllowed()) {
            fail(Component.translatable("schematica.message.saveDisabled"));
            return;
        }
        if ((long) box.getXSpan() * box.getYSpan() * box.getZSpan() > MAX_VOLUME) {
            fail(Component.translatable("schematica.message.saveTooLarge"));
            return;
        }
        for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
            for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
                if (!Chunks.isLoaded(minecraft.level, x, z)) {
                    fail(Component.translatable("schematica.message.saveUnloaded"));
                    return;
                }
            }
        }

        final String author = minecraft.player.getGameProfile().getName();
        // In singleplayer the server side also knows what is inside chests; a remote server never tells the client.
        final IntegratedServer server = minecraft.getSingleplayerServer();
        final Level serverLevel = server == null ? null : server.getLevel(minecraft.level.dimension());
        final CompletableFuture<WorldCapture.Snapshot> captured = serverLevel != null
                ? server.submit(() -> WorldCapture.copy(serverLevel, box, author))
                : CompletableFuture.completedFuture(WorldCapture.copy(minecraft.level, box, author));
        captured.thenApplyAsync(snapshot -> {
            final Schematic schematic = snapshot.toSchematic();
            final int blocks = schematic.countBlocks();
            if (blocks <= SchematicWriter.MAX_BLOCKS) {
                try {
                    SchematicWriter.write(schematic, path);
                } catch (final IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
            return blocks;
        }, Util.ioPool()).whenCompleteAsync((blocks, error) -> {
            if (error != null) {
                Schematica.LOGGER.error("Failed to save schematic {}", path, error);
                fail(Component.translatable("schematica.command.save.saveFailed", name));
            } else if (blocks > SchematicWriter.MAX_BLOCKS) {
                fail(Component.translatable("schematica.message.saveTooLarge"));
            } else {
                Schematica.LOGGER.info("Saved {} ({} blocks)", name, blocks);
                ClientSchematic.tell(Component.translatable("schematica.message.saved", name,
                        box.getXSpan(), box.getYSpan(), box.getZSpan(), blocks));
            }
        }, minecraft);
    }

    private static void fail(final MutableComponent message) {
        ClientSchematic.tell(message.withStyle(ChatFormatting.RED));
    }
}
