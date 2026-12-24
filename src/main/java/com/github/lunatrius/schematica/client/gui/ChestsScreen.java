package com.github.lunatrius.schematica.client.gui;

import com.github.lunatrius.schematica.client.Supplies;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;

/** Where the chests on the cables of the player's stations are, the nearest first. */
public class ChestsScreen extends ModScreen {
    private static final int REFRESH_TICKS = 20;
    /** Clockwise from the south, like the rotation of the player. */
    private static final String[] DIRECTIONS = { "s", "sw", "w", "nw", "n", "ne", "e", "se" };

    private ChestList list;
    private List<BlockPos> shown = List.of();
    private int ticks;

    public ChestsScreen() {
        super(Tab.CHESTS);
    }

    @Override
    void initContent() {
        final double scroll = this.list == null ? 0 : this.list.getScrollAmount();
        if (this.list == null) {
            Supplies.query();
        }
        this.list = addRenderableWidget(new ChestList(this.x, this.y, this.w, this.h - 13));
        this.list.fill();
        this.list.setScrollAmount(scroll);
    }

    @Override
    public void tick() {
        if (++this.ticks % REFRESH_TICKS == 0) {
            Supplies.query();
        }
        if (!this.shown.equals(Supplies.getChests())) {
            this.list.fill();
        }
    }

    @Override
    void renderContent(final GuiGraphics graphics, final int mouseX, final int mouseY) {
        final boolean available = Supplies.isAvailable();
        if (this.shown.isEmpty()) {
            graphics.drawWordWrap(this.font, Component.translatable(available ? "schematica.gui.nochests" : "schematica.message.supplyUnavailable"),
                    this.x + 10, this.y + 12, this.w - 20, Ui.DIM);
        }
        if (available) {
            Ui.text(graphics, this.font, Component.translatable("schematica.gui.chestshint"), this.x, bottom() - 9, this.w, Ui.DIM);
        }
    }

    private double distance(final BlockPos pos) {
        return Math.sqrt(pos.distToCenterSqr(this.minecraft.player.position()));
    }

    static String direction(final Vec3 from, final BlockPos to) {
        final Vec3 way = to.getCenter().subtract(from);
        final double angle = Math.toDegrees(Math.atan2(-way.x, way.z));
        return DIRECTIONS[Math.floorMod(Mth.floor(angle / 45 + 0.5), 8)];
    }

    private final class ChestList extends UiList<Row> {
        ChestList(final int x, final int y, final int width, final int height) {
            super(x, y, width, height, 24);
        }

        void fill() {
            ChestsScreen.this.shown = Supplies.getChests();
            replaceEntries(ChestsScreen.this.shown.stream().sorted(Comparator.comparingDouble(ChestsScreen.this::distance)).map(Row::new).toList());
            clampScrollAmount();
        }
    }

    private final class Row extends ContainerObjectSelectionList.Entry<Row> {
        private final BlockPos pos;

        private final UiButton teleport;

        Row(final BlockPos pos) {
            this.pos = pos;
            this.teleport = new TeleportButton(() -> {
                Supplies.teleport(pos);
                onClose();
            });
        }

        @Override
        public void render(final GuiGraphics graphics, final int index, final int top, final int left, final int width, final int height,
                final int mouseX, final int mouseY, final boolean hovering, final float partialTick) {
            final var font = ChestsScreen.this.font;
            final var level = ChestsScreen.this.minecraft.level;
            // The client only knows blocks nearby.
            final BlockState state = level.isLoaded(this.pos) ? level.getBlockState(this.pos) : null;
            final boolean gone = state != null && state.isAir();
            final ItemStack icon = state == null ? ItemStack.EMPTY : new ItemStack(state.getBlock());
            if (icon.isEmpty()) {
                graphics.drawCenteredString(font, "?", left + 9, top + 6, gone ? Ui.RED : Ui.DIM);
            } else {
                graphics.renderItem(icon, left + 1, top + 2);
            }

            final double distance = distance(this.pos);

            final Component away = Component.translatable("schematica.gui.chestdistance", Ui.number(Math.round(distance)));
            final Component way = Component.translatable("schematica.gui.direction." + direction(ChestsScreen.this.minecraft.player.position(), this.pos));
            final int right = left + width - 28;
            this.teleport.setPosition(left + width - 21, top);
            this.teleport.render(graphics, mouseX, mouseY, partialTick);
            graphics.drawString(font, away, right - font.width(away), top + 1, Ui.TEXT);
            graphics.drawString(font, way, right - font.width(way), top + 11, Ui.DIM);

            final int space = width - 55 - Math.max(font.width(away), font.width(way));
            final Component name = gone ? Component.translatable("schematica.gui.chestgone")
                    : state == null ? Component.translatable("schematica.gui.chestfar") : state.getBlock().getName();
            Ui.text(graphics, font, Component.literal("X " + this.pos.getX() + "  Y " + this.pos.getY() + "  Z " + this.pos.getZ()), left + 21, top + 1, space, Ui.TEXT);
            Ui.text(graphics, font, name, left + 21, top + 11, space, gone ? Ui.RED : Ui.DIM);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(this.teleport);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(this.teleport);
        }
    }

    private static final class TeleportButton extends UiButton {
        private static final ItemStack PEARL = new ItemStack(Items.ENDER_PEARL);

        TeleportButton(final Runnable action) {
            super(0, 0, 20, 20, Component.translatable("schematica.gui.teleport"), action);
            this.active = Supplies.canTeleport();
            tooltip(Component.translatable(this.active ? "schematica.gui.teleport" : "schematica.gui.teleport.denied"));
        }

        @Override
        void renderFace(final GuiGraphics graphics) {
            graphics.renderItem(PEARL, getX() + 2, getY() + 2);
            if (!this.active) {
                graphics.fill(RenderType.guiOverlay(), getX() + 1, getY() + 1, getRight() - 1, getBottom() - 1, 0xB0262D3A);
            }
        }
    }
}
