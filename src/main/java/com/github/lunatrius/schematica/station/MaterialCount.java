package com.github.lunatrius.schematica.station;

import com.github.lunatrius.schematica.schematic.PrintRules;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/** Counts, a little each tick, what a print still needs: everything that is not in the world yet, also what was skipped. */
final class MaterialCount {
    private static final long NANOS_PER_TICK = 1_000_000;

    private final PrintJob job;
    private final Map<BlockState, BlockState> expected = new IdentityHashMap<>();

    /** Rails are in the order twice. */
    private final IntSet rails = new IntOpenHashSet();
    private Map<Item, Integer> result = Map.of();
    private Map<Item, Integer> counting = new HashMap<>();
    private int next;

    MaterialCount(final PrintJob job) {
        this.job = job;
    }

    boolean isFor(final PrintJob other) {
        return this.job == other;
    }

    /** As of the last complete count. */
    Map<Item, Integer> get() {
        return this.result;
    }

    void proceed(final ServerLevel level) {
        final long deadline = System.nanoTime() + NANOS_PER_TICK;
        while (this.next < this.job.order.length && System.nanoTime() < deadline) {
            count(level, this.job.order[this.next++]);
        }
        if (this.next >= this.job.order.length) {
            this.result = this.counting;
            this.counting = new HashMap<>();
            this.rails.clear();
            this.next = 0;
        }
    }

    private void count(final ServerLevel level, final int index) {
        final BlockState original = this.job.data.getBlockState(index);
        final BlockState state = this.expected.computeIfAbsent(original, key -> StationRules.withoutExtras(PrintRules.target(key)));
        final BlockPos pos = this.job.data.position(index).offset(this.job.origin);
        final BlockState current = level.isLoaded(pos) ? level.getBlockState(pos) : Blocks.AIR.defaultBlockState();
        if (StationRules.isDone(state, current) || state.getBlock() instanceof BaseRailBlock && !this.rails.add(index)) {
            return;
        }
        StationRules.cost(state, current).forEach((item, count) -> this.counting.merge(item, count, Integer::sum));
    }
}
