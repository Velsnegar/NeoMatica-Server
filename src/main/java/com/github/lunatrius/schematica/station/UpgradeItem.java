package com.github.lunatrius.schematica.station;

import com.github.lunatrius.schematica.config.ServerConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.fml.ModList;

import java.util.List;

/** Makes a station faster. */
public class UpgradeItem extends Item {
    public static final int LEVELS = 5;
    private static final int COAL_TICKS = 1600;

    private final int level;

    public UpgradeItem(final int level, final Properties properties) {
        super(properties);
        this.level = level;
    }

    /** From 1 to 5, or 0 if the stack is no upgrade. */
    static int levelOf(final ItemStack stack) {
        return stack.getItem() instanceof UpgradeItem upgrade ? upgrade.level : 0;
    }

    @Override
    public void appendHoverText(final ItemStack stack, final TooltipContext context, final List<Component> tooltip, final TooltipFlag flag) {
        if (ServerConfig.SPEC.isLoaded()) {
            tooltip.add(Component.translatable("schematica.station.speed", ServerConfig.blocksPerSecond(this.level)).withStyle(ChatFormatting.GRAY));
            if (ServerConfig.HEAT_PER_BLOCK.get() > 0) {
                tooltip.add(Component.translatable("schematica.station.percoal", COAL_TICKS / ServerConfig.heatPerBlock(this.level)).withStyle(ChatFormatting.GRAY));
            }
            if (ModList.get().isLoaded("create")) {
                tooltip.add(Component.translatable("schematica.station.stress", (int) ServerConfig.stress(this.level)).withStyle(ChatFormatting.GRAY));
            }
        }
    }
}
