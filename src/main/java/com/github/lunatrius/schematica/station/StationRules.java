package com.github.lunatrius.schematica.station;

import com.github.lunatrius.schematica.schematic.BlockComparison;
import com.github.lunatrius.schematica.schematic.PrintRules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LavaCauldronBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What a station places for each block, what it costs, and what it gives back. */
final class StationRules {
    /** These would give away things nobody paid for, such as ripe crops, honey or glowstone. */
    private static final Set<String> EMPTIED = Set.of("age", "honey_level", "charges", "level", "eye", "berries", "has_book", "has_record",
            "has_bottle_0", "has_bottle_1", "has_bottle_2", "can_summon", "crafting", "triggered");
    private static final String SLOT_OCCUPIED = "_occupied";

    private StationRules() {}

    /** The block as somebody could have built it from its items. */
    static BlockState withoutExtras(final BlockState original) {
        final BlockState target = original.getBlock() instanceof LayeredCauldronBlock || original.getBlock() instanceof LavaCauldronBlock
                ? Blocks.CAULDRON.defaultBlockState() : original;
        if (target.getBlock() instanceof LiquidBlock) {
            return target;
        }
        BlockState state = target;
        for (final Property<?> property : target.getProperties()) {
            if (!EMPTIED.contains(property.getName()) && !property.getName().endsWith(SLOT_OCCUPIED)) {
                continue;
            }
            if (property instanceof BooleanProperty flag) {
                state = state.setValue(flag, false);
            } else if (property instanceof IntegerProperty number && !state.is(Blocks.LIGHT)) {
                state = state.setValue(number, number.getPossibleValues().stream().min(Integer::compare).orElseThrow());
            }
        }
        return state;
    }

    /** With a bucket of water for a block that has some in it, unless there is water already. */
    static Map<Item, Integer> cost(final BlockState state, final BlockState current) {
        final Map<Item, Integer> cost = cost(state);
        if (cost.isEmpty() || state.getBlock() instanceof LiquidBlock || !isWater(state) || isWater(current)) {
            return cost;
        }
        final Map<Item, Integer> withWater = new HashMap<>(cost);
        withWater.merge(Items.WATER_BUCKET, 1, Integer::sum);
        return withWater;
    }

    private static boolean isWater(final BlockState state) {
        final FluidState fluid = state.getFluidState();
        return fluid.isSource() && fluid.is(Fluids.WATER);
    }

    /** The block itself, without the water in it. */
    static Map<Item, Integer> cost(final BlockState state) {
        if (state.getBlock() instanceof LiquidBlock) {
            final Item bucket = state.getFluidState().getType().getBucket();
            return bucket == Items.AIR ? Map.of() : Map.of(bucket, 1);
        }
        return PrintRules.cost(state);
    }

    /** The empty bucket. */
    static ItemStack remainder(final Item item) {
        return item == Items.POWDER_SNOW_BUCKET ? new ItemStack(Items.BUCKET) : item.getCraftingRemainingItem(new ItemStack(item));
    }

    static boolean isDone(final BlockState expected, final BlockState current) {
        if (expected.getBlock() instanceof LiquidBlock) {
            final FluidState fluid = current.getFluidState();
            return fluid.isSource() && fluid.is(expected.getFluidState().getType());
        }
        if (expected.getBlock() instanceof FlowerPotBlock || expected.getBlock() instanceof PistonBaseBlock) {
            return expected == current;
        }
        return BlockComparison.matches(expected, current) || PrintRules.distance(expected, current) == 0
                || expected.is(Blocks.DIRT) && current.is(Blocks.GRASS_BLOCK);
    }

    /** The same rail, but turned another way by its neighbours. */
    static boolean isBentRail(final BlockState expected, final BlockState current) {
        return expected.getBlock() instanceof BaseRailBlock rail && current.is(rail)
                && !expected.getValue(rail.getShapeProperty()).equals(current.getValue(rail.getShapeProperty()));
    }

    /** The state of the other half in the schematic, if it really is the other half of the same block. */
    @Nullable
    static BlockState companion(final PrintData data, @Nullable final BlockPos otherPos) {
        if (otherPos == null) {
            return null;
        }
        final BlockState other = data.getBlockState(otherPos);
        return other.isAir() || PrintRules.otherHalf(otherPos, other) == null ? null : other;
    }

    /** A piston that is pushed out has its head in the next block, which no item pays for. */
    static boolean isHeadOf(final BlockState head, final BlockState base) {
        return head.getBlock() instanceof PistonHeadBlock && base.getBlock() instanceof PistonBaseBlock
                && base.getValue(PistonBaseBlock.EXTENDED) && base.getValue(BlockStateProperties.FACING) == head.getValue(BlockStateProperties.FACING);
    }

    static List<BlockPos> positions(final BlockPos pos, @Nullable final BlockPos other) {
        return other == null ? List.of(pos) : List.of(pos, other);
    }
}
