package com.github.lunatrius.schematica.schematic;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * A block of the world kept in memory. Block entities and entities stay as NBT in the current data version, with
 * positions relative to the schematic, until something needs a live instance.
 */
public class Schematic {
    private final int width;
    private final int height;
    private final int length;
    private final BlockState[] blocks;
    private final Map<BlockPos, CompoundTag> blockEntities = new HashMap<>();
    private final List<CompoundTag> entities = new ArrayList<>();
    /** Blocks that do not exist in this game, by index, in the form the game saves them. The blocks themselves are air. */
    private final Int2ObjectMap<CompoundTag> unknownBlocks = new Int2ObjectOpenHashMap<>();
    private String author = "";

    public Schematic(final int width, final int height, final int length) {
        this.width = width;
        this.height = height;
        this.length = length;
        this.blocks = new BlockState[volume(width, height, length)];
        Arrays.fill(this.blocks, Blocks.AIR.defaultBlockState());
    }

    static int volume(final int width, final int height, final int length) {
        if (width <= 0 || height <= 0 || length <= 0) {
            throw new IllegalArgumentException("Invalid schematic size " + width + "x" + height + "x" + length);
        }
        return Math.multiplyExact(Math.multiplyExact(width, height), length);
    }

    public int getWidth() {
        return this.width;
    }

    public int getHeight() {
        return this.height;
    }

    public int getLength() {
        return this.length;
    }

    public Vec3i getSize() {
        return new Vec3i(this.width, this.height, this.length);
    }

    public boolean isInside(final BlockPos pos) {
        return isInside(pos.getX(), pos.getY(), pos.getZ());
    }

    public boolean isInside(final int x, final int y, final int z) {
        return x >= 0 && x < this.width && y >= 0 && y < this.height && z >= 0 && z < this.length;
    }

    int index(final BlockPos pos) {
        return pos.getX() + (pos.getY() * this.length + pos.getZ()) * this.width;
    }

    public BlockState getBlockState(final BlockPos pos) {
        return isInside(pos) ? this.blocks[index(pos)] : Blocks.AIR.defaultBlockState();
    }

    public BlockState getBlockState(final int x, final int y, final int z) {
        return isInside(x, y, z) ? this.blocks[x + (y * this.length + z) * this.width] : Blocks.AIR.defaultBlockState();
    }

    public boolean setBlockState(final BlockPos pos, final BlockState state) {
        if (!isInside(pos)) {
            return false;
        }
        final int index = index(pos);
        this.blocks[index] = state;
        if (!this.unknownBlocks.isEmpty()) {
            this.unknownBlocks.remove(index);
        }
        return true;
    }

    void remove(final BlockPos pos) {
        setBlockState(pos, Blocks.AIR.defaultBlockState());
        this.blockEntities.remove(pos);
    }

    /** @param entry holds the "Name" and maybe "Properties"; the same one can be used for many places */
    void setUnknownBlock(final BlockPos pos, final CompoundTag entry) {
        if (setBlockState(pos, Blocks.AIR.defaultBlockState())) {
            this.unknownBlocks.put(index(pos), entry);
        }
    }

    Int2ObjectMap<CompoundTag> getUnknownBlocks() {
        return this.unknownBlocks;
    }

    /**
     * A copy with other blocks in it.
     *
     * @param states what to put for each state; the others stay
     * @param unknown what to put for blocks that do not exist, or air
     * @param changed collects the changed indices
     */
    Schematic exchange(final Map<BlockState, BlockState> states, final Function<CompoundTag, BlockState> unknown, final BitSet changed) {
        final Schematic copy = new Schematic(this.width, this.height, this.length);
        copy.author = this.author;
        copy.entities.addAll(this.entities);
        BlockState last = null;
        BlockState replacement = null;
        for (int i = 0; i < this.blocks.length; i++) {
            final BlockState state = this.blocks[i];
            if (state != last) {
                last = state;
                replacement = states.get(state);
            }
            copy.blocks[i] = replacement == null ? state : replacement;
            if (replacement != null) {
                changed.set(i);
            }
        }
        this.unknownBlocks.int2ObjectEntrySet().forEach(entry -> {
            final BlockState state = unknown.apply(entry.getValue());
            if (state.isAir()) {
                copy.unknownBlocks.put(entry.getIntKey(), entry.getValue());
            } else {
                copy.blocks[entry.getIntKey()] = state;
                changed.set(entry.getIntKey());
            }
        });
        this.blockEntities.forEach((pos, tag) -> {
            if (!changed.get(index(pos)) || BlockSwaps.fits(tag, copy.getBlockState(pos))) {
                copy.blockEntities.put(pos, tag);
            }
        });
        return copy;
    }

    public int countBlocks() {
        int count = 0;
        for (final BlockState state : this.blocks) {
            if (!state.isAir()) {
                count++;
            }
        }
        return count;
    }

    /** How often each state is used. */
    public Map<BlockState, Integer> countStates() {
        final Map<BlockState, Integer> counts = new IdentityHashMap<>();
        int start = 0;
        for (int i = 1; i <= this.blocks.length; i++) {
            if (i == this.blocks.length || this.blocks[i] != this.blocks[start]) {
                counts.merge(this.blocks[start], i - start, Integer::sum);
                start = i;
            }
        }
        return counts;
    }

    public Map<BlockPos, CompoundTag> getBlockEntities() {
        return Collections.unmodifiableMap(this.blockEntities);
    }

    public void setBlockEntity(final BlockPos pos, final CompoundTag tag) {
        if (isInside(pos)) {
            this.blockEntities.put(pos.immutable(), tag);
        }
    }

    /** For the readers: skips what could not be upgraded and what belongs to a block that does not exist here. */
    void addUpgradedBlockEntity(final BlockPos pos, @Nullable final CompoundTag tag) {
        if (tag != null && getBlockState(pos).hasBlockEntity()) {
            tag.putInt("x", pos.getX());
            tag.putInt("y", pos.getY());
            tag.putInt("z", pos.getZ());
            setBlockEntity(pos, tag);
        }
    }

    public List<CompoundTag> getEntities() {
        return Collections.unmodifiableList(this.entities);
    }

    public void addEntity(final CompoundTag tag) {
        this.entities.add(tag);
    }

    public String getAuthor() {
        return this.author;
    }

    public void setAuthor(final String author) {
        this.author = author;
    }
}
