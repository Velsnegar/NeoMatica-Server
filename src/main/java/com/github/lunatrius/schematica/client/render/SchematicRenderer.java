package com.github.lunatrius.schematica.client.render;

import com.github.lunatrius.schematica.Perf;
import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.client.ClientSchematic;
import com.github.lunatrius.schematica.client.Placement;
import com.github.lunatrius.schematica.config.ClientConfig;
import com.github.lunatrius.schematica.schematic.Schematic;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Draws the placed schematic. Other threads build the meshes, so that large schematics do not freeze the game. */
public final class SchematicRenderer {
    /** For copying the surroundings of new meshes and for handing the finished ones to the graphics card. */
    private static final long NANOS_PER_FRAME = 3_000_000;
    /** The sections are only sorted again after the camera went this far. */
    private static final double SORT_DISTANCE = 2;
    private static final int THREADS = Math.clamp(Runtime.getRuntime().availableProcessors() / 4, 1, 4);
    private static final int BUILDS = THREADS * 4;
    private static final ThreadPoolExecutor BUILDERS = builders();

    private static final Long2ObjectMap<RenderSection> SECTIONS = new Long2ObjectOpenHashMap<>();
    /** Those in range, the nearest first. */
    private static final List<RenderSection> IN_RANGE = new ArrayList<>();
    /** Those in range and in view that have something to draw. */
    private static final List<RenderSection> VISIBLE = new ArrayList<>();
    /** The memory for building meshes that is not in use. */
    private static final Deque<MeshBuild> FREE = new ArrayDeque<>();
    private static final Queue<MeshBuild> FINISHED = new ConcurrentLinkedQueue<>();
    private static int running;
    /** Whether there is nothing to draw, so that perhaps no frame comes to take what the other threads finish. */
    private static volatile boolean idle = true;
    private static boolean rebuild;
    @Nullable
    private static ClientLevel builtFor;
    @Nullable
    private static Vec3 sortedFrom;
    private static double sortedRange;
    private static int pending;

    private SchematicRenderer() {}

    private static ThreadPoolExecutor builders() {
        final ThreadPoolExecutor executor = new ThreadPoolExecutor(THREADS, THREADS, 10, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), task -> {
            final Thread thread = new Thread(task, "NeoMatica preview");
            thread.setDaemon(true);
            thread.setPriority(Thread.NORM_PRIORITY - 1);
            return thread;
        });
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    /** Throws all meshes away; they are built again as they come into view. */
    public static void rebuild() {
        rebuild = true;
    }

    /** Frees the meshes at once, and with them the level that their block entities belong to. */
    public static void clear() {
        SECTIONS.values().forEach(RenderSection::close);
        SECTIONS.clear();
        IN_RANGE.clear();
        VISIBLE.clear();
        sortedFrom = null;
        builtFor = null;
        rebuild = true;
        pending = 0;
        idle = true;
        discardFinished();
    }

    /** What is still being built when a world is left must not keep that world in memory. */
    private static void discardFinished() {
        if (idle) {
            acceptFinished(null, null, Long.MAX_VALUE);
        }
    }

    /** Not while another thread still builds something; then the next frame does it. */
    private static void freeMemory() {
        if (SECTIONS.isEmpty() && running == 0 && !FREE.isEmpty()) {
            FREE.forEach(MeshBuild::close);
            FREE.clear();
        }
    }

    public static void onResourcesReloaded() {
        MeshBuild.forgetBrokenModels();
        rebuild();
    }

    /** Brings all meshes up to date after the schematic moved. */
    public static void move() {
        final Placement placement = ClientSchematic.get();
        if (placement != null) {
            SECTIONS.values().forEach(section -> section.move(placement.getOrigin()));
            sortedFrom = null;
        }
    }

    public static void showLayers() {
        final Placement placement = ClientSchematic.get();
        if (placement != null) {
            SECTIONS.values().forEach(section -> section.showLayers(placement));
        }
    }

