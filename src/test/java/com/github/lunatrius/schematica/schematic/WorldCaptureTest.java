package com.github.lunatrius.schematica.schematic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WorldCaptureTest {
    /** The area begins and ends in the middle of sections, on both sides of zero. */
    @Test
    void takesExactlyTheAreaOutOfWholeSections() {
        final BoundingBox box = new BoundingBox(-21, -5, -3, 18, 20, 30);
        final BlockState[] kinds = { Blocks.AIR.defaultBlockState(), Blocks.STONE.defaultBlockState(), Blocks.OAK_STAIRS.defaultBlockState(), Blocks.WATER.defaultBlockState() };
        final WorldCapture.Snapshot snapshot = new WorldCapture.Snapshot(box, "Tester");
        for (int x = -2; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    final PalettedContainer<BlockState> section = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, kinds[0], PalettedContainer.Strategy.SECTION_STATES);
                    for (int i = 0; i < 4096; i++) {
                        final int inX = i & 15;
                        final int inY = i >> 8;
                        final int inZ = i >> 4 & 15;
                        section.set(inX, inY, inZ, kinds[kind((x << 4) + inX, (y << 4) + inY, (z << 4) + inZ)]);
                    }
                    snapshot.sections.put(SectionPos.of(x, y, z), section);
                }
            }
        }

        final Schematic schematic = snapshot.toSchematic();

        assertEquals("Tester", schematic.getAuthor());
        assertEquals(new BlockPos(40, 26, 34), new BlockPos(schematic.getSize()));
        for (final BlockPos pos : BlockPos.betweenClosed(0, 0, 0, 39, 25, 33)) {
            assertEquals(kinds[kind(pos.getX() - 21, pos.getY() - 5, pos.getZ() - 3)], schematic.getBlockState(pos), pos::toShortString);
        }
    }

    /** Sections with nothing but air are left out. */
    @Test
    void missingSectionsAreAir() {
        assertEquals(0, new WorldCapture.Snapshot(new BoundingBox(0, 0, 0, 20, 20, 20), "").toSchematic().countBlocks());
    }

    private static int kind(final int x, final int y, final int z) {
        return new Random(x * 31L * 31 + y * 31L + z).nextInt(1000) % 4;
    }
}
