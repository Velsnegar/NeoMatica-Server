package com.github.lunatrius.schematica.station;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClearOrderTest {
    @Test
    void visitsEveryPlaceOnceAndFromTheTop() {
        for (final BlockPos origin : new BlockPos[] { BlockPos.ZERO, new BlockPos(-37, -60, 13), new BlockPos(15, 3, -16) }) {
            for (final int[] size : new int[][] { { 1, 1, 1 }, { 40, 3, 21 }, { 16, 2, 16 }, { 1, 5, 33 } }) {
                final Set<BlockPos> seen = new HashSet<>();
                BlockPos last = null;
                for (final ClearOrder order = new ClearOrder(size[0], size[1], size[2], origin); !order.isDone(); order.next()) {
                    final BlockPos pos = order.get();
                    assertTrue(pos.getX() >= 0 && pos.getY() >= 0 && pos.getZ() >= 0 && pos.getX() < size[0] && pos.getY() < size[1] && pos.getZ() < size[2], pos.toString());
                    assertTrue(seen.add(pos), "twice " + pos);
                    final boolean sameChunk = last != null && chunk(last, origin) == chunk(pos, origin);
                    assertTrue(!sameChunk || pos.getY() <= last.getY());
                    last = pos;
                }
                assertEquals(size[0] * size[1] * size[2], seen.size());
            }
        }
    }

    private static long chunk(final BlockPos pos, final BlockPos origin) {
        return net.minecraft.world.level.ChunkPos.asLong(pos.offset(origin));
    }
}
