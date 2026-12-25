package com.github.lunatrius.schematica.client.printer;

import com.github.lunatrius.schematica.Perf;
import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.client.LayerMode;
import com.github.lunatrius.schematica.client.Materials;
import com.github.lunatrius.schematica.client.Placement;
import com.github.lunatrius.schematica.config.ClientConfig;
import com.github.lunatrius.schematica.schematic.BlockComparison;
import com.github.lunatrius.schematica.schematic.CommandRemover;
import com.github.lunatrius.schematica.schematic.PrintRules;
import com.github.lunatrius.schematica.schematic.ReplaceMode;
import com.github.lunatrius.schematica.schematic.Schematic;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * Builds everything without items. Only for the player's own world, where the game itself runs the server. Small
 * schematics appear at once; the work for large ones is spread over many ticks, chunk by chunk.
 */
public final class CreativePaste {
    private static final List<String> ROTATION_TAGS = List.of("Speed", "NeedsSpeedUpdate", "Source", "Network");
    private static final long NANOS_PER_TICK = 40_000_000;
    /** The light is computed on another thread. Do not get too far ahead of it, or its queue fills the memory. */
    private static final int MAX_CHUNKS_WAITING_FOR_LIGHT = 16;

    @Nullable
    private static volatile CreativePaste running;

    private final IntegratedServer server;
    private final ServerLevel level;
    private final Schematic schematic;
    private final BlockPos origin;
    private final LayerMode layerMode;
    private final int layer;
    private final ReplaceMode mode;
    private final boolean protect;
    private final Set<Item> ignored;
    private final Map<BlockState, Boolean> skipped = new IdentityHashMap<>();
    private final Deque<CompletableFuture<?>> light = new ArrayDeque<>();

    private final int minChunkX;
    private final int minChunkZ;
    private final int chunksX;
    private final int chunks;
    /** Also read by the client, for the progress. */
    private volatile int chunk;
    private int y;
    private int ticks;
    private boolean froze;
    private int placed;
    private int blocked;
    private final boolean keepCommands = ClientConfig.PASTE_COMMANDS.get();
    private int commandsRemoved;

    private CreativePaste(final IntegratedServer server, final ServerLevel level, final Placement placement) {
        this.server = server;
        this.level = level;
        // Copied, because the server runs on another thread.
        this.schematic = placement.getSchematic();
        this.origin = placement.getOrigin();
        this.layerMode = placement.getLayerMode();
        this.layer = placement.getLayer();
        this.mode = ClientConfig.REPLACE_MODE.get();
        this.protect = ClientConfig.PROTECT_BLOCK_ENTITIES.get();
        this.ignored = placement.getMaterials().getItems().stream()
                .filter(item -> placement.getMaterials().has(Materials.Mark.IGNORED, item)).collect(Collectors.toSet());
        this.minChunkX = SectionPos.blockToSectionCoord(this.origin.getX());
        this.minChunkZ = SectionPos.blockToSectionCoord(this.origin.getZ());
        this.chunksX = SectionPos.blockToSectionCoord(this.origin.getX() + this.schematic.getWidth() - 1) - this.minChunkX + 1;
        this.chunks = this.chunksX * (SectionPos.blockToSectionCoord(this.origin.getZ() + this.schematic.getLength() - 1) - this.minChunkZ + 1);
    }

    public static boolean isPossible() {
        final Minecraft minecraft = Minecraft.getInstance();
        return minecraft.getSingleplayerServer() != null && minecraft.player != null && minecraft.player.getAbilities().instabuild;
    }

    public static boolean isRunning() {
        return running != null;
    }

    /** From 0 to 1. */
    public static float getProgress() {
        final CreativePaste paste = running;
        return paste == null ? 0 : (float) paste.chunk / paste.chunks;
    }

    public static void start(final Placement placement) {
        final Minecraft minecraft = Minecraft.getInstance();
        final IntegratedServer server = minecraft.getSingleplayerServer();
        running = new CreativePaste(server, server.getLevel(minecraft.level.dimension()), placement);
    }

    /** What was placed so far stays. */
    public static void cancel() {
        final CreativePaste paste = running;
        if (paste != null) {
            paste.server.execute(() -> {
                if (running == paste) {
                    paste.end();
                    tell(paste.result(), false);
                }
            });
        }
    }

