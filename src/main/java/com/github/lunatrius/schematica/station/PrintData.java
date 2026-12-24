package com.github.lunatrius.schematica.station;

import com.github.lunatrius.schematica.schematic.Schematic;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * What a station builds: the blocks and the text of signs, nothing else, so that no items or commands can be smuggled
 * into the world. The same compact form is used to send it to the server and to keep it in the world folder.
 */
public final class PrintData {
    private static final int VERSION = 2;
    private static final int MAX_PALETTE = 65536;
    private static final int MAX_SIGNS = 65536;
    private static final long MAX_NBT_BYTES = 64L << 20;
    private static final List<String> SIGN_SIDES = List.of("front_text", "back_text");

    private final int width;
    private final int height;
    private final int length;
    private final BlockState[] palette;
    /** The number of the state in the palette, by index. */
    private final char[] blocks;
    private final Int2ObjectMap<CompoundTag> signs = new Int2ObjectOpenHashMap<>();

    private PrintData(final int width, final int height, final int length, final BlockState[] palette) {
        this.width = width;
        this.height = height;
        this.length = length;
        this.palette = palette;
        this.blocks = new char[width * height * length];
    }

    /** @param wanted which blocks to print; at the others the world stays as it is, which a structure void stands for */
    public static byte[] encode(final Schematic schematic, final BiPredicate<BlockPos, BlockState> wanted) throws IOException {
        final int width = schematic.getWidth();
        final int height = schematic.getHeight();
        final int length = schematic.getLength();
        final Map<BlockState, Integer> palette = new IdentityHashMap<>();
        final ByteArrayOutputStream entries = new ByteArrayOutputStream();
        final ByteArrayOutputStream runs = new ByteArrayOutputStream();
        final Int2ObjectMap<CompoundTag> signs = new Int2ObjectOpenHashMap<>();
        final DataOutputStream entriesOut = new DataOutputStream(entries);
        final DataOutputStream runsOut = new DataOutputStream(runs);
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int last = -1;
        int count = 0;
        int index = 0;
        for (int y = 0; y < height; y++) {
            for (int z = 0; z < length; z++) {
                for (int x = 0; x < width; x++, index++) {
                    pos.set(x, y, z);
                    BlockState state = schematic.getBlockState(pos);
                    if (!wanted.test(pos, state)) {
                        state = Blocks.STRUCTURE_VOID.defaultBlockState();
                    } else if (state.isAir()) {
                        state = Blocks.AIR.defaultBlockState();
                    }
                    Integer number = palette.get(state);
                    if (number == null) {
                        number = palette.size();
                        palette.put(state, number);
                        NbtIo.write(NbtUtils.writeBlockState(state), entriesOut);
                    }
                    if (number != last) {
                        writeRun(runsOut, last, count);
                        last = number;
                        count = 0;
                    }
                    count++;
                    if (state.getBlock() instanceof SignBlock && schematic.getBlockEntities().get(pos) instanceof CompoundTag tag) {
                        signs.put(index, onlyText(tag));
                    }
                }
            }
        }
        writeRun(runsOut, last, count);
        if (palette.size() > MAX_PALETTE) {
            throw new IOException("Too many different blocks");
        }

        final ByteArrayOutputStream result = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(result))) {
            out.writeByte(VERSION);
            out.writeInt(width);
            out.writeInt(height);
            out.writeInt(length);
            out.writeInt(palette.size());
            entries.writeTo(out);
            runs.writeTo(out);
            out.writeInt(Math.min(signs.size(), MAX_SIGNS));
            int left = MAX_SIGNS;
            for (final Int2ObjectMap.Entry<CompoundTag> sign : signs.int2ObjectEntrySet()) {
                if (left-- == 0) {
                    break;
                }
                out.writeInt(sign.getIntKey());
                NbtIo.write(sign.getValue(), out);
            }
        }
        return result.toByteArray();
    }

    /** Trusts nothing, because it comes from a client. */
    public static PrintData decode(final byte[] bytes, final int maxVolume) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(new ByteArrayInputStream(bytes))))) {
            if (in.readByte() != VERSION) {
                throw new IOException("Unknown version");
            }
            final int width = in.readInt();
            final int height = in.readInt();
            final int length = in.readInt();
            if (width <= 0 || height <= 0 || length <= 0 || width > maxVolume || height > maxVolume || length > maxVolume
                    || (long) width * height > maxVolume || (long) width * height * length > maxVolume) {
                throw new IOException("Invalid size " + width + "x" + height + "x" + length);
            }
            final int size = in.readInt();
            if (size <= 0 || size > MAX_PALETTE) {
                throw new IOException("Invalid palette");
            }
            final NbtAccounter accounter = NbtAccounter.create(MAX_NBT_BYTES);
            final BlockState[] palette = new BlockState[size];
            for (int i = 0; i < size; i++) {
                palette[i] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), NbtIo.read(in, accounter));
            }
            final PrintData data = new PrintData(width, height, length, palette);
            for (int index = 0; index < data.blocks.length; ) {
                final int number = readNumber(in);
                final int count = readNumber(in);
                if (number < 0 || number >= size || count <= 0 || count > data.blocks.length - index) {
                    throw new IOException("Invalid blocks");
                }
                java.util.Arrays.fill(data.blocks, index, index + count, (char) number);
                index += count;
            }
            final int signs = in.readInt();
            if (signs < 0 || signs > MAX_SIGNS) {
                throw new IOException("Invalid signs");
            }
            for (int i = 0; i < signs; i++) {
                final int index = in.readInt();
                final CompoundTag tag = onlyText(NbtIo.read(in, accounter));
                if (index >= 0 && index < data.blocks.length && data.getBlockState(index).getBlock() instanceof SignBlock) {
                    data.signs.put(index, tag);
                }
            }
            return data;
        } catch (final RuntimeException e) {
            throw new IOException(e); // NBT that is too large or broken
        }
    }

    private static CompoundTag onlyText(final CompoundTag original) {
        final CompoundTag tag = new CompoundTag();
        for (final String side : SIGN_SIDES) {
            if (original.get(side) instanceof CompoundTag text) {
                tag.put(side, SignText.onlyText(text));
            }
        }
        tag.putBoolean("is_waxed", original.getBoolean("is_waxed"));
        return tag;
    }

    private static void writeRun(final DataOutputStream out, final int number, final int count) throws IOException {
        if (count > 0) {
            writeNumber(out, number);
            writeNumber(out, count);
        }
    }

    private static void writeNumber(final DataOutputStream out, final int value) throws IOException {
        int left = value;
        while ((left & ~0x7F) != 0) {
            out.writeByte(left & 0x7F | 0x80);
            left >>>= 7;
        }
        out.writeByte(left);
    }

    private static int readNumber(final DataInputStream in) throws IOException {
        int value = 0;
        for (int shift = 0; shift < 35; shift += 7) {
            final int part = in.readByte();
            value |= (part & 0x7F) << shift;
            if ((part & 0x80) == 0) {
                return value;
            }
        }
        throw new IOException("Invalid number");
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

    int volume() {
        return this.blocks.length;
    }

    int index(final int x, final int y, final int z) {
        return x + (y * this.length + z) * this.width;
    }

    BlockPos position(final int index) {
        final int row = index / this.width;
        return new BlockPos(index % this.width, row / this.length, row % this.length);
    }

    BlockState getBlockState(final int index) {
        return this.palette[this.blocks[index]];
    }

    public BlockState getBlockState(final BlockPos pos) {
        final boolean inside = pos.getX() >= 0 && pos.getX() < this.width && pos.getY() >= 0 && pos.getY() < this.height
                && pos.getZ() >= 0 && pos.getZ() < this.length;
        return inside ? getBlockState(index(pos.getX(), pos.getY(), pos.getZ())) : Blocks.AIR.defaultBlockState();
    }

    @Nullable
    CompoundTag getSign(final int index) {
        return this.signs.get(index);
    }
}
