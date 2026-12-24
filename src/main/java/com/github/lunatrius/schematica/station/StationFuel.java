package com.github.lunatrius.schematica.station;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;

import java.util.function.Consumer;

final class StationFuel {
    private StationFuel() {}

    /**
     * What is left in the slot after one item was burned.
     *
     * @param overflow gets the empty bucket if the slot still holds other fuel
     */
    static ItemStack useOne(final ItemStack fuel, final Consumer<ItemStack> overflow) {
        final ItemStack empty = fuel.getCraftingRemainingItem();
        final ItemStack left = fuel.copyWithCount(fuel.getCount() - 1);
        if (left.isEmpty()) {
            return empty;
        }
        if (!empty.isEmpty()) {
            overflow.accept(empty);
        }
        return left;
    }

    static void drop(final ServerLevel level, final BlockPos pos, final ItemStack stack) {
        Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, stack);
    }
}
