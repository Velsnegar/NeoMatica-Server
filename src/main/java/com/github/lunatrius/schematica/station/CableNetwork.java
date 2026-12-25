package com.github.lunatrius.schematica.station;

import com.github.lunatrius.schematica.Perf;
import com.github.lunatrius.schematica.config.ServerConfig;
import com.github.lunatrius.schematica.mixin.BaseContainerAccessor;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What a station reaches through its cables. Only positions are kept, and each use looks at the block again, so a chest
 * that was just broken can never give anything.
 */
final class CableNetwork {
    static final CableNetwork EMPTY = new CableNetwork(List.of(), List.of(), List.of(), List.of(), null, false, Set.of(), LongSets.EMPTY_SET);
    /** Blocks that hold items without a block entity, which is rare. */
    private static final Set<Block> PLAIN_STORAGE = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Direction[] DIRECTIONS = Direction.values();

    private final List<BlockPos> cables;
    private final List<BlockPos> chests;
    private final List<BlockPos> heatSources;
    private final List<BlockPos> drives;
    @Nullable
    private final BlockPos conflict;
    private final boolean tooLarge;
    private final Set<Long> chunks;
    private final LongSet cablePositions;
    /** Everything but the cables. */
    private final Set<BlockPos> parts = new HashSet<>();
    /** Where each item was found last, as the number of the chest and the slot. Only where to look first. */
    private final Map<Item, int[]> found = new IdentityHashMap<>();

    private CableNetwork(final List<BlockPos> cables, final List<BlockPos> chests, final List<BlockPos> heatSources, final List<BlockPos> drives,
            @Nullable final BlockPos conflict, final boolean tooLarge, final Set<Long> chunks, final LongSet cablePositions) {
        this.cables = cables;
        this.chests = chests;
        this.heatSources = heatSources;
        this.drives = drives;
        this.conflict = conflict;
        this.tooLarge = tooLarge;
        this.chunks = chunks;
        this.cablePositions = cablePositions;
        this.parts.addAll(chests);
        this.parts.addAll(heatSources);
        this.parts.addAll(drives);
    }

    /** One position for each inventory. */
    List<BlockPos> chests() {
        return this.chests;
    }

    List<BlockPos> cables() {
        return this.cables;
    }

    List<BlockPos> heatSources() {
        return this.heatSources;
    }

    /** Turned by another mod; these may also stand right beside the station. */
    List<BlockPos> drives() {
        return this.drives;
    }

    /** Another station on the same cables. */
    @Nullable
    BlockPos conflict() {
        return this.conflict;
    }

    boolean tooLarge() {
        return this.tooLarge;
    }

    Set<Long> chunks() {
        return this.chunks;
    }

    /** Remembers which blocks need to be asked although they have no block entity. Called after all mods have told. */
    static void onCapabilities(final RegisterCapabilitiesEvent event) {
        for (final Block block : BuiltInRegistries.BLOCK) {
            if (event.isBlockRegistered(Capabilities.ItemHandler.BLOCK, block)) {
                PLAIN_STORAGE.add(block);
            }
        }
    }

    /** Follows the cables, a part of them at a time, because there can be thousands. */
    static final class Search {
        /** So many cables are always looked at, however little time there is. */
        private static final int AT_LEAST = 64;

        private final ServerLevel level;
        private final BlockPos station;
        private final int limit = ServerConfig.MAX_CABLES.get();
        private final LongSet seen = new LongOpenHashSet();
        private final LongSet cablePositions = new LongOpenHashSet();
        private final Set<BlockPos> chests = new LinkedHashSet<>();
        private final List<BlockPos> heatSources = new ArrayList<>();
        private final List<BlockPos> drives = new ArrayList<>();
        private final Set<Long> chunks = new HashSet<>();
        private final List<BlockPos> cables = new ArrayList<>();
        private int next = -1;
        @Nullable
        private BlockPos conflict;
        private boolean tooLarge;
        private final Skin skin;
        /** Whether a cable does not look like the station yet. */
        private boolean otherSkin;

        Search(final ServerLevel level, final BlockPos station, final Skin skin) {
            this.level = level;
            this.station = station;
            this.skin = skin;
            this.seen.add(station.asLong());
        }

        /** Returns null while there is more to look at. */
        @Nullable
        CableNetwork proceed(final long deadline) {
            final long begin = Perf.begin();
            int looked = 0;
            while (this.next < this.cables.size() && !this.tooLarge) {
                if (++looked > AT_LEAST && System.nanoTime() > deadline) {
                    Perf.SCAN.end(begin);
                    return null;
                }
                // The cables themselves are the line of places to go on from, after the station.
                lookAround(this.next < 0 ? this.station : this.cables.get(this.next));
                this.next++;
            }
            Perf.SCAN.end(begin);
            return this.tooLarge ? new CableNetwork(this.cables, List.of(), List.of(), List.of(), this.conflict, true, this.chunks, this.cablePositions)
                    : new CableNetwork(this.cables, List.copyOf(this.chests), this.heatSources, this.drives, this.conflict, false, this.chunks, this.cablePositions);
        }

