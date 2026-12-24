package com.github.lunatrius.schematica.create;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import com.simibubi.create.content.kinetics.base.OrientedRotatingVisual;
import dev.engine_room.flywheel.api.visualization.VisualizationManager;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The turning shaft in the front of a hitch. */
public final class HitchRenderer extends KineticBlockEntityRenderer<HitchBlockEntity> {
    private HitchRenderer(final BlockEntityRendererProvider.Context context) {
        super(context);
    }

    public static void register(final IEventBus modBus) {
        modBus.addListener((final EntityRenderersEvent.RegisterRenderers event) -> event.registerBlockEntityRenderer(CreateSupport.HITCH_ENTITY.get(), HitchRenderer::new));
        modBus.addListener((final FMLClientSetupEvent event) -> event.enqueueWork(() -> SimpleBlockEntityVisualizer.builder(CreateSupport.HITCH_ENTITY.get())
                .factory(OrientedRotatingVisual.of(AllPartialModels.SHAFT_HALF)).skipVanillaRender(hitch -> true).apply()));
    }

    @Override
    protected void renderSafe(final HitchBlockEntity hitch, final float partialTicks, final PoseStack poses, final MultiBufferSource buffers, final int light, final int overlay) {
        if (!VisualizationManager.supportsVisualization(hitch.getLevel())) {
            final BlockState state = hitch.getBlockState();
            standardKineticRotationTransform(CachedBuffers.partialFacing(AllPartialModels.SHAFT_HALF, state, state.getValue(HitchBlock.FACING)), hitch, light)
                    .renderInto(poses, buffers.getBuffer(RenderType.cutoutMipped()));
        }
    }
}