    public static void onServerTick(final ServerTickEvent.Post event) {
        final CreativePaste paste = running;
        if (paste == null || paste.server != event.getServer()) {
            return;
        }
        try {
            final long begin = Perf.begin();
            final boolean done = paste.work();
            Perf.PASTE.end(begin);
            if (done) {
                paste.addEntities();
                paste.end();
                tell(paste.result(), false);
            } else if (!paste.froze && !paste.server.tickRateManager().isFrozen()) {
                // Otherwise water and sand would move through the unfinished part.
                paste.froze = true;
                paste.server.tickRateManager().setFrozen(true);
            }
            if (running == paste && ++paste.ticks % 10 == 0) {
                tell(Component.translatable("schematica.message.printProgress", paste.chunk * 100 / paste.chunks).withStyle(ChatFormatting.AQUA), true);
            }
        } catch (final RuntimeException e) {
            Schematica.LOGGER.error("Printing failed", e);
            paste.end();
            tell(Component.translatable("schematica.message.printFailed"), false);
        }
    }

    public static void onServerStopping(final ServerStoppingEvent event) {
        final CreativePaste paste = running;
        if (paste != null && paste.server == event.getServer()) {
            paste.end();
        }
    }

    private void end() {
        running = null;
        if (this.froze) {
            this.server.tickRateManager().setFrozen(false);
        }
    }

    private Component result() {
        final MutableComponent result = Component.translatable("schematica.message.printPasted", this.placed, this.blocked);
        if (this.commandsRemoved > 0) {
            result.append(" ").append(Component.translatable("schematica.message.commandsRemoved", this.commandsRemoved).withStyle(ChatFormatting.YELLOW));
        }
        return result;
    }

