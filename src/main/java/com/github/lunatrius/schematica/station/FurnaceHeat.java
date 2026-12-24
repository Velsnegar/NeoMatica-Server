package com.github.lunatrius.schematica.station;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The furnaces of the game, and those of Iron Furnaces, which keep their fuel in the same slot. */
final class FurnaceHeat implements HeatSource {
    private static final int FUEL_SLOT = 1;
    private static final String IRON_FURNACES = "ironfurnaces";

    @Override
    public boolean matches(final BlockGetter level, final BlockPos pos, final BlockState state) {
        return state.hasBlockEntity() && container(level, pos) != null;
    }

    private static Container container(final BlockGetter level, final BlockPos pos) {
        final BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity instanceof AbstractFurnaceBlockEntity furnace) {
            return furnace;
        }
        return blockEntity instanceof Container container && container.getContainerSize() > FUEL_SLOT
                && BuiltInRegistries.BLOCK.getKey(blockEntity.getBlockState().getBlock()).getNamespace().equals(IRON_FURNACES) ? container : null;
    }

    @Override
    public ItemStack peekFuel(final ServerLevel level, final BlockPos pos) {
        final Container container = container(level, pos);
        final ItemStack fuel = container == null ? ItemStack.EMPTY : container.getItem(FUEL_SLOT);
        return fuel.getBurnTime(RecipeType.SMELTING) > 0 ? fuel : ItemStack.EMPTY;
    }

    @Override
    public void takeFuel(final ServerLevel level, final BlockPos pos) {
        final Container container = container(level, pos);
        container.setItem(FUEL_SLOT, StationFuel.useOne(container.getItem(FUEL_SLOT), rest -> StationFuel.drop(level, pos, rest)));
        container.setChanged();
    }
}
