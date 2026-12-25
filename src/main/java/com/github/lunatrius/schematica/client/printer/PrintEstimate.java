package com.github.lunatrius.schematica.client.printer;

import com.github.lunatrius.schematica.client.Chunks;
import com.github.lunatrius.schematica.client.Materials;
import com.github.lunatrius.schematica.client.Placement;
import com.github.lunatrius.schematica.config.ClientConfig;
import com.github.lunatrius.schematica.schematic.PrintRules;
import com.github.lunatrius.schematica.schematic.ReplaceMode;
import com.github.lunatrius.schematica.schematic.ReplaceMode.Decision;
import com.github.lunatrius.schematica.schematic.Schematic;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;

/** Counts what printing would do with the current options, a slice at a time because it looks at every block. */
public final class PrintEstimate {
    private final Placement placement;
    private final ReplaceMode mode = ClientConfig.REPLACE_MODE.get();
    private final boolean protect = ClientConfig.PROTECT_BLOCK_ENTITIES.get();
    private final Map<BlockState, Boolean> ignored = new IdentityHashMap<>();
    private final int[] counts = new int[Decision.values().length];
    private int column;
    private boolean complete;
    private boolean partial;

    @Nullable
    private Schematic counted;

    public PrintEstimate(final Placement placement) {
        this.placement = placement;
    }

    public int get(final Decision decision) {
        return this.counts[decision.ordinal()];
    }

    public boolean isComplete() {
        return this.complete;
    }

    /** Some of the area is too far away to be counted. */
    public boolean isPartial() {
        return this.partial;
    }

    /** Returns true when it is done. */
    public boolean proceed(final long nanos) {
        final long deadline = System.nanoTime() + nanos;
        final Level level = Minecraft.getInstance().level;
        final Schematic schematic = this.placement.getSchematic();
        if (schematic != this.counted) {
            // Turned or changed since, so all places are others.
            this.counted = schematic;
            this.column = 0;
            this.partial = false;
            Arrays.fill(this.counts, 0);
        }
        final BlockPos origin = this.placement.getOrigin();
        final int width = schematic.getWidth();
        final BlockPos.MutableBlockPos local = new BlockPos.MutableBlockPos();
        final BlockPos.MutableBlockPos world = new BlockPos.MutableBlockPos();
        for (; this.column < width * schematic.getLength(); this.column++) {
            if (System.nanoTime() > deadline) {
                return false;
            }
            local.set(this.column % width, 0, this.column / width);
            world.setWithOffset(local, origin);
            if (!Chunks.isLoaded(level, world.getX() >> 4, world.getZ() >> 4)) {
                this.partial = true;
                continue;
            }
            final LevelChunk chunk = level.getChunk(world.getX() >> 4, world.getZ() >> 4);
            for (int y = 0; y < schematic.getHeight(); y++) {
                final BlockState expected = schematic.getBlockState(local.setY(y));
                if (expected.isAir() && this.mode != ReplaceMode.SOLID_WITH_EMPTY || !this.placement.showsLayer(y)
                        || level.isOutsideBuildHeight(origin.getY() + y) || isIgnored(expected)) {
                    continue;
                }
                this.counts[this.mode.decide(level, world, expected, chunk.getBlockState(world.setY(origin.getY() + y)), this.protect).ordinal()]++;
            }
        }
        this.complete = true;
        return true;
    }

    private boolean isIgnored(final BlockState state) {
        return this.ignored.computeIfAbsent(state, key -> PrintRules.cost(key).keySet().stream()
                .anyMatch(item -> this.placement.getMaterials().has(Materials.Mark.IGNORED, item)));
    }
}
