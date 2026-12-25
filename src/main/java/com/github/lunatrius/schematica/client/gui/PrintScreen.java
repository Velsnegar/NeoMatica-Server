package com.github.lunatrius.schematica.client.gui;

import com.github.lunatrius.schematica.client.printer.CreativePaste;
import com.github.lunatrius.schematica.client.printer.PrintEstimate;
import com.github.lunatrius.schematica.config.ClientConfig;
import com.github.lunatrius.schematica.config.ServerConfig;
import com.github.lunatrius.schematica.schematic.ReplaceMode;
import com.github.lunatrius.schematica.schematic.ReplaceMode.Decision;
import com.github.lunatrius.schematica.station.StationContent;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/** What the printer may do, what that means here, and the button to start it. */
public class PrintScreen extends ModScreen {
    private static final int RECOUNT_TICKS = 40;

    /** The last complete one, shown while the next one is counting. */
    private PrintEstimate estimate;
    private PrintEstimate next;
    private int ticks;
    private UiButton start;

    public PrintScreen() {
        super(Tab.PRINT);
    }

    @Override
    void initContent() {
        this.start = null;
        if (!CreativePaste.isPossible()) {
            return; // stations do it, see renderContent
        }
        final ReplaceMode[] modes = ReplaceMode.values();
        final int width = (this.w - (modes.length - 1) * GAP) / modes.length;
        for (int i = 0; i < modes.length; i++) {
            addRenderableWidget(modeButton(this.x + i * (width + GAP), width, modes[i]));
        }
        addToggle(0, "protectBlockEntities", ClientConfig.PROTECT_BLOCK_ENTITIES);

        this.start = addRenderableWidget(new UiButton(this.x, bottom() - 20, this.w, 20, Component.empty(), this::startOrStop));
        updateStart();
        if (this.estimate == null && this.next == null) {
            recount();
        }
    }

    private void addToggle(final int row, final String option, final ModConfigSpec.BooleanValue value) {
        final UiButton toggle = new ToggleRow(this.x, this.y + 62 + row * 14, this.w, Component.translatable("schematica.config." + option), value::get, () -> {
            value.set(!value.get());
            value.save();
            onOptionChanged();
        });
        addRenderableWidget(toggle.tooltip(Component.translatable("schematica.config." + option + ".tooltip")));
    }

    private void onOptionChanged() {
        this.estimate = null;
        recount();
    }

    private void recount() {
        this.next = new PrintEstimate(this.placement);
        proceed(20_000_000);
    }

    private void proceed(final long nanos) {
        if (this.next != null && this.next.proceed(nanos)) {
            this.estimate = this.next;
            this.next = null;
            this.ticks = 0;
        }
    }

    private void startOrStop() {
        if (CreativePaste.isRunning()) {
            CreativePaste.cancel();
        } else if (this.placement.isChanging()) {
            this.minecraft.player.displayClientMessage(Component.translatable("schematica.message.changing").withStyle(ChatFormatting.YELLOW), true);
        } else if (!this.placement.isHere()) {
            this.minecraft.player.displayClientMessage(Component.translatable("schematica.message.otherDimension").withStyle(ChatFormatting.YELLOW), false);
        } else if (ServerConfig.SPEC.isLoaded() && !ServerConfig.PRINTER_ENABLED.get()) {
            this.minecraft.player.displayClientMessage(Component.translatable("schematica.message.printerDisabled").withStyle(ChatFormatting.RED), true);
        } else {
            CreativePaste.start(this.placement);
            onClose();
        }
    }

    /** The key opens this tab, and pressed again it starts to print. */
    @Override
    void onOwnKey() {
        if (this.placement == null || !CreativePaste.isPossible()) {
            onClose();
        } else {
            startOrStop();
        }
    }

    private void updateStart() {
        final boolean running = CreativePaste.isRunning();
        this.start.setMessage(Component.translatable(running ? "schematica.gui.stopprint" : "schematica.gui.startprint"));
        this.start.fill(running ? Ui.STOP : Ui.GO);
    }

