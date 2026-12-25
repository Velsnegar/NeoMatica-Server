package com.github.lunatrius.schematica.client.render;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.client.Placement;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** The meshes for one 16x16x16 piece of the schematic. Only used on the client thread. */
final class RenderSection implements AutoCloseable {
    static final int SIZE = 16;

    /** Position inside the schematic, so that moving the schematic keeps the sections. */
    private final BlockPos local;
    BlockPos origin;
    AABB bounds;
    /** Where the section was when its block entities were created. */
    BlockPos builtOrigin;
    /** By {@link MeshBuild#TYPES}. */
    final VertexBuffer[] layers = new VertexBuffer[MeshBuild.TYPES.length];
    final List<BlockEntity> blockEntities = new ArrayList<>();
    @Nullable
    VertexBuffer overlay;
    boolean blocksDirty = true;
    boolean overlayDirty = true;
    /** While another thread builds the meshes. */
    boolean building;
    boolean closed;
    /** From the camera, as of the last time the sections were sorted. */
    double distance;
    /** Which layers of blocks are shown, from one below to one above, one bit for each. */
    private int shownLayers;

    RenderSection(final BlockPos local, final Placement placement) {
        this.local = local;
        this.builtOrigin = local.offset(placement.getOrigin());
        this.shownLayers = shownLayers(placement);
        move(placement.getOrigin());
    }

    /** Marks everything for rebuilding. Until then the old meshes are drawn, at the new place. */
    void move(final BlockPos placement) {
        this.blocksDirty = true;
        this.overlayDirty = true;
        this.origin = this.local.offset(placement);
        this.bounds = new AABB(this.origin).expandTowards(SIZE - 1, SIZE - 1, SIZE - 1).inflate(0.5);
    }

    /** Only the sections where other layers are visible now need new meshes. */
    void showLayers(final Placement placement) {
        final int now = shownLayers(placement);
        if (now != this.shownLayers) {
            this.shownLayers = now;
            this.blocksDirty = true;
            this.overlayDirty = true;
        }
    }

    private int shownLayers(final Placement placement) {
        int layers = 0;
        for (int y = -1; y <= SIZE; y++) {
            layers |= placement.showsLayer(this.local.getY() + y) ? 1 << y + 1 : 0;
        }
        return layers;
    }

    boolean isDirty() {
        return this.blocksDirty || this.overlayDirty;
    }

    boolean hasSomethingToDraw() {
        if (this.overlay != null || !this.blockEntities.isEmpty()) {
            return true;
        }
        for (final VertexBuffer layer : this.layers) {
            if (layer != null) {
                return true;
            }
        }
        return false;
    }

    /** Takes over what another thread has built. */
    void accept(final MeshBuild build, final ClientLevel level, final Placement placement) {
        if (build.withBlocks) {
            for (int i = 0; i < this.layers.length; i++) {
                this.layers[i] = upload(this.layers[i], build.meshes[i]);
                build.meshes[i] = null;
            }
            this.builtOrigin = build.origin;
            this.blockEntities.clear();
            // Seen from the placement as it was then, in case it has moved since.
            build.blockEntities.forEach(pos -> addBlockEntity(level, placement, pos, pos.subtract(build.origin).offset(this.local)));
            this.blocksDirty |= build.isIncomplete();
        }
        if (build.withOverlay) {
            this.overlay = upload(this.overlay, build.overlay);
            build.overlay = null;
        }
    }

    private void addBlockEntity(final ClientLevel level, final Placement placement, final BlockPos pos, final BlockPos inSchematic) {
        final BlockState state = placement.getSchematic().getBlockState(inSchematic);
        try {
            final CompoundTag tag = placement.getSchematic().getBlockEntities().get(inSchematic);
            BlockEntity blockEntity = tag == null ? null : BlockEntity.loadStatic(pos, state, tag, level.registryAccess());
            if (blockEntity == null && state.getBlock() instanceof EntityBlock block) {
                blockEntity = block.newBlockEntity(pos, state);
            }
            if (blockEntity != null && Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(blockEntity) != null) {
                blockEntity.setLevel(level);
                this.blockEntities.add(blockEntity);
            }
        } catch (final RuntimeException e) {
            Schematica.LOGGER.error("Cannot preview the block entity of {}", state, e);
        }
    }

    /** Into the buffer that is there already, if any. */
    @Nullable
    private static VertexBuffer upload(@Nullable final VertexBuffer old, @Nullable final MeshData mesh) {
        if (mesh == null) {
            if (old != null) {
                old.close();
            }
            return null;
        }
        final VertexBuffer buffer = old == null ? new VertexBuffer(VertexBuffer.Usage.STATIC) : old;
        buffer.bind();
        buffer.upload(mesh);
        VertexBuffer.unbind();
        return buffer;
    }

    @Override
    public void close() {
        this.closed = true;
        for (int i = 0; i < this.layers.length; i++) {
            this.layers[i] = upload(this.layers[i], null);
        }
        this.overlay = upload(this.overlay, null);
        this.blockEntities.clear();
    }
}
