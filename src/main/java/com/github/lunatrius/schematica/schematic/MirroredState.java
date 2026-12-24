package com.github.lunatrius.schematica.schematic;

import com.github.lunatrius.schematica.station.CableBlock;
import net.minecraft.core.Direction;
import net.minecraft.core.FrontAndTop;
import net.minecraft.world.level.block.ChorusPlantBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.StairsShape;

/** What a block looks like in a mirror. The game only knows the two horizontal axes, and gets some blocks wrong. */
final class MirroredState {
    private MirroredState() {}

    static BlockState of(final BlockState state, final Direction.Axis axis) {
        if (axis == Direction.Axis.Y) {
            return upsideDown(state);
        }
        final boolean x = axis == Direction.Axis.X;
        final Mirror mirror = x ? Mirror.FRONT_BACK : Mirror.LEFT_RIGHT;
        if (state.getBlock() instanceof StairBlock) {
            // The game leaves most corners as they are.
            return state.setValue(StairBlock.FACING, mirror.mirror(state.getValue(StairBlock.FACING)))
                    .setValue(StairBlock.SHAPE, switch (state.getValue(StairBlock.SHAPE)) {
                        case STRAIGHT -> StairsShape.STRAIGHT;
                        case INNER_LEFT -> StairsShape.INNER_RIGHT;
                        case INNER_RIGHT -> StairsShape.INNER_LEFT;
                        case OUTER_LEFT -> StairsShape.OUTER_RIGHT;
                        case OUTER_RIGHT -> StairsShape.OUTER_LEFT;
                    });
        }
        if (state.getBlock() instanceof ChorusPlantBlock || state.getBlock() instanceof FireBlock) {
            return x ? exchange(state, BlockStateProperties.WEST, BlockStateProperties.EAST)
                    : exchange(state, BlockStateProperties.NORTH, BlockStateProperties.SOUTH);
        }
        final BlockState result = state.mirror(mirror);
        // Anvils, for example, can be turned but not mirrored.
        if (result == state && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return state.setValue(BlockStateProperties.HORIZONTAL_FACING, mirror.mirror(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
        }
        return result;
    }

    /** Blocks that cannot be upside down stay upright. */
    private static BlockState upsideDown(final BlockState state) {
        if (state.getBlock() instanceof CableBlock) {
            return CableBlock.upsideDown(state);
        }
        BlockState result = state;
        if (state.hasProperty(BlockStateProperties.UP) && state.hasProperty(BlockStateProperties.DOWN)) {
            result = exchange(state, BlockStateProperties.UP, BlockStateProperties.DOWN);
        } else if (state.getBlock() instanceof VineBlock) {
            result = state.setValue(VineBlock.UP, false); // there are none on the ground
        }
        for (final Property<?> property : state.getProperties()) {
            result = turnOver(result, property);
        }
        return result;
    }

    private static <T extends Comparable<T>> BlockState turnOver(final BlockState state, final Property<T> property) {
        final Comparable<?> value = state.getValue(property);
        final Comparable<?> opposite = property == BlockStateProperties.HANGING ? Boolean.valueOf(value != Boolean.TRUE) : opposite(value);
        for (final T possible : property.getPossibleValues()) {
            if (possible.equals(opposite)) {
                return state.setValue(property, possible);
            }
        }
        return state;
    }

    private static Comparable<?> opposite(final Comparable<?> value) {
        return switch (value) {
            case final Direction direction when direction.getAxis() == Direction.Axis.Y -> direction.getOpposite();
            case final Half half -> half == Half.TOP ? Half.BOTTOM : Half.TOP;
            case final DoubleBlockHalf half -> half.getOtherHalf();
            case final SlabType type -> type == SlabType.TOP ? SlabType.BOTTOM : type == SlabType.BOTTOM ? SlabType.TOP : type;
            case final AttachFace face -> face == AttachFace.FLOOR ? AttachFace.CEILING : face == AttachFace.CEILING ? AttachFace.FLOOR : face;
            case final BellAttachType type -> type == BellAttachType.FLOOR ? BellAttachType.CEILING
                    : type == BellAttachType.CEILING ? BellAttachType.FLOOR : type;
            case final FrontAndTop both when both.front().getAxis() == Direction.Axis.Y -> FrontAndTop.fromFrontAndTop(both.front().getOpposite(), both.top());
            // The next rail is one lower now, where that one climbs instead.
            case final RailShape shape when shape.isAscending() -> shape == RailShape.ASCENDING_EAST || shape == RailShape.ASCENDING_WEST
                    ? RailShape.EAST_WEST : RailShape.NORTH_SOUTH;
            default -> value;
        };
    }

    private static <T extends Comparable<T>> BlockState exchange(final BlockState state, final Property<T> a, final Property<T> b) {
        return state.setValue(a, state.getValue(b)).setValue(b, state.getValue(a));
    }
}
