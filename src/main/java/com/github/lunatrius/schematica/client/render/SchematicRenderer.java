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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Draws the placed schematic. Meshes are built a few at a time so that large schematics do not freeze the game. */
public final class SchematicRenderer {
    private static final long BUILD_NANOS_PER_FRAME = 6_000_000;
    private static final Map<Long, RenderSection> SECTIONS = new HashMap<>();
    private static List<RenderSection> visible = List.of();
    private static boolean rebuild;
    @Nullable
    private static ClientLevel builtFor;

    private SchematicRenderer() {}

    /** Throws all meshes away; they are built again as they come into view. */
    public static void rebuild() {
        rebuild = true;
    }

    /** Frees the meshes at once, and with them the level that their block entities belong to. */
    public static void clear() {
        SECTIONS.values().forEach(RenderSection::close);
        SECTIONS.clear();
        visible = List.of();
        builtFor = null;
        rebuild = true;
    }

    public static void onResourcesReloaded() {
        RenderSection.forgetBrokenModels();
        rebuild();
    }

    /** Brings all meshes up to date after the schematic moved or shows other layers. */
    public static void refresh() {
        final Placement placement = ClientSchematic.get();
        if (placement != null) {
            SECTIONS.values().forEach(section -> section.refresh(placement.getOrigin()));
        }
    }

    public static void onWorldBlockChanged(final BlockPos worldPos) {
        final Placement placement = ClientSchematic.get();
        if (SECTIONS.isEmpty() || placement == null) {
            return;
        }
        final BlockPos pos = worldPos.subtract(placement.getOrigin());
        // The neighbours too: their border faces depend on this block.
        for (int x = pos.getX() - 1 >> 4; x <= pos.getX() + 1 >> 4; x++) {
            for (int y = pos.getY() - 1 >> 4; y <= pos.getY() + 1 >> 4; y++) {
                for (int z = pos.getZ() - 1 >> 4; z <= pos.getZ() + 1 >> 4; z++) {
                    final RenderSection section = SECTIONS.get(SectionPos.asLong(x, y, z));
                    if (section != null) {
                        section.overlayDirty = true;
                    }
                }
            }
        }
    }

    public static void onWorldChunkLoaded(final ChunkAccess chunk) {
        for (final RenderSection section : SECTIONS.values()) {
            // One block further on each side, because border faces depend on the neighbours.
            if (section.origin.getX() - 1 <= chunk.getPos().getMaxBlockX() && section.origin.getX() + 16 >= chunk.getPos().getMinBlockX()
                    && section.origin.getZ() - 1 <= chunk.getPos().getMaxBlockZ() && section.origin.getZ() + 16 >= chunk.getPos().getMinBlockZ()) {
                section.overlayDirty = true;
            }
        }
    }

    public static void onRenderStage(final RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            final long preparing = Perf.begin();
            prepare(event);
            Perf.PREPARE.end(preparing);
            if (!visible.isEmpty()) {
                final long drawing = Perf.begin();
                withCamera(event, () -> drawSolid(event));
                Perf.DRAW_SOLID.end(drawing);
            }
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES && !visible.isEmpty()) {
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
                builtFor = minecraft.level;
                createSections(placement);
            }
        }
        visible = List.of();
        if (!here || !placement.isVisible()) {
            return;
        }

        final Vec3 camera = event.getCamera().getPosition();
        final double range = ClientConfig.RENDER_DISTANCE.get() * 16 + 8;
        final List<RenderSection> sections = new ArrayList<>();
        for (final RenderSection section : SECTIONS.values()) {
            final double dx = section.origin.getX() + 8 - camera.x;
            final double dz = section.origin.getZ() + 8 - camera.z;
            if (dx * dx + dz * dz <= range * range && event.getFrustum().isVisible(section.bounds)) {
                sections.add(section);
            }
        }
        sections.sort(Comparator.comparingDouble(section -> section.bounds.getCenter().distanceToSqr(camera)));

        final SchematicView view = new SchematicView(minecraft.level, placement);
        final long deadline = System.nanoTime() + BUILD_NANOS_PER_FRAME;
        for (final RenderSection section : sections) {
            if (section.blocksDirty) {
                final long building = Perf.begin();
                section.buildBlocks(view);
                Perf.MESH.end(building);
            }
            if (section.overlayDirty) {
                final long building = Perf.begin();
                section.buildOverlay(view);
                Perf.OVERLAY.end(building);
            }
            if (System.nanoTime() > deadline) {
                break;
            }
        }
        visible = sections;
    }

    /** For measurements: how many meshes in view are not up to date yet, or -1 before the next frame. */
    public static int pending() {
        return rebuild ? -1 : (int) visible.stream().filter(section -> section.blocksDirty || section.overlayDirty).count();
    }

    private static void createSections(final Placement placement) {
        final Schematic schematic = placement.getSchematic();
        for (int x = 0; x <= schematic.getWidth() - 1 >> 4; x++) {
            for (int y = 0; y <= schematic.getHeight() - 1 >> 4; y++) {
                for (int z = 0; z <= schematic.getLength() - 1 >> 4; z++) {
                    SECTIONS.put(SectionPos.asLong(x, y, z), new RenderSection(new BlockPos(x << 4, y << 4, z << 4), placement.getOrigin()));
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
        drawLayer(event, RenderType.solid());
        drawLayer(event, RenderType.cutoutMipped());
        drawLayer(event, RenderType.cutout());
        drawBlockEntities(event);
    }

    private static void drawTranslucent(final RenderLevelStageEvent event) {
        drawLayer(event, RenderType.translucent());
        drawLayer(event, RenderType.tripwire());
        drawOverlay(event);
        drawOutline(event);
    }

    private static void drawLayer(final RenderLevelStageEvent event, final RenderType type) {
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
        for (int i = 0; i < visible.size(); i++) {
            final RenderSection section = visible.get(backToFront ? visible.size() - 1 - i : i);
            final VertexBuffer buffer = section.layers.get(type);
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
        for (final RenderSection section : visible) {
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
        for (int i = visible.size() - 1; i >= 0; i--) {
            final RenderSection section = visible.get(i);
            if (section.overlay != null) {
                final Matrix4f matrix = new Matrix4f(event.getModelViewMatrix()).translate(
                        (float) (section.origin.getX() - camera.x), (float) (section.origin.getY() - camera.y), (float) (section.origin.getZ() - camera.z));
                section.overlay.bind();
                section.overlay.drawWithShader(matrix, event.getProjectionMatrix(), shader);
            }
        }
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
