package com.github.lunatrius.schematica.station;

import com.github.lunatrius.schematica.schematic.PrintRules;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * In which order the blocks are placed: layer by layer from below, sand and the like at the end of each layer, then what
 * needs support, and liquids at the very end. Within a layer it goes through one chunk after the other in a snaking line.
 */
final class PrintOrder {
    private enum Pass { NONE, SOLID, FALLING, ATTACHED, LIQUID }

    private PrintOrder() {}

    static int[] compute(final PrintData data, final BlockPos origin) {
        final Map<BlockState, Pass> passes = new IdentityHashMap<>();
        final IntArrayList order = new IntArrayList();
        final IntArrayList falling = new IntArrayList();
        final IntArrayList attached = new IntArrayList();
        final IntArrayList liquid = new IntArrayList();
        final IntArrayList rails = new IntArrayList();
        final int minChunkX = SectionPos.blockToSectionCoord(origin.getX());
        final int maxChunkX = SectionPos.blockToSectionCoord(origin.getX() + data.getWidth() - 1);
        final int minChunkZ = SectionPos.blockToSectionCoord(origin.getZ());
        final int maxChunkZ = SectionPos.blockToSectionCoord(origin.getZ() + data.getLength() - 1);
        for (int y = 0; y < data.getHeight(); y++) {
            for (int row = 0; row <= maxChunkZ - minChunkZ; row++) {
                // Every other layer goes back the way the last one came.
                final int chunkZ = y % 2 == 0 ? minChunkZ + row : maxChunkZ - row;
                for (int column = 0; column <= maxChunkX - minChunkX; column++) {
                    final int chunkX = (y + row) % 2 == 0 ? minChunkX + column : maxChunkX - column;
                    final int fromX = Math.max(0, (chunkX << 4) - origin.getX());
                    final int toX = Math.min(data.getWidth() - 1, (chunkX << 4) + 15 - origin.getX());
                    final int fromZ = Math.max(0, (chunkZ << 4) - origin.getZ());
                    final int toZ = Math.min(data.getLength() - 1, (chunkZ << 4) + 15 - origin.getZ());
                    for (int z = fromZ; z <= toZ; z++) {
                        for (int i = 0; i <= toX - fromX; i++) {
                            final int index = data.index((z - fromZ) % 2 == 0 ? fromX + i : toX - i, y, z);
                            final BlockState state = data.getBlockState(index);
                            if (state.isAir()) {
                                continue;
                            }
                            switch (passes.computeIfAbsent(state, PrintOrder::pass)) {
                                case NONE -> {}
                                case SOLID -> order.add(index);
                                case FALLING -> falling.add(index);
                                case ATTACHED -> {
                                    if (!comesWithOther(data, index, state)) {
                                        attached.add(index);
                                        if (state.getBlock() instanceof BaseRailBlock) {
                                            rails.add(index);
                                        }
                                    }
                                }
                                case LIQUID -> liquid.add(index);
                            }
                        }
                    }
                }
            }
            order.addAll(falling);
            falling.clear();
        }
        order.addAll(attached);
        // Rails turn towards each other while they are placed, so each one is looked at once more.
        order.addAll(rails);
        order.addAll(liquid);
        return order.toIntArray();
    }

    private static Pass pass(final BlockState state) {
        if (state.is(Blocks.STRUCTURE_VOID)) {
            return Pass.NONE;
        }
        if (state.getBlock() instanceof LiquidBlock) {
            return state.getFluidState().isSource() ? Pass.LIQUID : Pass.NONE; // the rest flows by itself
        }
        if (state.getBlock() instanceof PistonHeadBlock || PrintRules.otherHalf(BlockPos.ZERO, state) != null || !PrintRules.standsAlone(state)) {
            return Pass.ATTACHED;
        }
        return state.getBlock() instanceof FallingBlock ? Pass.FALLING : Pass.SOLID;
    }

    /** The upper half of a door and the head of a bed are placed together with the other half. */
    private static boolean comesWithOther(final PrintData data, final int index, final BlockState state) {
        return PrintRules.isSecondHalf(state) && StationRules.companion(data, PrintRules.otherHalf(data.position(index), state)) != null;
    }
}
