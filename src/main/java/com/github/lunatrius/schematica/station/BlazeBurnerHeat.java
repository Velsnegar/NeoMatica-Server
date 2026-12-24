package com.github.lunatrius.schematica.station;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;

/** The blaze burner of Create. Everything needed is in the state of the block, so this works without Create being there. */
final class BlazeBurnerHeat implements HeatSource {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("create", "blaze_burner");
    private static final String HEAT_LEVEL = "blaze";
    /** Not "smouldering", which is a burner without fuel. */
    private static final Set<String> HOT = Set.of("fading", "kindled", "seething");

    @Override
    public boolean matches(final BlockGetter level, final BlockPos pos, final BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(ID);
    }

    @Override
    public boolean isHot(final ServerLevel level, final BlockPos pos, final BlockState state) {
        return state.getProperties().stream().filter(property -> property.getName().equals(HEAT_LEVEL))
                .anyMatch(property -> state.getValue(property) instanceof StringRepresentable value && HOT.contains(value.getSerializedName()));
    }
}
