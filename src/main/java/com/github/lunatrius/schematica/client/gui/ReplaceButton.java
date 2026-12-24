package com.github.lunatrius.schematica.client.gui;

import com.github.lunatrius.schematica.schematic.ReplaceMode;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.function.BooleanSupplier;

/** Shows what becomes of a block that is already there. */
final class ReplaceButton extends UiButton {
    static final int HEIGHT = 24;
    static final ItemStack WORLD = new ItemStack(Items.STONE);
    private static final ItemStack SOLID = new ItemStack(Items.BRICKS);
    private static final ItemStack LOOSE = new ItemStack(Items.POPPY);

    private final ReplaceMode mode;

    ReplaceButton(final int x, final int y, final int width, final ReplaceMode mode, final Component tooltip, final BooleanSupplier selected, final Runnable action) {
        super(x, y, width, HEIGHT, mode.getTranslatedName(), action);
        this.mode = mode;
        selectedIf(selected);
        tooltip(tooltip);
    }

    @Override
    void renderFace(final GuiGraphics graphics) {
        final int left = getX() + getWidth() / 2 - 25;
        final int top = getY() + 4;
        graphics.renderItem(WORLD, left, top);
        if (this.mode == ReplaceMode.KEEP_SOLID) {
            Ui.glyph(graphics, Ui.CROSS, left + 21, top + 5, 0xFF000000 | Ui.RED);
        } else {
            Ui.glyph(graphics, Ui.ARROW, left + 21, top + 5, 0xFFFFFFFF);
        }
        switch (this.mode) {
            case KEEP_SOLID, SOLID_WITH_SOLID -> graphics.renderItem(SOLID, left + 34, top);
            case SOLID_WITH_ANY -> {
                graphics.renderItem(SOLID, left + 31, top);
                graphics.renderItem(LOOSE, left + 39, top);
            }
            case SOLID_WITH_EMPTY -> {
                for (int i = 0; i < 14; i += 4) {
                    final int color = 0xFFB9C6DC;
                    graphics.fill(left + 35 + i, top + 1, left + 37 + i, top + 2, color);
                    graphics.fill(left + 35 + i, top + 14, left + 37 + i, top + 15, color);
                    graphics.fill(left + 35, top + 1 + i, left + 36, top + 3 + i, color);
                    graphics.fill(left + 48, top + 1 + i, left + 49, top + 3 + i, color);
                }
            }
        }
    }
}
