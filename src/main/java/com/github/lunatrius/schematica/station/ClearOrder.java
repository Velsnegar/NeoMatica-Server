package com.github.lunatrius.schematica.station;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;

/** Goes through all places of a schematic, one chunk after the other and from the top down, without keeping a list of them. */
final class ClearOrder {
    private final int width;
    private final int height;
    private final int length;
    private final BlockPos origin;
    private final int minChunkX;
    private final int minChunkZ;
    private final int columns;
    private final int rows;
    private int chunk;
    private int offset;

    ClearOrder(final PrintData data, final BlockPos origin) {
        this(data.getWidth(), data.getHeight(), data.getLength(), origin);
    }

    ClearOrder(final int width, final int height, final int length, final BlockPos origin) {
        this.width = width;
        this.height = height;
        this.length = length;
        this.origin = origin;
        this.minChunkX = SectionPos.blockToSectionCoord(origin.getX());
        this.minChunkZ = SectionPos.blockToSectionCoord(origin.getZ());
        this.columns = SectionPos.blockToSectionCoord(origin.getX() + width - 1) - this.minChunkX + 1;
        this.rows = SectionPos.blockToSectionCoord(origin.getZ() + length - 1) - this.minChunkZ + 1;
    }

    boolean isDone() {
        return this.chunk >= this.columns * this.rows;
    }

    /** The place in the schematic. */
    BlockPos get() {
        final int row = this.chunk / this.columns;
        final int column = row % 2 == 0 ? this.chunk % this.columns : this.columns - 1 - this.chunk % this.columns;
        final int fromX = Math.max(0, (this.minChunkX + column << 4) - this.origin.getX());
        final int fromZ = Math.max(0, (this.minChunkZ + row << 4) - this.origin.getZ());
        final int sizeX = Math.min(this.width - 1, (this.minChunkX + column << 4) + 15 - this.origin.getX()) - fromX + 1;
        final int sizeZ = Math.min(this.length - 1, (this.minChunkZ + row << 4) + 15 - this.origin.getZ()) - fromZ + 1;
        final int layer = this.offset / (sizeX * sizeZ);
        final int inLayer = this.offset % (sizeX * sizeZ);
        return new BlockPos(fromX + inLayer % sizeX, this.height - 1 - layer, fromZ + inLayer / sizeX);
    }

    void next() {
        final BlockPos now = get();
        final BlockPos at = now.offset(this.origin);
        final boolean lastX = now.getX() == this.width - 1 || (at.getX() & 15) == 15;
        final boolean lastZ = now.getZ() == this.length - 1 || (at.getZ() & 15) == 15;
        if (now.getY() == 0 && lastX && lastZ) {
            this.chunk++;
            this.offset = 0;
        } else {
            this.offset++;
        }
    }
}
