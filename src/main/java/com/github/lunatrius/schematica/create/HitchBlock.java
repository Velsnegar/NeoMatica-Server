package com.github.lunatrius.schematica.create;

import com.github.lunatrius.schematica.station.CableBlock;
import com.github.lunatrius.schematica.station.Drive;
import com.github.lunatrius.schematica.station.Skin;
import com.github.lunatrius.schematica.station.StationBlock;
import com.github.lunatrius.schematica.station.WrenchUse;
import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Takes the rotation of a shaft of Create on its front, and gives it to the station or the cable at its back. */
public class HitchBlock extends DirectionalKineticBlock implements IBE<HitchBlockEntity>, Drive {
    private static final VoxelShape[] SHAPES = new VoxelShape[Direction.values().length];

    static {
        for (final Direction front : Direction.values()) {
            SHAPES[front.ordinal()] = Shapes.or(slab(front, 2, 3, 13), slab(front, 3, 13, 16), slab(front, 5, 0, 3));
        }
    }

    public HitchBlock(final Properties properties) {
        super(properties);
        registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(StationBlock.SKIN, Skin.INDUSTRIAL));
    }

    /** A box around the axis, from one distance to another behind the front. */
    private static VoxelShape slab(final Direction front, final int edge, final int from, final int to) {
        final boolean positive = front.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        final int low = positive ? 16 - to : from;
        final int high = positive ? 16 - from : to;
        return switch (front.getAxis()) {
            case X -> box(low, edge, edge, high, 16 - edge, 16 - edge);
            case Y -> box(edge, low, edge, 16 - edge, high, 16 - edge);
            case Z -> box(edge, edge, low, 16 - edge, 16 - edge, high);
        };
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(StationBlock.SKIN);
    }

    @Override
    protected VoxelShape getShape(final BlockState state, final BlockGetter level, final BlockPos pos, final CollisionContext context) {
        return SHAPES[state.getValue(FACING).ordinal()];
    }

    /** The back goes to what was clicked, unless that is a shaft. */
    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext context) {
        final Direction side = context.getClickedFace();
        final BlockPos against = context.getClickedPos().relative(side.getOpposite());
        final BlockState clicked = context.getLevel().getBlockState(against);
        final boolean station = clicked.getBlock() instanceof StationBlock || clicked.getBlock() instanceof CableBlock;
        final boolean shaft = clicked.getBlock() instanceof IRotate rotating && rotating.hasShaftTowards(context.getLevel(), against, clicked, side);
        final Direction preferred = station ? null : getPreferredFacing(context);
        return defaultBlockState().setValue(FACING, shaft ? side.getOpposite() : preferred != null ? preferred : side);
    }

    /** Create would put it straight into the inventory. It drops like a station and a cable do. */
    @Override
    public InteractionResult onSneakWrenched(final BlockState state, final UseOnContext context) {
        if (context.getLevel() instanceof ServerLevel level && context.getPlayer() != null) {
            WrenchUse.takeOff(level, context.getClickedPos(), state, context.getPlayer());
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    @Override
    public boolean hasShaftTowards(final LevelReader level, final BlockPos pos, final BlockState state, final Direction face) {
        return face == state.getValue(FACING);
    }

    @Override
    public Direction.Axis getRotationAxis(final BlockState state) {
        return state.getValue(FACING).getAxis();
    }

    @Override
    public SpeedLevel getMinimumRequiredSpeedLevel() {
        return SpeedLevel.MEDIUM;
    }

    @Override
    protected boolean areStatesKineticallyEquivalent(final BlockState old, final BlockState state) {
        return super.areStatesKineticallyEquivalent(old, state) && old.getValue(FACING) == state.getValue(FACING);
    }

    @Override
    public void onPlace(final BlockState state, final Level level, final BlockPos pos, final BlockState old, final boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!old.is(this) || old.getValue(FACING) != state.getValue(FACING)) {
            Drive.changed(level, pos);
        }
    }

    @Override
    public void onRemove(final BlockState state, final Level level, final BlockPos pos, final BlockState next, final boolean moved) {
        super.onRemove(state, level, pos, next, moved);
        if (!next.is(this)) {
            Drive.changed(level, pos);
        }
    }

    @Override
    public Class<HitchBlockEntity> getBlockEntityClass() {
        return HitchBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends HitchBlockEntity> getBlockEntityType() {
        return CreateSupport.HITCH_ENTITY.get();
    }

    // For the station

    @Override
    public boolean hasPlug(final BlockState state, final Direction side) {
        return side == state.getValue(FACING).getOpposite();
    }

    @Override
    public boolean isTurning(final Level level, final BlockPos pos) {
        return level.getBlockEntity(pos) instanceof HitchBlockEntity hitch && hitch.getSpeed() != 0 && hitch.isSpeedRequirementFulfilled();
    }

    @Override
    public void setLoad(final Level level, final BlockPos pos, final int upgrade) {
        if (level.getBlockEntity(pos) instanceof HitchBlockEntity hitch) {
            hitch.setLoad(upgrade);
        }
    }
}
