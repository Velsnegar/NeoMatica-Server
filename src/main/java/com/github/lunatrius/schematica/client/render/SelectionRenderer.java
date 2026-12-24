package com.github.lunatrius.schematica.client.render;

import com.github.lunatrius.schematica.client.AreaSelection;
import com.github.lunatrius.schematica.client.AreaSelection.Part;

import com.github.lunatrius.schematica.client.ToolHandler;
import com.github.lunatrius.schematica.client.gui.SaveScreen;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Draws the area to save: red and blue corners, and white edges. What the wheel moves is filled more strongly. */
public final class SelectionRenderer {
    private SelectionRenderer() {}

    public static void onRenderStage(final RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES
                && (Minecraft.getInstance().screen instanceof SaveScreen
                    || ToolHandler.isActive() && ToolHandler.getMode() == ToolHandler.Mode.SELECT_AREA)) {
            SchematicRenderer.withCamera(event, () -> draw(event.getCamera().getPosition()));
        }
    }


    private static void draw(final Vec3 camera) {
        final MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        final Part selected = AreaSelection.getSelected();
        final BlockPos corner1 = AreaSelection.getCorner(Part.CORNER_1);
        final BlockPos corner2 = AreaSelection.getCorner(Part.CORNER_2);
        if (corner1 != null) {
            box(buffers, new AABB(corner1).inflate(0.01).move(camera.reverse()), 1, 0.2F, 0.2F, selected == Part.CORNER_1 ? 0.45F : 0.15F);
        }
        if (corner2 != null) {
            box(buffers, new AABB(corner2).inflate(0.01).move(camera.reverse()), 0.2F, 0.2F, 1, selected == Part.CORNER_2 ? 0.45F : 0.15F);
        }
        final BoundingBox area = AreaSelection.getBox();
        if (area != null) {
            box(buffers, AABB.of(area).inflate(0.006).move(camera.reverse()), 1, 1, 1, selected == Part.WHOLE ? 0.2F : 0.08F);
        }
    }

    private static void box(final MultiBufferSource.BufferSource buffers, final AABB box, final float r, final float g, final float b, final float fill) {
        final PoseStack pose = new PoseStack();
        LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()), box, r, g, b, 1);
        buffers.endBatch(RenderType.lines());
        LevelRenderer.addChainedFilledBoxVertices(pose, buffers.getBuffer(RenderType.debugFilledBox()),
                box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, r, g, b, fill);
        buffers.endBatch(RenderType.debugFilledBox());
    }
}
