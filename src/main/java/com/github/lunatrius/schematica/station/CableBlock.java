package com.github.lunatrius.schematica.station;

import com.mojang.serialization.MapCodec;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.UnaryOperator;

/** Joins a station with its chests and sources of heat. It looks like the station it belongs to. */
public class CableBlock extends Block implements SimpleWaterloggedBlock {
    public static final MapCodec<CableBlock> CODEC = simpleCodec(CableBlock::new);
    private static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    private static final Map<Direction, EnumProperty<CableEnd>> ENDS = Util.make(new EnumMap<>(Direction.class), ends -> {
        for (final Direction direction : Direction.values()) {
            ends.put(direction, EnumProperty.create(direction.getSerializedName(), CableEnd.class));
        }
    });
    /** By the sides that are connected, one bit for each. */
    private static final VoxelShape[] SHAPES = shapes();

    public CableBlock(final Properties properties) {
        super(properties);
        BlockState state = this.stateDefinition.any().setValue(WATERLOGGED, false).setValue(StationBlock.SKIN, Skin.INDUSTRIAL);
        for (final EnumProperty<CableEnd> end : ENDS.values()) {
            state = state.setValue(end, CableEnd.NONE);
        }
        registerDefaultState(state);
    }

    private static VoxelShape[] shapes() {
        final VoxelShape[] shapes = new VoxelShape[1 << 6];
        for (int sides = 0; sides < shapes.length; sides++) {
            VoxelShape shape = box(5, 5, 5, 11, 11, 11);
            for (final Direction direction : Direction.values()) {
                if ((sides >> direction.ordinal() & 1) != 0) {
                    final int x = direction.getStepX() * 5;
                    final int y = direction.getStepY() * 5;
                    final int z = direction.getStepZ() * 5;
                    shape = Shapes.or(shape, box(Math.min(5, 5 + x), Math.min(5, 5 + y), Math.min(5, 5 + z), Math.max(11, 11 + x), Math.max(11, 11 + y), Math.max(11, 11 + z)));
                }
            }
            shapes[sides] = shape;
        }
        return shapes;
    }

    @Override
    protected MapCodec<CableBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        ENDS.values().forEach(builder::add);
        builder.add(WATERLOGGED, StationBlock.SKIN);
    }

    @Override
    protected VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context) {
        int sides = 0;
        for (final Direction direction : Direction.values()) {
            sides |= state.getValue(ENDS.get(direction)) == CableEnd.NONE ? 0 : 1 << direction.ordinal();
        }
        return SHAPES[sides];
    }

    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context) {
        final BlockState state = defaultBlockState()
                .setValue(WATERLOGGED, context.getLevel().getFluidState(context.getClickedPos()).getType() == Fluids.WATER);
        return connected(context.getLevel(), context.getClickedPos(), state);
    }

    static BlockState connected(final Level level, final BlockPos pos, final BlockState original) {
        BlockState state = original;
        for (final Direction direction : Direction.values()) {
            final BlockPos neighbour = pos.relative(direction);
            if (level.isLoaded(neighbour)) {
                state = state.setValue(ENDS.get(direction), end(level, neighbour, level.getBlockState(neighbour), direction));
            }
        }
        return state;
    }

    private static CableEnd end(final Level level, final BlockPos pos, final BlockState neighbour, final Direction direction) {
        return neighbour.getBlock() instanceof CableBlock ? CableEnd.CABLE
                : CableNetwork.connects(level, pos, neighbour, direction.getOpposite()) ? CableEnd.FLANGE : CableEnd.NONE;
    }

    @Override
    protected BlockState updateShape(final BlockState state, final Direction direction, final BlockState neighbour, final LevelAccessor accessor,
            final BlockPos pos, final BlockPos neighbourPos) {
        if (state.getValue(WATERLOGGED)) {
            accessor.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(accessor));
        }
        return accessor instanceof Level level ? state.setValue(ENDS.get(direction), end(level, neighbourPos, neighbour, direction)) : state;
    }

    @Override
    protected void onPlace(final BlockState state, final Level level, final BlockPos pos, final BlockState old, final boolean moved) {
        if (!old.is(this)) {
            Stations.networkChanged(level, pos);
        }
        super.onPlace(state, level, pos, old, moved);
    }

    @Override
    protected void onRemove(final BlockState state, final Level level, final BlockPos pos, final BlockState next, final boolean moved) {
        if (!next.is(this)) {
            Stations.networkChanged(level, pos);
        }
        super.onRemove(state, level, pos, next, moved);
    }

    /** A chest was placed or broken beside it. */
    @Override
    protected void neighborChanged(final BlockState state, final Level level, final BlockPos pos, final Block block, final BlockPos from, final boolean moved) {
        Stations.networkChanged(level, pos);
        super.neighborChanged(state, level, pos, block, from, moved);
    }

    @Override
    protected BlockState rotate(final BlockState state, final Rotation rotation) {
        return moved(state, rotation::rotate);
    }

    @Override
    protected BlockState mirror(final BlockState state, final Mirror mirror) {
        return moved(state, mirror::mirror);
    }

    /** For schematics that are turned over, which the game itself never does. */
    public static BlockState upsideDown(final BlockState state) {
        return moved(state, direction -> direction.getAxis() == Direction.Axis.Y ? direction.getOpposite() : direction);
    }

    private static BlockState moved(final BlockState original, final UnaryOperator<Direction> way) {
        BlockState state = original;
        for (final Direction direction : Direction.values()) {
            state = state.setValue(ENDS.get(way.apply(direction)), original.getValue(ENDS.get(direction)));
        }
        return state;
    }

    @Override
    protected FluidState getFluidState(final BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    protected boolean propagatesSkylightDown(final BlockState state, final BlockGetter level, final BlockPos pos) {
        return !state.getValue(WATERLOGGED);
    }
}