    @Override
    public void tick() {
        if (this.placement == null) {
            return;
        }
        if (CreativePaste.isPossible() != (this.start != null)) {
            rebuildWidgets(); // the game mode has changed
        }
        if (this.start == null) {
            return;
        }
        updateStart();
        if (this.next != null) {
            proceed(10_000_000);
        } else if (++this.ticks >= RECOUNT_TICKS && !CreativePaste.isRunning()) {
            this.next = new PrintEstimate(this.placement);
        }
    }

    @Override
    void renderContent(final GuiGraphics graphics, final int mouseX, final int mouseY) {
        if (this.start == null) {
            describeStation(graphics);
            return;
        }
        label(graphics, Component.translatable("schematica.gui.existingblocks"), this.x, this.y, Ui.DIM);
        final ReplaceMode mode = ClientConfig.REPLACE_MODE.get();
        graphics.drawWordWrap(this.font, mode.getDescription(), this.x, this.y + 39, this.w, 0xFF000000 | (mode == ReplaceMode.SOLID_WITH_EMPTY ? Ui.YELLOW : 0xD5DDEB));

        final int top = this.y + 82;
        final int width = (this.w - 3 * GAP) / 4;
        cell(graphics, 0, top, width, "place", Decision.PLACE, Ui.GREEN);
        cell(graphics, 1, top, width, "replace", Decision.REPLACE, Ui.YELLOW);
        cell(graphics, 2, top, width, "remove", Decision.REMOVE, Ui.RED);
        cell(graphics, 3, top, width, "blocked", Decision.BLOCKED, Ui.DIM);

        final int line = top + 27;
        if (CreativePaste.isRunning()) {
            Ui.box(graphics, this.x, line, this.w, 9, Ui.INSET, Ui.LINE);
            graphics.fill(this.x + 1, line + 1, this.x + 1 + Math.round((this.w - 2) * CreativePaste.getProgress()), line + 8, Ui.ACCENT);
        } else {
            final boolean partial = this.estimate != null && this.estimate.isPartial();
            Ui.text(graphics, this.font, Component.translatable(partial ? "schematica.gui.partial"
                    : "schematica.gui.creativeprint"), this.x, line, this.w, partial ? Ui.YELLOW : Ui.DIM);
        }
    }

    private void describeStation(final GuiGraphics graphics) {
        final List<ItemStack> icons = List.of(StationContent.STATION_ITEM.toStack(), StationContent.CABLE_ITEM.toStack(), new ItemStack(Items.COAL), ReplaceButton.WORLD);
        label(graphics, Component.translatable("schematica.gui.stationprint"), this.x, this.y, Ui.TEXT);
        for (int i = 0; i < icons.size(); i++) {
            final int top = this.y + 16 + i * 25;
            graphics.renderItem(icons.get(i), this.x, top);
            graphics.drawWordWrap(this.font, Component.translatable("schematica.gui.stationprint." + (i + 1)), this.x + 22, top, this.w - 22, 0xFF000000 | Ui.DIM);
        }
    }

    private void cell(final GuiGraphics graphics, final int index, final int top, final int width, final String key, final Decision decision, final int color) {
        final int left = this.x + index * (width + GAP);
        Ui.box(graphics, left, top, width, 24, Ui.INSET, Ui.LINE);
        final int count = this.estimate == null ? -1 : this.estimate.get(decision);
        graphics.drawCenteredString(this.font, count < 0 ? "..." : Ui.number(count), left + width / 2, top + 3, count <= 0 ? Ui.FAINT : color);
        graphics.drawCenteredString(this.font, Component.translatable("schematica.gui.estimate." + key), left + width / 2, top + 13, Ui.DIM);
    }

    private ReplaceButton modeButton(final int left, final int width, final ReplaceMode mode) {
        return new ReplaceButton(left, this.y + 11, width, mode, mode.getTranslatedName(), () -> ClientConfig.REPLACE_MODE.get() == mode, () -> {
            ClientConfig.REPLACE_MODE.set(mode);
            ClientConfig.REPLACE_MODE.save();
            onOptionChanged();
        });
    }
}