        private void lookAround(final BlockPos from) {
            for (final Direction direction : DIRECTIONS) {
                final BlockPos pos = from.relative(direction);
                if (this.seen.contains(pos.asLong()) || !this.level.isLoaded(pos)) {
                    continue;
                }
                final BlockState state = this.level.getBlockState(pos);
                final boolean cable = state.getBlock() instanceof CableBlock;
                if (state.getBlock() instanceof Drive drive) {
                    if (drive.hasPlug(state, direction.getOpposite())) {
                        this.seen.add(pos.asLong());
                        this.drives.add(pos);
                        this.chunks.add(ChunkPos.asLong(pos));
                    }
                    continue;
                }
                if (from.equals(this.station) && !cable) {
                    continue; // only cables connect, not what happens to stand beside the station
                }
                this.seen.add(pos.asLong());
                if (cable) {
                    this.cables.add(pos);
                    this.otherSkin |= state.getValue(StationBlock.SKIN) != this.skin;
                    this.cablePositions.add(pos.asLong());
                    if (this.cables.size() > this.limit) {
                        this.tooLarge = true;
                        return;
                    }
                    this.chunks.add(ChunkPos.asLong(pos));
                } else if (state.getBlock() instanceof StationBlock) {
                    this.conflict = pos;
                } else if (HeatSource.find(this.level, pos, state).isPresent()) {
                    this.heatSources.add(pos);
                    this.chunks.add(ChunkPos.asLong(pos));
                } else if ((state.hasBlockEntity() || PLAIN_STORAGE.contains(state.getBlock())) && handler(this.level, pos) != null) {
                    this.chests.add(Collections.min(halves(this.level, pos)));
                    this.chunks.add(ChunkPos.asLong(pos));
                }
            }
        }

        boolean hasOtherSkin() {
            return this.otherSkin;
        }

        boolean isTouchedBy(final BlockPos pos) {
            return touches(this.cablePositions, this.station, pos);
        }
    }

    boolean isCable(final BlockPos pos) {
        return this.cablePositions.contains(pos.asLong());
    }

    /** Remembers where the items were in the same chests. */
    void learnFrom(final CableNetwork before) {
        if (this.chests.equals(before.chests)) {
            this.found.putAll(before.found);
        }
    }

    /** Whether a change at that place can mean something for the network of that station. */
    boolean isTouchedBy(final BlockPos station, final BlockPos pos) {
        return touches(this.cablePositions, station, pos);
    }

    private static boolean touches(final LongSet cables, final BlockPos station, final BlockPos pos) {
        if (cables.contains(pos.asLong()) || pos.distManhattan(station) <= 1) {
            return true;
        }
        for (final Direction direction : DIRECTIONS) {
            if (cables.contains(BlockPos.offset(pos.asLong(), direction))) {
                return true;
            }
        }
        return false;
    }

    /** Whether this block belongs to the station, which must not take its own chests and furnaces apart. */
    boolean contains(final Level level, final BlockPos pos) {
        return this.parts.contains(pos) || this.parts.contains(Collections.min(halves(level, pos)));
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

    /**
     * What is in a chest, or null. Also null for a treasure chest that nobody has opened yet, because looking into it
     * would already fill it, and for a locked one.
     */
    @Nullable
    private static IItemHandler contents(final ServerLevel level, final BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return null;
        }
        final BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof StationBlock || isClosed(level.getBlockEntity(pos))) {
            return null;
        }
        if (state.getBlock() instanceof ChestBlock) {
            for (final BlockPos half : halves(level, pos)) {
                if (isClosed(level.getBlockEntity(half))) {
                    return null;
                }
            }
        }
        return handler(level, pos);
    }

    private static boolean isClosed(@Nullable final BlockEntity blockEntity) {
        return blockEntity instanceof RandomizableContainer container && container.getLootTable() != null
                || blockEntity instanceof BaseContainerBlockEntity locked && !((BaseContainerAccessor) locked).schematica$getLock().key().isEmpty();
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
        for (final BlockPos pos : this.chests) {
            final IItemHandler handler = contents(level, pos);
            for (int slot = 0; handler != null && slot < handler.getSlots(); slot++) {
                final ItemStack stack = handler.getStackInSlot(slot);
                if (!stack.isEmpty() && isPlain(stack, stack.getItem())) {
                    items.merge(stack.getItem(), stack.getCount(), (a, b) -> (int) Math.min(Integer.MAX_VALUE, (long) a + b));
                }
            }
        }
        Perf.COUNT_ITEMS.end(begin);
        return items;
    }

    /**
     * Returns how many of the items were found. When simulating, they stay where they are. It begins where the item was the
     * last time and goes around once, so that a print does not look through all chests for each block.
     */
    int extract(final ServerLevel level, final Item item, final int count, final boolean simulate) {
        final long begin = Perf.begin();
        final int[] last = this.found.computeIfAbsent(item, key -> new int[2]);
        final int first = last[0];
        final int firstSlot = last[1];
        boolean remembered = false;
        int left = count;
        // The first chest comes twice: at the beginning from that slot on, and at the end up to there.
        for (int i = 0; i <= this.chests.size() && left > 0 && !this.chests.isEmpty(); i++) {
            final int number = (first + i) % this.chests.size();
            final IItemHandler handler = contents(level, this.chests.get(number));
            if (handler == null) {
                continue;
            }
            final int from = i == 0 ? firstSlot : 0;
            final int to = i == this.chests.size() ? Math.min(firstSlot, handler.getSlots()) : handler.getSlots();
            for (int slot = from; slot < to && left > 0; slot++) {
                if (isPlain(handler.getStackInSlot(slot), item)) {
                    final int taken = handler.extractItem(slot, left, simulate).getCount();
                    left -= taken;
                    if (taken > 0 && !remembered) {
                        remembered = true;
                        last[0] = number;
                        last[1] = slot;
                    }
                }
            }
        }
        Perf.EXTRACT.end(begin);
        return count - left;
    }

    /** Puts a stack into the chests and returns what does not fit. */
    ItemStack insert(final ServerLevel level, final ItemStack stack) {
        ItemStack left = stack;
        for (final BlockPos pos : this.chests) {
            if (left.isEmpty()) {
                break;
            }
            final IItemHandler handler = contents(level, pos);
            left = handler == null ? left : ItemHandlerHelper.insertItemStacked(handler, left, false);
        }
        return left;
    }
}
