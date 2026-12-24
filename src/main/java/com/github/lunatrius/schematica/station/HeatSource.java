package com.github.lunatrius.schematica.station;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

/** A kind of block that gives heat to a station through the cable. Support for another mod only needs one more of these. */
public interface HeatSource {
    /** Must also work on the client, where the cable only wants to know whether to connect. */
    boolean matches(BlockGetter level, BlockPos pos, BlockState state);

    /** Whether it is hot by itself right now, so that printing uses up nothing. */
    default boolean isHot(final ServerLevel level, final BlockPos pos, final BlockState state) {
        return false;
    }

    /** The fuel it holds that could be taken next, or an empty stack. */
    default ItemStack peekFuel(final ServerLevel level, final BlockPos pos) {
        return ItemStack.EMPTY;
    }

    /** Takes one item of the fuel seen by {@link #peekFuel}, and leaves an empty bucket in its place if there is one. */
    default void takeFuel(final ServerLevel level, final BlockPos pos) {}

    List<HeatSource> ALL = new CopyOnWriteArrayList<>(List.of(new FurnaceHeat(), new BlazeBurnerHeat()));

    static void register(final HeatSource source) {
        ALL.add(source);
    }

    static Optional<HeatSource> find(final BlockGetter level, final BlockPos pos, final BlockState state) {
        return ALL.stream().filter(source -> source.matches(level, pos, state)).findFirst();
    }
}
