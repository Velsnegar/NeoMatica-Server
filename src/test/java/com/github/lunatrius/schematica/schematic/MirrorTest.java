package com.github.lunatrius.schematica.schematic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

class MirrorTest {
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();

    private static VoxelShape shape(final BlockState state) {
        return state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    private static VoxelShape inMirror(final VoxelShape shape, final Direction.Axis axis) {
        VoxelShape result = Shapes.empty();
        for (final AABB b : shape.toAabbs()) {
            result = Shapes.or(result, switch (axis) {
                case X -> Shapes.box(1 - b.maxX, b.minY, b.minZ, 1 - b.minX, b.maxY, b.maxZ);
                case Y -> Shapes.box(b.minX, 1 - b.maxY, b.minZ, b.maxX, 1 - b.minY, b.maxZ);
                case Z -> Shapes.box(b.minX, b.minY, 1 - b.maxZ, b.maxX, b.maxY, 1 - b.minZ);
            });
        }
        return result;
    }

    private static boolean same(final VoxelShape a, final VoxelShape b) {
        return !Shapes.joinIsNotEmpty(a, b, BooleanOp.NOT_SAME);
    }

    /** Every block of the game that has a mirrored version gets it. */
    @Test
    void allBlocksHaveTheMirroredShape() {
        for (final Direction.Axis axis : Direction.Axis.values()) {
            final Set<String> wrong = new TreeSet<>();
            for (final Block block : BuiltInRegistries.BLOCK) {
                // The first stand a little beside the centre, depending on the position. Petals fill the ground clockwise only.
                if (block.defaultBlockState().hasOffsetFunction() || block instanceof PinkPetalsBlock) {
                    continue;
                }
                // A bell on the ground becomes one on the ceiling, which has another frame. Fire is always upright.
                if (axis == Direction.Axis.Y && (block instanceof BellBlock || block instanceof FireBlock)) {
                    continue;
                }
                for (final BlockState state : block.getStateDefinition().getPossibleStates()) {
                    final VoxelShape wanted = inMirror(shape(state), axis);
                    if (!same(shape(MirroredState.of(state, axis)), wanted)
                            && block.getStateDefinition().getPossibleStates().stream().anyMatch(other -> same(shape(other), wanted))) {
                        wrong.add(BuiltInRegistries.BLOCK.getKey(block).getPath());
                    }
                }
            }
            System.out.println("mirrored shape differs " + axis + " " + wrong);
            assertEquals(Set.of(), wrong, axis.getName());
        }
    }

    @Test
    void twiceIsTheOriginal() {
        for (final Block block : BuiltInRegistries.BLOCK) {
            for (final BlockState state : block.getStateDefinition().getPossibleStates()) {
                for (final Direction.Axis axis : Direction.Axis.values()) {
                    final boolean oneWay = axis == Direction.Axis.Y && (block instanceof BaseRailBlock || block instanceof VineBlock);
                    if (!oneWay) {
                        assertSame(state, MirroredState.of(MirroredState.of(state, axis), axis), () -> axis + " " + state);
                    }
                }
            }
        }
    }

    @Test
    void redstoneAndOthersUpsideDown() {
        check(Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR), LeverBlock.FACE, AttachFace.CEILING);
        check(Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.UP), ObserverBlock.FACING, Direction.DOWN);
        check(Blocks.PISTON_HEAD.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP), BlockStateProperties.FACING, Direction.DOWN);
        check(Blocks.HOPPER.defaultBlockState(), HopperBlock.FACING, Direction.DOWN);
        check(Blocks.LANTERN.defaultBlockState(), LanternBlock.HANGING, true);
        check(Blocks.BELL.defaultBlockState(), BellBlock.ATTACHMENT, BellAttachType.CEILING);
        check(Blocks.POINTED_DRIPSTONE.defaultBlockState(), PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN);
        check(Blocks.OAK_DOOR.defaultBlockState(), DoorBlock.HALF, DoubleBlockHalf.UPPER);
        check(Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE), SlabBlock.TYPE, SlabType.DOUBLE);
    }

    private static <T extends Comparable<T>> void check(final BlockState state, final Property<T> property, final T wanted) {
        assertEquals(wanted, MirroredState.of(state, Direction.Axis.Y).getValue(property), state.toString());
    }

    /** All blocks at random, so that every order of mirroring and turning is compared with the direct way. */
    @Test
    void mirroringAndTurningFitTogether() {
        final Random random = new Random(3);
        final var states = BuiltInRegistries.BLOCK.stream().filter(block -> !(block instanceof SkullBlock) && !block.defaultBlockState().isAir()).toList();
        for (final int[] size : new int[][] { { 4, 3, 5 }, { 5, 4, 2 }, { 1, 1, 1 }, { 6, 2, 6 } }) {
            final Schematic s = new Schematic(size[0], size[1], size[2]);
            for (final BlockPos pos : BlockPos.betweenClosed(0, 0, 0, size[0] - 1, size[1] - 1, size[2] - 1)) {
                final var possible = states.get(random.nextInt(states.size())).getStateDefinition().getPossibleStates();
                s.setBlockState(pos, possible.get(random.nextInt(possible.size())));
            }
            final Schematic x = SchematicTransform.mirror(s, Direction.Axis.X);
            final Schematic z = SchematicTransform.mirror(s, Direction.Axis.Z);
            SchematicReaderTest.assertSame(s, SchematicTransform.mirror(x, Direction.Axis.X));
            SchematicReaderTest.assertSame(s, SchematicTransform.mirror(z, Direction.Axis.Z));
            SchematicReaderTest.assertSame(SchematicTransform.mirror(x, Direction.Axis.Z), SchematicTransform.mirror(z, Direction.Axis.X));
            // Both at once is half a turn, and turning exchanges the axes.
            SchematicReaderTest.assertSame(SchematicTransform.rotate(SchematicTransform.rotate(s)), SchematicTransform.mirror(x, Direction.Axis.Z));
            SchematicReaderTest.assertSame(SchematicTransform.rotate(x), SchematicTransform.mirror(SchematicTransform.rotate(s), Direction.Axis.Z));
        }
    }

    @Test
    void leavesOutOnlyWhatLosesItsSupport() {
        final Schematic s = new Schematic(9, 5, 1);
        for (int x = 0; x < 9; x++) {
            s.setBlockState(new BlockPos(x, 1, 0), STONE);
        }
        s.setBlockState(new BlockPos(0, 2, 0), Blocks.TORCH.defaultBlockState());        // would hang in the air
        s.setBlockState(new BlockPos(1, 2, 0), Blocks.WHITE_CARPET.defaultBlockState());
        s.setBlockState(new BlockPos(1, 3, 0), STONE);                                    // stands on this then
        s.setBlockState(new BlockPos(2, 2, 0), Blocks.CHEST.defaultBlockState());
        s.setBlockState(new BlockPos(3, 2, 0), Blocks.LANTERN.defaultBlockState());
        s.setBlockState(new BlockPos(4, 2, 0), Blocks.OAK_DOOR.defaultBlockState());
        s.setBlockState(new BlockPos(4, 3, 0), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        s.setBlockState(new BlockPos(5, 2, 0), Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
        s.setBlockState(new BlockPos(6, 4, 0), Blocks.TORCH.defaultBlockState());         // floats already
        s.setBlockState(new BlockPos(7, 0, 0), Blocks.TORCH.defaultBlockState());         // stood on something outside
        s.setBlockState(new BlockPos(8, 2, 0), Blocks.CACTUS.defaultBlockState());
        final CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:chest");
        tag.putString("CustomName", "kept");
        s.setBlockEntity(new BlockPos(2, 2, 0), tag);

        final Schematic down = SchematicTransform.mirror(s, Direction.Axis.Y);
        assertEquals(s.getSize(), down.getSize());
        assertTrue(down.getBlockState(new BlockPos(0, 2, 0)).isAir());
        assertTrue(down.getBlockState(new BlockPos(1, 2, 0)).is(Blocks.WHITE_CARPET));
        assertTrue(down.getBlockState(new BlockPos(2, 2, 0)).is(Blocks.CHEST));
        assertEquals("kept", down.getBlockEntities().get(new BlockPos(2, 2, 0)).getString("CustomName"));
        assertTrue(down.getBlockState(new BlockPos(3, 2, 0)).getValue(LanternBlock.HANGING));
        assertTrue(down.getBlockState(new BlockPos(4, 2, 0)).isAir() && down.getBlockState(new BlockPos(4, 1, 0)).isAir());
        assertEquals(AttachFace.CEILING, down.getBlockState(new BlockPos(5, 2, 0)).getValue(LeverBlock.FACE));
        assertTrue(down.getBlockState(new BlockPos(6, 0, 0)).is(Blocks.TORCH));
        assertTrue(down.getBlockState(new BlockPos(7, 4, 0)).is(Blocks.TORCH));
        assertTrue(down.getBlockState(new BlockPos(7, 3, 0)).is(Blocks.STONE));
    }

    @Test
    void entitiesStayInside() {
        final Schematic s = new Schematic(3, 4, 3);
        s.addEntity(entity("minecraft:armor_stand", 1));
        final CompoundTag frame = entity("minecraft:item_frame", 0.03);
        frame.putInt("TileX", 0);
        frame.putByte("Facing", (byte) Direction.UP.get3DDataValue());
        s.addEntity(frame);
        final Schematic down = SchematicTransform.mirror(s, Direction.Axis.Y);
        assertEquals(4 - 1 - 1.975, y(down, 0), 1.0E-5);
        assertEquals(3.97, y(down, 1), 1.0E-5);
        assertEquals(Direction.DOWN.get3DDataValue(), down.getEntities().get(1).getByte("Facing"));
    }

    private static double y(final Schematic s, final int entity) {
        return s.getEntities().get(entity).getList("Pos", Tag.TAG_DOUBLE).getDouble(1);
    }

    private static CompoundTag entity(final String id, final double y) {
        final CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        final ListTag pos = new ListTag();
        pos.add(DoubleTag.valueOf(1.5));
        pos.add(DoubleTag.valueOf(y));
        pos.add(DoubleTag.valueOf(1.5));
        tag.put("Pos", pos);
        return tag;
    }
}
