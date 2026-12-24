package com.github.lunatrius.schematica.schematic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.RedstoneWallTorchBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** What a block costs, and how close a placed block is to the one wanted. */
public final class PrintRules {
    /** Changed by the world itself (growth, redstone, liquids...), so a player cannot place them. */
    private static final Set<String> UNCONTROLLED = Set.of(
            "powered", "lit", "waterlogged", "age", "moisture", "power", "level", "extended", "triggered", "occupied", "stage",
            "enabled", "has_book", "has_record", "crafting", "attached", "disarmed", "bottom", "locked", "shape", "honey_level",
            "charges", "dusted", "berries", "bloom", "shrieking", "can_summon", "sculk_sensor_phase", "thickness", "unstable",
            "ominous", "trial_spawner_state", "vault_state", "bites", "tilt", "eye", "hatch", "leaves", "signal_fire",
            "has_bottle_0", "has_bottle_1", "has_bottle_2");
    /** Fixed when the block is placed; a mistake here can only be mended by breaking the block. */
    private static final Set<String> ORIENTATION = Set.of(
            "facing", "axis", "half", "face", "rotation", "hanging", "orientation", "vertical_direction", "hinge", "attachment", "part", "type");
    private static final List<IntegerProperty> AMOUNTS = List.of(BlockStateProperties.CANDLES, BlockStateProperties.LAYERS,
            BlockStateProperties.PICKLES, BlockStateProperties.EGGS, BlockStateProperties.FLOWER_AMOUNT);
    private static final Map<BlockState, Map<Item, Integer>> COSTS = new ConcurrentHashMap<>();
    private static final Map<BlockState, Boolean> ALONE = new ConcurrentHashMap<>();

    private PrintRules() {}

    /** The block to place for this one: farmland and paths are made from dirt afterwards. */
    public static BlockState target(final BlockState state) {
        return state.is(Blocks.FARMLAND) || state.is(Blocks.DIRT_PATH) ? Blocks.DIRT.defaultBlockState() : state;
    }

    /** The items used up, or nothing for blocks that have no item or that come with another block. */
    public static Map<Item, Integer> cost(final BlockState original) {
        return COSTS.computeIfAbsent(original, PrintRules::computeCost);
    }

    private static Map<Item, Integer> computeCost(final BlockState original) {
        final BlockState state = target(original);
        if (state.isAir() || state.getBlock() instanceof LiquidBlock
                || state.getOptionalValue(BlockStateProperties.DOUBLE_BLOCK_HALF).orElse(null) == DoubleBlockHalf.UPPER
                || state.getOptionalValue(BlockStateProperties.BED_PART).orElse(null) == BedPart.HEAD) {
            return Map.of();
        }
        if (state.getBlock() instanceof FlowerPotBlock pot && pot.getPotted() != Blocks.AIR) {
            return Map.of(Items.FLOWER_POT, 1, pot.getPotted().asItem(), 1);
        }
        final Item item = state.getBlock().asItem();
        if (item == Items.AIR) {
            return Map.of();
        }
        int count = 1;
        if (state.getOptionalValue(BlockStateProperties.SLAB_TYPE).orElse(null) == SlabType.DOUBLE) {
            count = 2;
        }
        for (final IntegerProperty amount : AMOUNTS) {
            count = Math.max(count, state.getOptionalValue(amount).orElse(1));
        }
        if (state.getBlock() instanceof VineBlock || state.getBlock() instanceof MultifaceBlock) {
            count = Math.max(1, (int) PipeBlock.PROPERTY_BY_DIRECTION.values().stream().filter(face -> state.getOptionalValue(face).orElse(false)).count());
        }
        return Map.of(item, count);
    }

    /** Whether the block can stand in the air by itself, unlike torches, rails or plants. */
    public static boolean standsAlone(final BlockState state) {
        return ALONE.computeIfAbsent(state, key -> {
            try {
                return key.canSurvive(NeighbourConnections.view(new Schematic(1, 1, 1), () -> {}), BlockPos.ZERO);
            } catch (final RuntimeException e) {
                return true; // a block of a mod that needs a real world to tell
            }
        });
    }