    public static void onWorldBlockChanged(final BlockPos worldPos) {
        final Placement placement = ClientSchematic.get();
        if (SECTIONS.isEmpty() || placement == null) {
            return;
        }
        final int localX = worldPos.getX() - placement.getOrigin().getX();
        final int localY = worldPos.getY() - placement.getOrigin().getY();
        final int localZ = worldPos.getZ() - placement.getOrigin().getZ();
        // The neighbours too: their border faces depend on this block.
        changed(localX - 1, localY - 1, localZ - 1, localX + 1, localY + 1, localZ + 1);
    }

    public static void onWorldChunkLoaded(final ChunkAccess chunk) {
        final Placement placement = ClientSchematic.get();
        if (SECTIONS.isEmpty() || placement == null) {
            return;
        }
        final int localX = chunk.getPos().getMinBlockX() - placement.getOrigin().getX();
        final int localZ = chunk.getPos().getMinBlockZ() - placement.getOrigin().getZ();
        // One block further on each side, because border faces depend on the neighbours.
        changed(localX - 1, 0, localZ - 1, localX + 16, placement.getSchematic().getHeight() - 1, localZ + 16);
    }

    private static void changed(final int minX, final int minY, final int minZ, final int maxX, final int maxY, final int maxZ) {
        for (int x = minX >> 4; x <= maxX >> 4; x++) {
            for (int z = minZ >> 4; z <= maxZ >> 4; z++) {
                for (int y = minY >> 4; y <= maxY >> 4; y++) {
                    final RenderSection section = SECTIONS.get(SectionPos.asLong(x, y, z));
                    if (section != null) {
                        section.overlayDirty = true;
                    }
                }
            }
        }
    }

