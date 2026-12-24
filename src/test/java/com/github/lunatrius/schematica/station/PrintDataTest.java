package com.github.lunatrius.schematica.station;

import com.github.lunatrius.schematica.schematic.PrintRules;
import com.github.lunatrius.schematica.schematic.Schematic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrintDataTest {
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();

    @Test
    void keepsEveryBlockAndOnlyThoseWanted() throws IOException {
        final BlockState[] states = { STONE, Blocks.AIR.defaultBlockState(), Blocks.OAK_STAIRS.defaultBlockState(), Blocks.WATER.defaultBlockState(), Blocks.SAND.defaultBlockState() };
        final Random random = new Random(1);
        final Schematic schematic = new Schematic(23, 9, 31);
        for (final BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 22, 8, 30)) {
            schematic.setBlockState(pos, states[random.nextInt(states.length)]);
        }
        final PrintData data = PrintData.decode(PrintData.encode(schematic, (pos, state) -> !state.is(Blocks.SAND)), 100_000);
        for (final BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 22, 8, 30)) {
            final BlockState expected = schematic.getBlockState(pos);
            assertEquals(expected.is(Blocks.SAND) ? Blocks.STRUCTURE_VOID.defaultBlockState() : expected, data.getBlockState(pos));
            assertEquals(pos, data.position(data.index(pos.getX(), pos.getY(), pos.getZ())));
        }
    }

    @Test
    void refusesWhatIsTooLargeOrBroken() throws IOException {
        final byte[] good = PrintData.encode(new Schematic(20, 20, 20), (pos, state) -> true);
        assertThrows(IOException.class, () -> PrintData.decode(good, 7999));
        PrintData.decode(good, 8000);
        assertThrows(IOException.class, () -> PrintData.decode(Arrays.copyOf(good, good.length / 2), 8000));
        assertThrows(IOException.class, () -> PrintData.decode(new byte[100], 8000));
        final Random random = new Random(2);
        for (int i = 0; i < 300; i++) {
            final byte[] bad = good.clone();
            bad[random.nextInt(bad.length)] ^= (byte) (1 + random.nextInt(255));
            try {
                PrintData.decode(bad, 8000);
            } catch (final IOException e) {
                // The only thing that may be thrown.
            }
        }
    }

    @Test
    void signsKeepTextButNoActions() throws IOException {
        final Schematic schematic = new Schematic(2, 1, 1);
        schematic.setBlockState(BlockPos.ZERO, Blocks.OAK_SIGN.defaultBlockState());
        schematic.setBlockState(new BlockPos(1, 0, 0), Blocks.CHEST.defaultBlockState());
        final CompoundTag sign = new CompoundTag();
        final CompoundTag front = new CompoundTag();
        final ListTag lines = new ListTag();
        lines.add(StringTag.valueOf("{\"text\":\"hello\",\"clickEvent\":{\"action\":\"run_command\",\"value\":\"/op me\"},\"extra\":[{\"selector\":\"@a\"}]}"));
        front.put("messages", lines);
        sign.put("front_text", front);
        schematic.setBlockEntity(BlockPos.ZERO, sign);
        final CompoundTag chest = new CompoundTag();
        chest.put("Items", new ListTag());
        schematic.setBlockEntity(new BlockPos(1, 0, 0), chest);
        final PrintData data = PrintData.decode(PrintData.encode(schematic, (pos, state) -> true), 10);
        final CompoundTag result = data.getSign(0);
        assertNotNull(result);
        assertTrue(result.toString().contains("hello"));
        assertFalse(result.toString().contains("op me"));
        assertFalse(result.toString().contains("selector"));
        assertEquals(null, data.getSign(1));
    }

    @Test
    void signsCannotUnfoldOrGrow() {
        String bomb = "{\"text\":\"a\"}";
        for (int i = 0; i < 12; i++) {
            bomb = "{\"translate\":\"%1$s%1$s\",\"with\":[" + bomb + "]}";
        }
        final CompoundTag side = new CompoundTag();
        final ListTag lines = new ListTag();
        for (final String line : new String[] { bomb, "\"" + "x".repeat(60000) + "\"", "[".repeat(900) + "]".repeat(900), "{\"text\":\"ok\",\"color\":\"red\",\"bold\":true}", "\"fifth\"" }) {
            lines.add(StringTag.valueOf(line));
        }
        side.put("messages", lines);
        side.putString("color", "c".repeat(60000));
        side.putString("junk", "j".repeat(60000));
        final CompoundTag clean = SignText.onlyText(side);
        final ListTag result = clean.getList("messages", 8);
        assertEquals(4, result.size());
        assertEquals("{\"translate\":\"%1$s%1$s\"}", result.getString(0));
        assertEquals("\"\"", result.getString(1));
        assertTrue(result.getString(2).length() < 100);
        assertEquals("{\"text\":\"ok\",\"color\":\"red\",\"bold\":true}", result.getString(3));
        assertTrue(clean.toString().length() < 400);
    }

    @Test
    void printsFromBelowWithSupportedBlocksAfterwardsAndLiquidsLast() throws IOException {
        final Schematic schematic = new Schematic(40, 3, 20);
        for (final BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 39, 2, 19)) {
            schematic.setBlockState(pos, STONE);
        }
        final BlockPos door = new BlockPos(5, 1, 5);
        schematic.setBlockState(door, Blocks.OAK_DOOR.defaultBlockState());
        schematic.setBlockState(door.above(), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        schematic.setBlockState(new BlockPos(0, 0, 0), Blocks.WATER.defaultBlockState());
        schematic.setBlockState(new BlockPos(1, 0, 0), Blocks.TORCH.defaultBlockState());
        schematic.setBlockState(new BlockPos(2, 0, 0), Blocks.SAND.defaultBlockState());
        final BlockState foot = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST);
        schematic.setBlockState(new BlockPos(3, 2, 0), foot);
        schematic.setBlockState(new BlockPos(4, 2, 0), foot.setValue(BedBlock.PART, BedPart.HEAD));
        final PrintData data = PrintData.decode(PrintData.encode(schematic, (pos, state) -> true), 10_000);
        final int[] order = PrintOrder.compute(data, new BlockPos(-7, 60, 100));

        assertEquals(40 * 3 * 20 - 2, order.length); // without the second halves
        assertEquals(order.length, Arrays.stream(order).distinct().count());
        final List<Block> blocks = new ArrayList<>();
        int height = 0;
        for (final int index : order) {
            final BlockState state = data.getBlockState(index);
            if (state == STONE || state.is(Blocks.SAND)) {
                assertTrue(data.position(index).getY() >= height);
                height = data.position(index).getY();
            } else {
                blocks.add(state.getBlock());
            }
        }
        assertEquals(List.of(Blocks.TORCH, Blocks.OAK_DOOR, Blocks.RED_BED, Blocks.WATER), blocks);
        assertTrue(data.getBlockState(order[40 * 20 - 3]).is(Blocks.SAND), "sand comes at the end of its layer");
        assertTrue(data.getBlockState(order[order.length - 1]).is(Blocks.WATER));
        assertArrayEquals(order, PrintOrder.compute(data, new BlockPos(-7, 60, 100)));
    }

    @Test
    void givesNothingAwayForFree() {
        assertEquals(0, StationRules.withoutExtras(((CropBlock) Blocks.WHEAT).getStateForAge(7)).getValue(CropBlock.AGE));
        assertEquals(0, StationRules.withoutExtras(Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(RespawnAnchorBlock.CHARGE, 4)).getValue(RespawnAnchorBlock.CHARGE));
        assertEquals(Blocks.CAULDRON.defaultBlockState(), StationRules.withoutExtras(Blocks.LAVA_CAULDRON.defaultBlockState()));
        assertEquals(Blocks.LAVA.defaultBlockState(), StationRules.withoutExtras(Blocks.LAVA.defaultBlockState()));
        assertEquals(Map.of(Items.LAVA_BUCKET, 1), StationRules.cost(Blocks.LAVA.defaultBlockState()));
        final BlockState wet = Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
        final BlockState air = Blocks.AIR.defaultBlockState();
        assertEquals(Map.of(Items.STONE_SLAB, 1, Items.WATER_BUCKET, 1), StationRules.cost(wet, air));
        assertEquals(Map.of(Items.STONE_SLAB, 1), StationRules.cost(wet, Blocks.WATER.defaultBlockState()));
        assertEquals(Map.of(Items.STONE_SLAB, 1), StationRules.cost(Blocks.STONE_SLAB.defaultBlockState(), air));
        assertEquals(Map.of(Items.WATER_BUCKET, 1), StationRules.cost(Blocks.WATER.defaultBlockState(), air));
        assertEquals(Map.of(Items.KELP, 1, Items.WATER_BUCKET, 1), StationRules.cost(Blocks.KELP.defaultBlockState(), air));
        assertTrue(StationRules.cost(Blocks.BUBBLE_COLUMN.defaultBlockState(), air).isEmpty());
        assertEquals(Items.BUCKET, StationRules.remainder(Items.LAVA_BUCKET).getItem());
        assertEquals(Items.BUCKET, StationRules.remainder(Items.POWDER_SNOW_BUCKET).getItem());
        assertTrue(StationRules.remainder(Items.STONE).isEmpty());
        assertTrue(StationRules.cost(Blocks.FIRE.defaultBlockState()).isEmpty());
        assertTrue(PrintRules.standsAlone(STONE));
        assertFalse(PrintRules.standsAlone(Blocks.RAIL.defaultBlockState()));
    }

    @Test
    void burningOneItemLeavesTheBucket() {
        final List<ItemStack> dropped = new ArrayList<>();
        assertEquals(Items.BUCKET, StationFuel.useOne(new ItemStack(Items.LAVA_BUCKET), dropped::add).getItem());
        final ItemStack coal = StationFuel.useOne(new ItemStack(Items.COAL, 3), dropped::add);
        assertEquals(2, coal.getCount());
        assertTrue(StationFuel.useOne(new ItemStack(Items.COAL), dropped::add).isEmpty());
        assertTrue(dropped.isEmpty());
    }
}