    /** The half that comes with the other one, and costs nothing. */
    public static boolean isSecondHalf(final BlockState state) {
        return state.getOptionalValue(BlockStateProperties.DOUBLE_BLOCK_HALF).orElse(null) == DoubleBlockHalf.UPPER
                || state.getOptionalValue(BlockStateProperties.BED_PART).orElse(null) == BedPart.HEAD;
    }

    /** Where the other half of a door, tall plant or bed is, or null for other blocks. */
    @Nullable
    public static BlockPos otherHalf(final BlockPos pos, final BlockState state) {
        final DoubleBlockHalf half = state.getOptionalValue(BlockStateProperties.DOUBLE_BLOCK_HALF).orElse(null);
        if (half != null) {
            return pos.relative(half.getDirectionToOther());
        }
        final BedPart part = state.getOptionalValue(BlockStateProperties.BED_PART).orElse(null);
        final Direction facing = state.getOptionalValue(BlockStateProperties.HORIZONTAL_FACING).orElse(null);
        return part == null || facing == null ? null : pos.relative(part == BedPart.FOOT ? facing : facing.getOpposite());
    }

    /** The side on which a lantern, button, wall torch or the like holds on, or null for blocks that stand by themselves. */
    @Nullable
    public static Direction support(final BlockState state) {
        if (state.getOptionalValue(BlockStateProperties.HANGING).orElse(false)) {
            return Direction.UP;
        }
        final Direction facing = state.getOptionalValue(BlockStateProperties.HORIZONTAL_FACING).orElse(null);
        final AttachFace face = state.getOptionalValue(BlockStateProperties.ATTACH_FACE).orElse(null);
        if (face != null && facing != null) {
            return switch (face) {
                case CEILING -> Direction.UP;
                case FLOOR -> Direction.DOWN;
                case WALL -> facing.getOpposite();
            };
        }
        final Block block = state.getBlock();
        final boolean onWall = block instanceof WallTorchBlock || block instanceof RedstoneWallTorchBlock || block instanceof LadderBlock
                || block instanceof WallSignBlock || block instanceof WallBannerBlock;
        return onWall && facing != null ? facing.getOpposite() : null;
    }

    /** How many steps are left from one state of a block to another; 0 means as good as a player can do. */
    public static int distance(final BlockState expected, final BlockState actual) {
        if (!expected.is(actual.getBlock())) {
            return Integer.MAX_VALUE;
        }
        int distance = 0;
        for (final Property<?> property : expected.getProperties()) {
            if (!expected.getValue(property).equals(actual.getValue(property)) && matters(expected, property)) {
                distance += property instanceof IntegerProperty number ? Math.abs(expected.getValue(number) - actual.getValue(number)) : 1;
            }
        }
        return distance;
    }

    /** Whether the block was put down the wrong way, so that no further click can make it right. */
    public static boolean isMisplaced(final BlockState expected, final BlockState actual) {
        for (final Property<?> property : expected.getProperties()) {
            if (ORIENTATION.contains(property.getName()) && matters(expected, property)
                    && !expected.getValue(property).equals(actual.getValue(property))
                    && expected.getOptionalValue(BlockStateProperties.SLAB_TYPE).orElse(null) != SlabType.DOUBLE) {
                return true;
            }
        }
        return false;
    }

    private static boolean matters(final BlockState state, final Property<?> property) {
        if (BlockComparison.isDerived(state, property)) {
            return false;
        }
        if (property == BlockStateProperties.POWERED && state.getBlock() instanceof LeverBlock) {
            return true;
        }
        if (property == BlockStateProperties.CHEST_TYPE || property == BlockStateProperties.OPEN && state.getBlock() instanceof BarrelBlock) {
            return false;
        }
        return !UNCONTROLLED.contains(property.getName());
    }
}