    public static void onRenderStage(final RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            final long preparing = Perf.begin();
            prepare(event);
            Perf.PREPARE.end(preparing);
            if (!VISIBLE.isEmpty()) {
                final long drawing = Perf.begin();
                withCamera(event, () -> drawSolid(event));
                Perf.DRAW_SOLID.end(drawing);
            }
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES && !VISIBLE.isEmpty()) {
            final long drawing = Perf.begin();
            withCamera(event, () -> drawTranslucent(event));
            Perf.DRAW_TRANSLUCENT.end(drawing);
        }
    }

    private static void prepare(final RenderLevelStageEvent event) {
        final Minecraft minecraft = Minecraft.getInstance();
        final Placement placement = ClientSchematic.get();
        final boolean here = placement != null && placement.isHere();
        if (rebuild || !here || builtFor != minecraft.level) {
            clear();
            if (here) {
                rebuild = false;
                idle = false;
                builtFor = minecraft.level;
                createSections(placement);
            }
        }
        VISIBLE.clear();
        final long deadline = System.nanoTime() + NANOS_PER_FRAME;
        acceptFinished(minecraft.level, placement, deadline);
        if (!here || !placement.isVisible()) {
            pending = 0;
            return;
        }

        sortSections(event.getCamera().getPosition());
        int unfinished = 0;
        for (final RenderSection section : IN_RANGE) {
            if (event.getFrustum().isVisible(section.bounds)) {
                if (section.hasSomethingToDraw()) {
                    VISIBLE.add(section);
                }
                unfinished += section.isDirty() || section.building ? 1 : 0;
                build(section, minecraft.level, placement, deadline);
            }
        }
        pending = unfinished;
        if (unfinished == 0) {
            // Then what is behind the player, so that it is there when they turn around.
            for (final RenderSection section : IN_RANGE) {
                if (!build(section, minecraft.level, placement, deadline)) {
                    break;
                }
            }
        }
    }

    private static void sortSections(final Vec3 camera) {
        final double range = ClientConfig.RENDER_DISTANCE.get() * 16 + 8;
        if (sortedFrom != null && sortedRange == range && sortedFrom.distanceToSqr(camera) < SORT_DISTANCE * SORT_DISTANCE) {
            return;
        }
        sortedFrom = camera;
        sortedRange = range;
        IN_RANGE.clear();
        for (final RenderSection section : SECTIONS.values()) {
            final double dx = section.origin.getX() + 8 - camera.x;
            final double dy = section.origin.getY() + 8 - camera.y;
            final double dz = section.origin.getZ() + 8 - camera.z;
            if (dx * dx + dz * dz <= range * range) {
                section.distance = dx * dx + dy * dy + dz * dz;
                IN_RANGE.add(section);
            }
        }
        IN_RANGE.sort(Comparator.comparingDouble(section -> section.distance));
    }

    /** Lets another thread bring the section up to date, if it has to be. Returns false when there is no room or no time for more. */
    private static boolean build(final RenderSection section, final ClientLevel level, final Placement placement, final long deadline) {
        if (section.building || !section.isDirty()) {
            return true;
        }
        if (running >= BUILDS || System.nanoTime() > deadline) {
            return false;
        }
        final MeshBuild build = FREE.isEmpty() ? new MeshBuild() : FREE.pop();
        build.prepare(section, level, placement);
        section.blocksDirty = false;
        section.overlayDirty = false;
        section.building = true;
        running++;
        BUILDERS.execute(() -> {
            try {
                build.run();
            } finally {
                FINISHED.add(build);
                if (idle) {
                    Minecraft.getInstance().execute(SchematicRenderer::discardFinished);
                }
            }
        });
        return true;
    }

    private static void acceptFinished(@Nullable final ClientLevel level, @Nullable final Placement placement, final long deadline) {
        MeshBuild build;
        while (System.nanoTime() < deadline && (build = FINISHED.poll()) != null) {
            running--;
            build.section.building = false;
            if (!build.section.closed && level != null && placement != null) {
                final long begin = Perf.begin();
                build.section.accept(build, level, placement);
                Perf.MESH_UPLOAD.end(begin);
            }
            build.reset();
            FREE.push(build);
        }
        freeMemory();
    }

    /** For measurements: how many meshes in view are not up to date yet, or -1 before the next frame. */
    public static int pending() {
        return rebuild ? -1 : pending;
    }

    private static void createSections(final Placement placement) {
        final Schematic schematic = placement.getSchematic();
        for (int x = 0; x <= schematic.getWidth() - 1 >> 4; x++) {
            for (int y = 0; y <= schematic.getHeight() - 1 >> 4; y++) {
                for (int z = 0; z <= schematic.getLength() - 1 >> 4; z++) {
                    SECTIONS.put(SectionPos.asLong(x, y, z), new RenderSection(new BlockPos(x << 4, y << 4, z << 4), placement));
                }
            }
        }
    }

    static void withCamera(final RenderLevelStageEvent event, final Runnable draw) {
        final Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.set(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        try {
            draw.run();
        } finally {
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private static void drawSolid(final RenderLevelStageEvent event) {
        drawLayer(event, 0);
        drawLayer(event, 1);
        drawLayer(event, 2);
        drawBlockEntities(event);
    }

    private static void drawTranslucent(final RenderLevelStageEvent event) {
        drawLayer(event, 3);
        drawLayer(event, 4);
        drawOverlay(event);
        drawOutline(event);
    }

    /** @param layer the number in {@link MeshBuild#TYPES} */
    private static void drawLayer(final RenderLevelStageEvent event, final int layer) {
        final RenderType type = MeshBuild.TYPES[layer];
        final Vec3 camera = event.getCamera().getPosition();
        final boolean transparent = ClientConfig.ALPHA_ENABLED.get();
        type.setupRenderState();
        if (transparent) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1, 1, 1, ClientConfig.ALPHA.get().floatValue());
        }
        // Slightly behind, so that real blocks win over the preview in the same place.
        RenderSystem.enablePolygonOffset();
        RenderSystem.polygonOffset(1, 1);

        final ShaderInstance shader = RenderSystem.getShader();
        shader.setDefaultUniforms(VertexFormat.Mode.QUADS, event.getModelViewMatrix(), event.getProjectionMatrix(), Minecraft.getInstance().getWindow());
        shader.apply();
        // Nearest first for solid layers, farthest first for translucent ones.
        final boolean backToFront = type == RenderType.translucent();
        for (int i = 0; i < VISIBLE.size(); i++) {
            final RenderSection section = VISIBLE.get(backToFront ? VISIBLE.size() - 1 - i : i);
            final VertexBuffer buffer = section.layers[layer];
            if (buffer == null) {
                continue;
            }
            if (shader.CHUNK_OFFSET != null) {
                shader.CHUNK_OFFSET.set((float) (section.origin.getX() - camera.x), (float) (section.origin.getY() - camera.y), (float) (section.origin.getZ() - camera.z));
                shader.CHUNK_OFFSET.upload();
            }
            buffer.bind();
            buffer.draw();
        }
        if (shader.CHUNK_OFFSET != null) {
            shader.CHUNK_OFFSET.set(0F, 0F, 0F);
        }
        shader.clear();
        VertexBuffer.unbind();

        RenderSystem.polygonOffset(0, 0);
        RenderSystem.disablePolygonOffset();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        if (transparent) {
            RenderSystem.disableBlend();
        }
        type.clearRenderState();
    }

    private static void drawBlockEntities(final RenderLevelStageEvent event) {
        final Vec3 camera = event.getCamera().getPosition();
        final MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        final float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (final RenderSection section : VISIBLE) {
            // The camera in the space where the block entities were created, in case the schematic has moved since.
            final Vec3 eye = camera.subtract(Vec3.atLowerCornerOf(section.origin.subtract(section.builtOrigin)));
            section.blockEntities.removeIf(blockEntity -> !drawBlockEntity(blockEntity, eye, buffers, partialTick));
        }
        buffers.endBatch();
    }

    /** Returns false if the renderer failed, so that it is not tried again every frame. */
    private static <E extends BlockEntity> boolean drawBlockEntity(final E blockEntity, final Vec3 camera, final MultiBufferSource buffers, final float partialTick) {
        final BlockEntityRenderer<E> renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(blockEntity);
        if (renderer == null || !renderer.shouldRender(blockEntity, camera)) {
            return true;
        }
        final BlockPos pos = blockEntity.getBlockPos();
        final PoseStack pose = new PoseStack();
        pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
        try {
            renderer.render(blockEntity, partialTick, pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            return true;
        } catch (final RuntimeException e) {
            Schematica.LOGGER.error("Cannot preview {}", blockEntity.getBlockState(), e);
            return false;
        }
    }

    private static void drawOverlay(final RenderLevelStageEvent event) {
        final Vec3 camera = event.getCamera().getPosition();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        final ShaderInstance shader = GameRenderer.getPositionColorShader();
        shader.setDefaultUniforms(VertexFormat.Mode.QUADS, event.getModelViewMatrix(), event.getProjectionMatrix(), Minecraft.getInstance().getWindow());
        shader.apply();
        final Matrix4f matrix = new Matrix4f();
        for (int i = VISIBLE.size() - 1; i >= 0; i--) {
            final RenderSection section = VISIBLE.get(i);
            if (section.overlay == null) {
                continue;
            }
            if (shader.MODEL_VIEW_MATRIX != null) {
                matrix.set(event.getModelViewMatrix()).translate(
                        (float) (section.origin.getX() - camera.x), (float) (section.origin.getY() - camera.y), (float) (section.origin.getZ() - camera.z));
                shader.MODEL_VIEW_MATRIX.set(matrix);
                shader.MODEL_VIEW_MATRIX.upload();
            }
            section.overlay.bind();
            section.overlay.draw();
        }
        shader.clear();
        VertexBuffer.unbind();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    private static void drawOutline(final RenderLevelStageEvent event) {
        final Placement placement = ClientSchematic.get();
        if (placement == null) {
            return;
        }
        final Vec3 camera = event.getCamera().getPosition();
        final MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        final AABB box = AABB.encapsulatingFullBlocks(placement.getOrigin(), placement.getOrigin().offset(placement.getSchematic().getSize()).offset(-1, -1, -1))
                .inflate(ClientConfig.BLOCK_DELTA.get()).move(camera.reverse());
        LevelRenderer.renderLineBox(new PoseStack(), buffers.getBuffer(RenderType.lines()), box, 0.75F, 0, 0.75F, 0.5F);
        buffers.endBatch(RenderType.lines());
    }
}
