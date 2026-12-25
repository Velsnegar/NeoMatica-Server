package com.github.lunatrius.schematica.client.render;

import com.github.lunatrius.schematica.client.LayerMode;
import com.github.lunatrius.schematica.client.Placement;
import com.github.lunatrius.schematica.schematic.Schematic;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What the thread that builds a mesh needs to know, copied on the client thread, so that no other thread ever looks at
 * the world. The schematic itself never changes once it is placed.
 */
final class MeshView implements BlockAndTintGetter {
    /** The colours of grass, leaves and water are taken at every fourth block and blended in between. */
    private static final int TINT_STEP = 4;
    private static final int TINT_POINTS = RenderSection.SIZE / TINT_STEP + 1;
    private static final int MAX_RESOLVERS = 32;
    /** Those of other mods are added when a model asks for them. */
    private static final Set<ColorResolver> RESOLVERS = ConcurrentHashMap.newKeySet();

    static {
        RESOLVERS.add(BiomeColors.GRASS_COLOR_RESOLVER);
        RESOLVERS.add(BiomeColors.FOLIAGE_COLOR_RESOLVER);
        RESOLVERS.add(BiomeColors.WATER_COLOR_RESOLVER);
    }

    private final Schematic schematic;
    private final BlockPos placement;
    private final LayerMode layerMode;
    private final int layer;
    private final BlockPos section;
    private final int height;
    private final int minBuildHeight;
    private final LevelLightEngine light;
    /** With shade for each side, then without. */
    private final float[] shades = new float[12];
    private final Map<ColorResolver, int[]> tints = new HashMap<>();
    /** Whether a colour was missing, so that the mesh has to be built again. */
    private boolean incomplete;

    /** On the client thread. */
    MeshView(final ClientLevel level, final Placement placement, final BlockPos section) {
        this.schematic = placement.getSchematic();
        this.placement = placement.getOrigin();
        this.layerMode = placement.getLayerMode();
        this.layer = placement.getLayer();
        this.section = section;
        this.height = level.getHeight();
        this.minBuildHeight = level.getMinBuildHeight();
        this.light = level.getLightEngine();
        for (final Direction side : Direction.values()) {
            this.shades[side.ordinal()] = level.getShade(side, true);
            this.shades[6 + side.ordinal()] = level.getShade(side, false);
        }
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (final ColorResolver resolver : RESOLVERS) {
            final int[] colors = new int[TINT_POINTS * TINT_POINTS];
            for (int z = 0; z < TINT_POINTS; z++) {
                for (int x = 0; x < TINT_POINTS; x++) {
                    pos.set(section.getX() + x * TINT_STEP, section.getY() + RenderSection.SIZE / 2, section.getZ() + z * TINT_STEP);
                    colors[x + z * TINT_POINTS] = level.getBlockTint(pos, resolver);
                }
            }
            this.tints.put(resolver, colors);
        }
    }

    boolean isIncomplete() {
        return this.incomplete;
    }

    @Override
    public BlockState getBlockState(final BlockPos pos) {
        return getBlockState(pos.getX(), pos.getY(), pos.getZ());
    }

    BlockState getBlockState(final int x, final int y, final int z) {
        final int localY = y - this.placement.getY();
        return this.layerMode.shows(localY, this.layer) ? this.schematic.getBlockState(x - this.placement.getX(), localY, z - this.placement.getZ())
                : Blocks.AIR.defaultBlockState();
    }

    /** Whether that place belongs to the schematic and is shown at all. */
    boolean isShown(final int x, final int y, final int z) {
        final int localY = y - this.placement.getY();
        return this.layerMode.shows(localY, this.layer) && this.schematic.isInside(x - this.placement.getX(), localY, z - this.placement.getZ());
    }

    @Override
    public FluidState getFluidState(final BlockPos pos) {
        return getBlockState(pos).getFluidState();
    }

    @Nullable
    @Override
    public BlockEntity getBlockEntity(final BlockPos pos) {
        return null;
    }

    @Override
    public float getShade(final Direction direction, final boolean shade) {
        return this.shades[(shade ? 0 : 6) + direction.ordinal()];
    }

    @Override
    public int getBlockTint(final BlockPos pos, final ColorResolver resolver) {
        final int[] colors = this.tints.get(resolver);
        if (colors == null) {
            // A mod that makes a new one each time would otherwise go on forever.
            if (RESOLVERS.size() < MAX_RESOLVERS) {
                RESOLVERS.add(resolver);
                this.incomplete = true;
            }
            return -1;
        }
        final int x = Math.clamp(pos.getX() - this.section.getX(), 0, RenderSection.SIZE - 1);
        final int z = Math.clamp(pos.getZ() - this.section.getZ(), 0, RenderSection.SIZE - 1);
        final int first = x / TINT_STEP + z / TINT_STEP * TINT_POINTS;
        final int a = colors[first];
        final int b = colors[first + 1];
        final int c = colors[first + TINT_POINTS];
        final int d = colors[first + TINT_POINTS + 1];
        if (a == b && a == c && a == d) {
            return a;
        }
        final int right = x % TINT_STEP;
        final int down = z % TINT_STEP;
        int color = 0;
        for (int shift = 0; shift < 24; shift += 8) {
            final int upper = (a >> shift & 0xFF) * (TINT_STEP - right) + (b >> shift & 0xFF) * right;
            final int lower = (c >> shift & 0xFF) * (TINT_STEP - right) + (d >> shift & 0xFF) * right;
            color |= (upper * (TINT_STEP - down) + lower * down) / (TINT_STEP * TINT_STEP) << shift;
        }
        return color;
    }

    /** Only passed on to models that ask for it; {@link #getBrightness} is what counts. */
    @Override
    public LevelLightEngine getLightEngine() {
        return this.light;
    }

    @Override
    public int getBrightness(final LightLayer type, final BlockPos pos) {
        return type == LightLayer.SKY ? 15 : 0;
    }

    @Override
    public int getRawBrightness(final BlockPos pos, final int amount) {
        return 15;
    }

    @Override
    public int getHeight() {
        return this.height;
    }

    @Override
    public int getMinBuildHeight() {
        return this.minBuildHeight;
    }
}