    private static void tell(final Component message, final boolean actionBar) {
        final Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.player != null) {
                minecraft.player.displayClientMessage(message, actionBar);
            }
        });
    }

    /** Returns true when all chunks are done. */
    private boolean work() {
        final long deadline = System.nanoTime() + NANOS_PER_TICK;
        while (this.chunk < this.chunks) {
            this.light.removeIf(CompletableFuture::isDone);
            if (this.light.size() >= MAX_CHUNKS_WAITING_FOR_LIGHT) {
                return false;
            }
            final int chunkX = this.minChunkX + this.chunk % this.chunksX;
            final int chunkZ = this.minChunkZ + this.chunk / this.chunksX;
            for (; this.y < this.schematic.getHeight(); this.y++) {
                if (System.nanoTime() > deadline) {
                    return false;
                }
                pasteLayer(chunkX, chunkZ);
            }
            this.light.add(this.level.getChunkSource().getLightEngine().waitForPendingTasks(chunkX, chunkZ));
            this.y = 0;
            this.chunk++;
        }
        return true;
    }

    private void pasteLayer(final int chunkX, final int chunkZ) {
        final int worldY = this.origin.getY() + this.y;
        if (!this.layerMode.shows(this.y, this.layer) || this.level.isOutsideBuildHeight(worldY)) {
            return;
        }
        final int minX = Math.max(0, (chunkX << 4) - this.origin.getX());
        final int maxX = Math.min(this.schematic.getWidth() - 1, (chunkX << 4) + 15 - this.origin.getX());
        final int minZ = Math.max(0, (chunkZ << 4) - this.origin.getZ());
        final int maxZ = Math.min(this.schematic.getLength() - 1, (chunkZ << 4) + 15 - this.origin.getZ());
        for (final BlockPos local : BlockPos.betweenClosed(minX, this.y, minZ, maxX, this.y, maxZ)) {
            pasteBlock(local);
        }
    }

    private void pasteBlock(final BlockPos local) {
        final BlockState expected = this.schematic.getBlockState(local);
        if (expected.isAir() && this.mode != ReplaceMode.SOLID_WITH_EMPTY) {
            return;
        }
        final BlockPos pos = local.offset(this.origin);
        final BlockState current = this.level.getBlockState(pos);
        final ReplaceMode.Decision decision = this.mode.decide(this.level, pos, expected, current, this.protect);
        if (decision == ReplaceMode.Decision.NOTHING
                || this.skipped.computeIfAbsent(expected, state -> PrintRules.cost(state).keySet().stream().anyMatch(this.ignored::contains))) {
            return;
        }
        if (decision == ReplaceMode.Decision.BLOCKED) {
            this.blocked++;
            return;
        }
        Clearable.tryClear(this.level.getBlockEntity(pos));
        removeOtherHalf(pos, current);
        // The states are complete, so neighbours must not change them or let them drop while half is missing.
        this.level.setBlock(pos, expected, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        if (expected.getBlock() instanceof FallingBlock) {
            // Natural caves have floating gravel. It stays until something touches it, as in the world it came from.
            this.level.getBlockTicks().clearArea(new BoundingBox(pos));
        }
        this.placed++;
        final CompoundTag tag = this.schematic.getBlockEntities().get(local);
        final BlockEntity blockEntity = tag == null ? null : this.level.getBlockEntity(pos);
        if (blockEntity != null) {
            try {
                blockEntity.loadWithComponents(withoutCommands(withoutRotation(tag)), this.level.registryAccess());
            } catch (final RuntimeException e) {
                // Data from another version of a mod, for example. The block itself is still fine.
                Schematica.LOGGER.error("Cannot fill in {} at {}", expected, pos, e);
            }
            blockEntity.setChanged();
            this.level.sendBlockUpdated(pos, expected, expected, Block.UPDATE_CLIENTS);
        }
    }

    /** A door, tall plant or bed that loses one half must not leave the other one standing. */
    private void removeOtherHalf(final BlockPos pos, final BlockState current) {
        final BlockPos otherPos = PrintRules.otherHalf(pos, current);
        if (otherPos == null) {
            return;
        }
        final BlockState other = this.level.getBlockState(otherPos);
        if (other.is(current.getBlock()) && pos.equals(PrintRules.otherHalf(otherPos, other))
                && !BlockComparison.matches(this.schematic.getBlockState(otherPos.subtract(this.origin)), other)) {
            this.level.setBlock(otherPos, other.getFluidState().createLegacyBlock(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    /**
     * Create saves which neighbour turns a block, by its place in the old world. Here that would break the machine, while
     * without it Create finds out again.
     */
    private static CompoundTag withoutRotation(final CompoundTag original) {
        if (!original.contains("NeedsSpeedUpdate") && !original.contains("Network", Tag.TAG_COMPOUND)) {
            return original;
        }
        final CompoundTag tag = original.copy();
        ROTATION_TAGS.forEach(tag::remove);
        return tag;
    }

    /** A schematic from a stranger must not run commands in this world just by being pasted. */
    private CompoundTag withoutCommands(final CompoundTag original) {
        if (this.keepCommands) {
            return original;
        }
        final CompoundTag tag = original.copy();
        final int removed = CommandRemover.removeFrom(tag);
        this.commandsRemoved += removed;
        return removed == 0 ? original : tag;
    }

    private void addEntities() {
        // Without new blocks this is a repeated print, which would only double the entities.
        if (this.placed > 0 && this.layerMode == LayerMode.ALL) {
            for (final CompoundTag original : this.schematic.getEntities()) {
                // Monsters that happened to be there when the area was saved are not part of the building.
                if (EntityType.by(original).filter(type -> type.getCategory() == MobCategory.MONSTER).isPresent()) {
                    continue;
                }
                try {
                    addEntity(this.level, withoutCommands(original).copy(), this.origin);
                } catch (final RuntimeException e) {
                    Schematica.LOGGER.error("Cannot add the entity {}", original.getString("id"), e);
                }
            }
        }
    }

    private static void addEntity(final ServerLevel level, final CompoundTag tag, final BlockPos origin) {
        final ListTag local = tag.getList("Pos", Tag.TAG_DOUBLE);
        final double x = local.getDouble(0) + origin.getX();
        final double y = local.getDouble(1) + origin.getY();
        final double z = local.getDouble(2) + origin.getZ();
        tag.remove("UUID");
        tag.remove("Pos");
        if (tag.contains("TileX")) {
            BlockPos tile = BlockPos.containing(x, y, z);
            if (tag.contains("facing")) {
                // The centre of a painting with an even size is on the edge of the block that holds it.
                final Vec3 side = Vec3.atLowerCornerOf(Direction.from2DDataValue(tag.getByte("facing")).getCounterClockWise().getNormal());
                tile = BlockPos.containing(new Vec3(x, y - 0.25, z).subtract(side.scale(0.25)));
            }
            tag.putInt("TileX", tile.getX());
            tag.putInt("TileY", tile.getY());
            tag.putInt("TileZ", tile.getZ());
            final ListTag pos = new ListTag();
            pos.add(DoubleTag.valueOf(x));
            pos.add(DoubleTag.valueOf(y));
            pos.add(DoubleTag.valueOf(z));
            tag.put("Pos", pos);
        }
        EntityType.create(tag, level).ifPresent(entity -> {
            if (!tag.contains("TileX")) {
                entity.moveTo(x, y, z, entity.getYRot(), entity.getXRot());
            }
            level.addFreshEntityWithPassengers(entity);
        });
    }
}
