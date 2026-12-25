package com.github.lunatrius.schematica.station;

import com.github.lunatrius.schematica.config.ServerConfig;
import com.github.lunatrius.schematica.Perf;
import com.github.lunatrius.schematica.mixin.BaseContainerAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What a station reaches through its cables. Only positions are kept, and each use looks at the block again, so a chest
 * that was just broken can never give anything.
 *
 * @param chests one position for each inventory
 * @param drives turned by another mod; these may also stand right beside the station
 * @param conflict another station on the same cables
 */
record CableNetwork(List<BlockPos> cables, List<BlockPos> chests, List<BlockPos> heatSources, List<BlockPos> drives, @Nullable BlockPos conflict, boolean tooLarge, Set<Long> chunks) {
    static final CableNetwork EMPTY = new CableNetwork(List.of(), List.of(), List.of(), List.of(), null, false, Set.of());

    static CableNetwork scan(final ServerLevel level, final BlockPos station) {
        final long begin = Perf.begin();
        final CableNetwork network = search(level, station);
        Perf.SCAN.end(begin);
        return network;
    }

    private static CableNetwork search(final ServerLevel level, final BlockPos station) {
        final int limit = ServerConfig.MAX_CABLES.get();
        final Set<BlockPos> seen = new HashSet<>();
        final Set<BlockPos> chests = new LinkedHashSet<>();
        final List<BlockPos> heatSources = new ArrayList<>();
        final List<BlockPos> drives = new ArrayList<>();
        final Set<Long> chunks = new HashSet<>();
        final Deque<BlockPos> open = new ArrayDeque<>();
        BlockPos conflict = null;
        final List<BlockPos> cables = new ArrayList<>();
        seen.add(station);
        open.add(station);
        while (!open.isEmpty()) {
            final BlockPos from = open.remove();
            for (final Direction direction : Direction.values()) {
                final BlockPos pos = from.relative(direction);
                if (seen.contains(pos) || !level.isLoaded(pos)) {
                    continue;
                }
                final BlockState state = level.getBlockState(pos);
                final boolean cable = state.getBlock() instanceof CableBlock;
                if (state.getBlock() instanceof Drive drive) {
                    if (drive.hasPlug(state, direction.getOpposite())) {
                        seen.add(pos);
                        drives.add(pos);
                        chunks.add(net.minecraft.world.level.ChunkPos.asLong(pos));
                    }
                    continue;
                }
                if (from.equals(station) && !cable) {
                    continue; // only cables connect, not what happens to stand beside the station
                }
                seen.add(pos);
                if (cable) {
                    cables.add(pos);
                    if (cables.size() > limit) {
                        return new CableNetwork(cables, List.of(), List.of(), List.of(), conflict, true, chunks);
                    }
                    chunks.add(net.minecraft.world.level.ChunkPos.asLong(pos));
                    open.add(pos);
                } else if (state.getBlock() instanceof StationBlock) {
                    conflict = pos;
                } else if (HeatSource.find(level, pos, state).isPresent()) {
                    heatSources.add(pos);
                    chunks.add(net.minecraft.world.level.ChunkPos.asLong(pos));
                } else if (handler(level, pos) != null) {
                    chests.add(Collections.min(halves(level, pos)));
                    chunks.add(net.minecraft.world.level.ChunkPos.asLong(pos));
                }
            }
        }
        return new CableNetwork(cables, List.copyOf(chests), heatSources, drives, conflict, false, chunks);
    }

    /** Whether this block belongs to the station, which must not take its own chests and furnaces apart. */
    boolean contains(final Level level, final BlockPos pos) {
        return this.heatSources.contains(pos) || this.drives.contains(pos) || this.chests.contains(Collections.min(halves(level, pos)));
    }

    /** Whether a cable on that side of the block shows a connection to it. */
    static boolean connects(final Level level, final BlockPos pos, final BlockState state, final Direction side) {
        if (state.getBlock() instanceof Drive drive) {
            return drive.hasPlug(state, side);
        }
        return state.getBlock() instanceof CableBlock || state.getBlock() instanceof StationBlock
                || HeatSource.find(level, pos, state).isPresent() || state.hasBlockEntity() && handler(level, pos) != null;
    }

    @Nullable
    private static IItemHandler handler(final Level level, final BlockPos pos) {
        final IItemHandler whole = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        if (whole != null) {
            return whole;
        }
        for (final Direction side : Direction.values()) {
            final IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side);
            if (handler != null) {
                return handler;
            }
        }
        return null;
    }

    /** Nothing for a treasure chest that nobody has opened yet, because looking into it would already fill it, or for a locked one. */
    private static List<IItemHandler> contents(final ServerLevel level, final List<BlockPos> chests) {
        final List<IItemHandler> result = new ArrayList<>();
        for (final BlockPos pos : chests) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            final boolean closed = halves(level, pos).stream().map(level::getBlockEntity)
                    .anyMatch(half -> half instanceof RandomizableContainer container && container.getLootTable() != null
                            || half instanceof BaseContainerBlockEntity locked && !((BaseContainerAccessor) locked).schematica$getLock().key().isEmpty());
            final IItemHandler handler = closed ? null : handler(level, pos);
            if (handler != null && !(level.getBlockState(pos).getBlock() instanceof StationBlock)) {
                result.add(handler);
            }
        }
        return result;
    }


    private static List<BlockPos> halves(final Level level, final BlockPos pos) {
        final BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            final BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
            return level.isLoaded(other) ? List.of(pos, other) : List.of(pos);
        }
        return List.of(pos);
    }

    /** Named, filled or enchanted items are not building material. */
    private static boolean isPlain(final ItemStack stack, final Item item) {
        return stack.is(item) && stack.getComponentsPatch().isEmpty();
    }

    Map<Item, Integer> countItems(final ServerLevel level) {
        final long begin = Perf.begin();
        final Map<Item, Integer> items = new HashMap<>();
        for (final IItemHandler handler : contents(level, this.chests)) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                final ItemStack stack = handler.getStackInSlot(slot);
                if (!stack.isEmpty() && isPlain(stack, stack.getItem())) {
                    items.merge(stack.getItem(), stack.getCount(), (a, b) -> (int) Math.min(Integer.MAX_VALUE, (long) a + b));
                }
            }
        }
        Perf.COUNT_ITEMS.end(begin);
        return items;
    }

    /** Returns how many of the items were found. When simulating, they stay where they are. */
    int extract(final ServerLevel level, final Item item, final int count, final boolean simulate) {
        final long begin = Perf.begin();
        int left = count;
        for (final IItemHandler handler : contents(level, this.chests)) {
            for (int slot = 0; slot < handler.getSlots() && left > 0; slot++) {
                if (isPlain(handler.getStackInSlot(slot), item)) {
                    left -= handler.extractItem(slot, left, simulate).getCount();
                }
            }
        }
        Perf.EXTRACT.end(begin);
        return count - left;
    }

    /** Puts a stack into the chests and returns what does not fit. */
    ItemStack insert(final ServerLevel level, final ItemStack stack) {
        ItemStack left = stack;
        for (final IItemHandler handler : contents(level, this.chests)) {
            left = ItemHandlerHelper.insertItemStacked(handler, left, false);
        }
        return left;
    }
}
