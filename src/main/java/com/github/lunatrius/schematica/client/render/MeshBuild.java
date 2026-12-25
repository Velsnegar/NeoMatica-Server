package com.github.lunatrius.schematica.client.render;

import com.github.lunatrius.schematica.Perf;
import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.client.Chunks;
import com.github.lunatrius.schematica.client.Placement;
import com.github.lunatrius.schematica.config.ClientConfig;
import com.github.lunatrius.schematica.schematic.BlockComparison;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.model.data.ModelData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Builds the meshes of one section on another thread: {@link #prepare} on the client thread, then {@link #run} anywhere,
 * then {@link RenderSection#accept} on the client thread again. The memory is used again and again.
 */
final class MeshBuild implements Runnable, AutoCloseable {
    /** The kinds of meshes that blocks can have, in the order they are drawn. */
    static final RenderType[] TYPES = { RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout(), RenderType.translucent(), RenderType.tripwire() };
    private static final int SIZE = RenderSection.SIZE;
    /** One block of padding on every side, so that faces between equal blocks can be left out. */
    private static final int PADDED = SIZE + 2;
    private static final Direction[] SIDES = Direction.values();
    /** Blocks whose models failed, so that they are tried and logged only once. */
    private static final Set<Block> BROKEN = ConcurrentHashMap.newKeySet();

    private enum Difference {
        /** Purple: in the world, but the schematic has air. */
        EXTRA(0x3FBF00BF),
        /** Red: a different block. */
        WRONG_BLOCK(0x3FFF0000),
        /** Orange: the right block in the wrong state. */
        WRONG_STATE(0x3FBF5F00),
        /** Blue: still to be placed. */
        MISSING(0x3F00BFFF);

        final int color;

        Difference(final int color) {
            this.color = color;
        }
    }

    private final ByteBufferBuilder[] blockMemory = new ByteBufferBuilder[TYPES.length];
    @Nullable
    private ByteBufferBuilder overlayMemory;
    /** What is in the world, with null where nobody knows. */
    private final BlockState[] world = new BlockState[PADDED * PADDED * PADDED];
    private final Difference[] differences = new Difference[PADDED * PADDED * PADDED];
    private final BufferBuilder[] builders = new BufferBuilder[TYPES.length];
    private final RandomSource random = RandomSource.create();

    RenderSection section;
    /** Where the section was when this began. */
    BlockPos origin;
    boolean withBlocks;
    boolean withOverlay;
    private boolean highlight;
    private boolean highlightAir;
    private float delta;
    private MeshView view;
    final MeshData[] meshes = new MeshData[TYPES.length];
    @Nullable
    MeshData overlay;
    final List<BlockPos> blockEntities = new ArrayList<>();
    /** Something went wrong that must not be tried again and again. */
    private boolean incomplete;

    static void forgetBrokenModels() {
        BROKEN.clear();
    }

    void prepare(final RenderSection next, final ClientLevel level, final Placement placement) {
        this.section = next;
        this.origin = next.origin;
        this.withBlocks = next.blocksDirty;
        this.withOverlay = next.overlayDirty;
        this.incomplete = false;
        this.view = new MeshView(level, placement, this.origin);
        this.highlight = ClientConfig.HIGHLIGHT.get();
        this.highlightAir = ClientConfig.HIGHLIGHT_AIR.get();
        this.delta = ClientConfig.BLOCK_DELTA.get().floatValue();
        if (this.withOverlay && (this.highlight || this.highlightAir)) {
            copyWorld(level);
        }
    }

    private void copyWorld(final ClientLevel level) {
        final int minX = this.origin.getX() - 1;
        final int minY = this.origin.getY() - 1;
        final int minZ = this.origin.getZ() - 1;
        Arrays.fill(this.world, Blocks.AIR.defaultBlockState());
        for (int chunkX = minX >> 4; chunkX <= minX + PADDED - 1 >> 4; chunkX++) {
            for (int chunkZ = minZ >> 4; chunkZ <= minZ + PADDED - 1 >> 4; chunkZ++) {
                final LevelChunk chunk = Chunks.isLoaded(level, chunkX, chunkZ) ? level.getChunk(chunkX, chunkZ) : null;
                for (int sectionY = minY >> 4; sectionY <= minY + PADDED - 1 >> 4; sectionY++) {
                    final int index = level.getSectionIndexFromSectionY(sectionY);
                    final LevelChunkSection blocks = chunk == null || index < 0 || index >= chunk.getSectionsCount() ? null : chunk.getSection(index);
                    if (chunk != null && (blocks == null || blocks.hasOnlyAir())) {
                        continue;
                    }
                    final int toX = Math.min(minX + PADDED - 1, SectionPos.sectionToBlockCoord(chunkX, 15));
                    final int toY = Math.min(minY + PADDED - 1, SectionPos.sectionToBlockCoord(sectionY, 15));
                    final int toZ = Math.min(minZ + PADDED - 1, SectionPos.sectionToBlockCoord(chunkZ, 15));
                    for (int y = Math.max(minY, sectionY << 4); y <= toY; y++) {
                        for (int z = Math.max(minZ, chunkZ << 4); z <= toZ; z++) {
                            for (int x = Math.max(minX, chunkX << 4); x <= toX; x++) {
                                this.world[x - minX + (z - minZ + (y - minY) * PADDED) * PADDED] = blocks == null ? null : blocks.getBlockState(x & 15, y & 15, z & 15);
                            }
                        }
                    }
                }
            }
        }
    }

    @Override
    public void run() {
        try {
            if (this.withBlocks) {
                final long begin = Perf.begin();
                buildBlocks();
                Perf.MESH.end(begin);
            }
            if (this.withOverlay && (this.highlight || this.highlightAir)) {
                final long begin = Perf.begin();
                buildOverlay();
                Perf.OVERLAY.end(begin);
            }
        } catch (final RuntimeException | Error e) {
            // The game must get this back in any case, or it would wait for the section forever.
            Schematica.LOGGER.error("Cannot build a part of the preview", e);
            if (this.withOverlay && this.overlay == null && this.overlayMemory != null) {
                this.overlayMemory.close(); // may hold half a mesh
                this.overlayMemory = null;
            }
        }
    }

    /** Whether a colour was missing that is known the next time. */
    boolean isIncomplete() {
        return this.incomplete;
    }

    private void buildBlocks() {
        final BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
        final PoseStack pose = new PoseStack();
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        ModelBlockRenderer.enableCaching();
        try {
            for (int y = 0; y < SIZE; y++) {
                for (int z = 0; z < SIZE; z++) {
                    for (int x = 0; x < SIZE; x++) {
                        pos.set(this.origin.getX() + x, this.origin.getY() + y, this.origin.getZ() + z);
                        final BlockState state = this.view.getBlockState(pos);
                        if (state.isAir() || BROKEN.contains(state.getBlock())) {
                            continue;
                        }
                        buildBlock(dispatcher, pose, pos, state);
                        if (state.hasBlockEntity()) {
                            this.blockEntities.add(pos.immutable());
                        }
                    }
                }
            }
        } finally {
            ModelBlockRenderer.clearCache();
            for (int i = 0; i < TYPES.length; i++) {
                if (this.builders[i] != null) {
                    try {
                        this.meshes[i] = this.builders[i].build();
                    } catch (final IllegalStateException e) {
                        // A broken model stopped in the middle of a vertex. The rest of this buffer is of no use.
                        Schematica.LOGGER.error("Cannot build a part of the preview", e);
                        this.blockMemory[i].close();
                        this.blockMemory[i] = null;
                    }
                    this.builders[i] = null;
                }
            }
            this.incomplete = this.view.isIncomplete();
        }
    }

    private void buildBlock(final BlockRenderDispatcher dispatcher, final PoseStack pose, final BlockPos pos, final BlockState state) {
        final FluidState fluid = state.getFluidState();
        final int x = pos.getX() - this.origin.getX();
        final int y = pos.getY() - this.origin.getY();
        final int z = pos.getZ() - this.origin.getZ();
        pose.pushPose();
        try {
            if (!fluid.isEmpty()) {
                final BufferBuilder builder = builder(ItemBlockRenderTypes.getRenderLayer(fluid));
                if (builder != null) {
                    // Liquids are always drawn at their place in a world chunk section.
                    dispatcher.renderLiquid(pos, this.view, new OffsetVertexConsumer(builder, x - (pos.getX() & 15), y - (pos.getY() & 15), z - (pos.getZ() & 15)), state, fluid);
                }
            }
            if (state.getRenderShape() == RenderShape.MODEL) {
                final BakedModel model = dispatcher.getBlockModel(state);
                final ModelData data = model.getModelData(this.view, pos, state, ModelData.EMPTY);
                this.random.setSeed(state.getSeed(pos));
                pose.translate(x, y, z);
                for (final RenderType type : model.getRenderTypes(state, this.random, data)) {
                    final BufferBuilder builder = builder(type);
                    if (builder != null) {
                        dispatcher.renderBatched(state, pos, this.view, pose, builder, true, this.random, data, type);
                    }
                }
            }
        } catch (final RuntimeException e) {
            // Models of other mods may expect a real world around them. Leave the block out instead of crashing.
            BROKEN.add(state.getBlock());
            Schematica.LOGGER.error("Cannot preview {}", state, e);
        } finally {
            pose.popPose();
        }
    }

    /** Null for a kind that is never drawn. */
    @Nullable
    private BufferBuilder builder(final RenderType type) {
        for (int i = 0; i < TYPES.length; i++) {
            if (TYPES[i] == type) {
                if (this.blockMemory[i] == null) {
                    this.blockMemory[i] = new ByteBufferBuilder(1 << 16);
                }
                if (this.builders[i] == null) {
                    this.builders[i] = new BufferBuilder(this.blockMemory[i], VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
                }
                return this.builders[i];
            }
        }
        return null;
    }

    private void buildOverlay() {
        final int minX = this.origin.getX() - 1;
        final int minY = this.origin.getY() - 1;
        final int minZ = this.origin.getZ() - 1;
        boolean any = false;
        for (int y = 0, i = 0; y < PADDED; y++) {
            for (int z = 0; z < PADDED; z++) {
                for (int x = 0; x < PADDED; x++, i++) {
                    this.differences[i] = compare(minX + x, minY + y, minZ + z, this.world[i]);
                    any |= this.differences[i] != null;
                }
            }
        }
        if (!any) {
            return;
        }

        if (this.overlayMemory == null) {
            this.overlayMemory = new ByteBufferBuilder(1 << 16);
        }
        final BufferBuilder builder = new BufferBuilder(this.overlayMemory, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int y = 1; y <= SIZE; y++) {
            for (int z = 1; z <= SIZE; z++) {
                for (int x = 1; x <= SIZE; x++) {
                    final Difference difference = this.differences[x + (z + y * PADDED) * PADDED];
                    if (difference == null) {
                        continue;
                    }
                    for (final Direction side : SIDES) {
                        final int neighbour = x + side.getStepX() + (z + side.getStepZ() + (y + side.getStepY()) * PADDED) * PADDED;
                        if (this.differences[neighbour] != difference) {
                            addFace(builder, side, x - 1, y - 1, z - 1, this.delta, difference.color);
                        }
                    }
                }
            }
        }
        this.overlay = builder.build();
    }

    @Nullable
    private Difference compare(final int x, final int y, final int z, @Nullable final BlockState actual) {
        if (actual == null || !this.view.isShown(x, y, z)) {
            return null;
        }
        final BlockState expected = this.view.getBlockState(x, y, z);
        if (expected == actual) {
            return null;
        }
        final boolean actualAir = actual.isAir() || ClientConfig.isExtraAirBlock(actual.getBlock());
        if (expected.isAir()) {
            return !actualAir && this.highlightAir ? Difference.EXTRA : null;
        }
        if (!this.highlight || BlockComparison.matches(expected, actual)) {
            return null;
        }
        if (actualAir) {
            return Difference.MISSING;
        }
        return expected.is(actual.getBlock()) ? Difference.WRONG_STATE : Difference.WRONG_BLOCK;
    }

    private static void addFace(final VertexConsumer out, final Direction side, final int x, final int y, final int z, final float delta, final int color) {
        final float x0 = x - delta;
        final float y0 = y - delta;
        final float z0 = z - delta;
        final float x1 = x + 1 + delta;
        final float y1 = y + 1 + delta;
        final float z1 = z + 1 + delta;
        switch (side) {
            case DOWN -> quad(out, color, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
            case UP -> quad(out, color, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
            case NORTH -> quad(out, color, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
            case SOUTH -> quad(out, color, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
            case WEST -> quad(out, color, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
            case EAST -> quad(out, color, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
        }
    }

    private static void quad(final VertexConsumer out, final int color, final float x0, final float y0, final float z0, final float x1, final float y1, final float z1,
            final float x2, final float y2, final float z2, final float x3, final float y3, final float z3) {
        out.addVertex(x0, y0, z0).setColor(color);
        out.addVertex(x1, y1, z1).setColor(color);
        out.addVertex(x2, y2, z2).setColor(color);
        out.addVertex(x3, y3, z3).setColor(color);
    }

    /** Lets go of everything but the memory. Meshes that were uploaded are gone already. */
    void reset() {
        for (int i = 0; i < TYPES.length; i++) {
            if (this.meshes[i] != null) {
                this.meshes[i].close();
                this.meshes[i] = null;
            }
        }
        if (this.overlay != null) {
            this.overlay.close();
            this.overlay = null;
        }
        this.blockEntities.clear();
        this.section = null;
        this.view = null;
    }

    @Override
    public void close() {
        reset();
        for (int i = 0; i < TYPES.length; i++) {
            if (this.blockMemory[i] != null) {
                this.blockMemory[i].close();
                this.blockMemory[i] = null;
            }
        }
        if (this.overlayMemory != null) {
            this.overlayMemory.close();
            this.overlayMemory = null;
        }
    }
}
