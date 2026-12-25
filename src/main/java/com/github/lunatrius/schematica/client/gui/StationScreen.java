package com.github.lunatrius.schematica.client.gui;

import com.github.lunatrius.schematica.client.ClientSchematic;
import com.github.lunatrius.schematica.client.Materials;
import com.github.lunatrius.schematica.client.Placement;
import com.github.lunatrius.schematica.client.StationClient;
import com.github.lunatrius.schematica.schematic.ReplaceMode;
import com.github.lunatrius.schematica.station.Drive;
import com.github.lunatrius.schematica.station.StationMenu;
import com.github.lunatrius.schematica.station.StationMenu.Action;
import com.github.lunatrius.schematica.station.StationNetwork;
import com.github.lunatrius.schematica.station.StationNetwork.Status;
import com.github.lunatrius.schematica.station.StationStatus;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The controls of a station: what it does, what it waits for, its fuel, its upgrade and its look. */
public class StationScreen extends AbstractContainerScreen<StationMenu> {
    private static final int LEFT = 38;
    private static final int RIGHT = 228;
    private static final int WIDTH = 236;
    /** The list of materials and what to do with blocks in the way. Left out if the window is too small for it. */
    private static final int SIDE = WIDTH + 4;
    private static final int SIDE_WIDTH = 134;
    private static final int LIST_Y = 19;
    private static final int ROW = 18;
    private static final int ROWS = 6;
    private static final int COUNT_INTERVAL = 40;
    /** Chests, power and heat: where each of them begins, and where the next one would. */
    private static final int[] CELLS = { 0, 44, 128, 192 };
    private static final int CELL_Y = 77;
    private static final int CELL_HEIGHT = 24;

    /** @param have in the chests of the station */
    private record Row(Item item, int needed, int have) {
        int missing() {
            return Math.max(0, this.needed - this.have);
        }
    }

    private List<Row> rows = List.of();
    private int scroll;
    private int ticks;

    private UiButton main;
    private UiButton cancel;

    private UiButton skip;

    public StationScreen(final StationMenu menu, final Inventory inventory, final Component title) {
        super(menu, inventory, title);
        this.imageHeight = 236;
    }

    @Override
    protected void init() {
        final boolean side = this.width >= SIDE + SIDE_WIDTH;
        this.imageWidth = side ? SIDE + SIDE_WIDTH : WIDTH;
        super.init();
        if (side) {
            initSide(this.leftPos + SIDE + 5);
        }
        final int x = this.leftPos + LEFT;
        final int y = this.topPos + 104;
        this.main = addRenderableWidget(new UiButton(x, y, 128, 20, Component.empty(), this::pressMain));
        this.cancel = addRenderableWidget(new UiButton(x + 130, y, 60, 20, Component.translatable("schematica.station.cancel"), () -> send(Action.CANCEL)));
        this.skip = addRenderableWidget(new UiButton(x, y + 23, 156, 18, Component.translatable("schematica.station.skip"), () -> send(Action.SKIP)));
        this.skip.tooltip(Component.translatable("schematica.station.skip.tooltip"));
        this.skip.selectedIf(() -> status() != null && status().skipping());
        addRenderableWidget(new UiButton(x + 158, y + 23, 32, 18, Component.translatable("schematica.station.skin"), () -> send(Action.SKIN))
                .tooltip(Component.translatable("schematica.station.skin.tooltip")));
        update();
    }

    private void initSide(final int x) {
        final int width = (SIDE_WIDTH - 12) / 2;
        final int y = this.topPos + 143;
        for (final ReplaceMode mode : ReplaceMode.values()) {
            final int i = mode.ordinal();
            final Component tooltip = mode == ReplaceMode.KEEP_SOLID ? Component.translatable("schematica.station.keep")
                    : mode.getTranslatedName().copy().append("\n").append(mode.getDescription()).append("\n").append(Component.translatable("schematica.station.erased"));
            addRenderableWidget(new ReplaceButton(x + i % 2 * (width + 2), y + i / 2 * (ReplaceButton.HEIGHT + 2), width, mode, tooltip,
                    () -> status() != null && status().mode() == mode, () -> send(Action.of(mode))));
        }
        addRenderableWidget(new ToggleRow(x, y + 2 * (ReplaceButton.HEIGHT + 2) + 3, SIDE_WIDTH - 10, Component.translatable("schematica.station.protect"),
                () -> status() != null && status().protect(), () -> send(Action.PROTECT))
                .tooltip(Component.translatable("schematica.station.protect.tooltip")));
    }

    /** What the print still needs. Before it starts, what the hologram would need. */
    private void updateRows(final boolean job) {
        final List<StationNetwork.Material> known = StationClient.getMaterials(this.menu.containerId);
        final Placement placement = ClientSchematic.get();
        final List<Row> found = new ArrayList<>();
        if (known != null && job) {
            known.stream().filter(entry -> entry.needed() > 0).forEach(entry -> found.add(new Row(entry.item(), entry.needed(), entry.available())));
        } else if (known != null && placement != null) {
            final Map<Item, Integer> chests = new HashMap<>();
            known.forEach(entry -> chests.put(entry.item(), entry.available()));
            final Materials materials = placement.getMaterials();
            for (final Item item : materials.getItems()) {
                final int needed = materials.getRequired(item) - materials.getPlaced(item);
                if (needed > 0 && !materials.has(Materials.Mark.IGNORED, item)) {
                    found.add(new Row(item, needed, chests.getOrDefault(item, 0)));
                }
            }
            if (materials.isCounting()) {
                materials.continueCounting(placement, 2_000_000);
            } else if (this.ticks % COUNT_INTERVAL == 0) {
                materials.startCounting();
            }
        }
        found.sort(Comparator.comparingInt(Row::missing).thenComparingInt(Row::needed).reversed().thenComparing(row -> row.item().getDescription().getString()));
        this.rows = found;
        scrollBy(0);
        this.ticks++;
    }

    private void scrollBy(final int amount) {
        this.scroll = Math.clamp(this.scroll + amount, 0, Math.max(0, this.rows.size() - ROWS));
    }

    private boolean isOverList(final double mouseX, final double mouseY) {
        return this.imageWidth > WIDTH && mouseX >= this.leftPos + SIDE && mouseX < this.leftPos + this.imageWidth
                && mouseY >= this.topPos + LIST_Y && mouseY < this.topPos + LIST_Y + ROWS * ROW;
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double scrollX, final double scrollY) {
        if (isOverList(mouseX, mouseY)) {
            scrollBy(scrollY > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private void renderSide(final GuiGraphics graphics) {
        final int left = this.leftPos + SIDE;
        Ui.box(graphics, left, this.topPos, SIDE_WIDTH, this.imageHeight, Ui.PANEL, Ui.EDGE);
        graphics.fill(left + 1, this.topPos + 1, left + SIDE_WIDTH - 1, this.topPos + 16, Ui.HEADER);
        Ui.text(graphics, this.font, Component.translatable("schematica.station.materials"), left + 6, this.topPos + 5, SIDE_WIDTH - 12, Ui.TEXT);
        Ui.text(graphics, this.font, Component.translatable("schematica.station.existing"), left + 5, this.topPos + 132, SIDE_WIDTH - 10, Ui.DIM);
        if (this.rows.isEmpty()) {
            graphics.drawWordWrap(this.font, Component.translatable("schematica.station.materials.none"), left + 6, this.topPos + LIST_Y + 4, SIDE_WIDTH - 12, 0xFF000000 | Ui.DIM);
        }
        for (int i = 0; i < Math.min(ROWS, this.rows.size() - this.scroll); i++) {
            final Row row = this.rows.get(this.scroll + i);
            final int top = this.topPos + LIST_Y + i * ROW;
            graphics.renderItem(row.item().getDefaultInstance(), left + 4, top + 1);
            Ui.text(graphics, this.font, row.item().getDescription(), left + 23, top + 1, SIDE_WIDTH - 32, Ui.TEXT);
            Ui.text(graphics, this.font, Component.translatable("schematica.station.materials.amount", Ui.number(row.have()), Ui.number(row.needed())),
                    left + 23, top + 10, SIDE_WIDTH - 32, row.missing() == 0 ? Ui.GREEN : Ui.RED);
        }
        if (this.rows.size() > ROWS) {
            final int height = ROWS * ROW;
            final int bar = Math.max(8, height * ROWS / this.rows.size());
            final int top = this.topPos + LIST_Y + (height - bar) * this.scroll / (this.rows.size() - ROWS);
            graphics.fill(left + SIDE_WIDTH - 5, this.topPos + LIST_Y, left + SIDE_WIDTH - 3, this.topPos + LIST_Y + height, Ui.INSET);
            graphics.fill(left + SIDE_WIDTH - 5, top, left + SIDE_WIDTH - 3, top + bar, Ui.LINE);
        }
    }

    private void send(final Action action) {
        this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, action.ordinal());
    }

    private Status status() {
        return StationClient.getStatus(this.menu.containerId);
    }

    private void pressMain() {
        final Status status = status();
        if (status == null) {
            return;
        }
        if (!hasJob(status)) {
            StationClient.print(this.menu.containerId);
        } else {
            send(status.status() == StationStatus.PAUSED ? Action.RESUME : Action.PAUSE);
        }
    }

    private static boolean hasJob(final Status status) {
        return status.total() > 0 || status.status() == StationStatus.LOADING;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        update();
    }

    private void update() {
        final Status status = status();
        final boolean job = status != null && hasJob(status);
        final boolean paused = status != null && status.status() == StationStatus.PAUSED;
        this.main.setMessage(Component.translatable(!job ? "schematica.gui.startprint" : paused ? "schematica.station.resume" : "schematica.station.pause"));
        this.main.fill(!job || paused ? Ui.GO : Ui.BUTTON);
        this.main.active = status != null && !StationClient.isSending() && (job || ClientSchematic.get() != null);
        this.cancel.fill(Ui.STOP);
        this.cancel.active = job;

        this.skip.active = job;
        updateRows(job);
    }

    @Override
    protected void renderBg(final GuiGraphics graphics, final float partialTick, final int mouseX, final int mouseY) {
        Ui.box(graphics, this.leftPos, this.topPos, WIDTH, this.imageHeight, Ui.PANEL, Ui.EDGE);
        graphics.fill(this.leftPos + 1, this.topPos + 1, this.leftPos + WIDTH - 1, this.topPos + 16, Ui.HEADER);
        if (this.imageWidth > WIDTH) {
            renderSide(graphics);
        }
        for (final Slot slot : this.menu.slots) {
            Ui.box(graphics, this.leftPos + slot.x - 1, this.topPos + slot.y - 1, 18, 18, Ui.INSET, Ui.LINE);
        }
        if (!this.menu.getSlot(0).hasItem()) {
            graphics.renderFakeItem(Items.COAL.getDefaultInstance(), this.leftPos + StationMenu.FUEL_X, this.topPos + StationMenu.FUEL_Y);
            veil(graphics, StationMenu.FUEL_X, StationMenu.FUEL_Y);
        }
        if (!this.menu.getSlot(1).hasItem()) {
            graphics.renderFakeItem(com.github.lunatrius.schematica.station.StationContent.UPGRADES.getFirst().get().getDefaultInstance(), this.leftPos + StationMenu.UPGRADE_X, this.topPos + StationMenu.UPGRADE_Y);
            veil(graphics, StationMenu.UPGRADE_X, StationMenu.UPGRADE_Y);
        }
    }

    /** Dims the picture of what belongs into an empty slot. */
    private void veil(final GuiGraphics graphics, final int x, final int y) {
        graphics.fill(net.minecraft.client.renderer.RenderType.guiOverlay(), this.leftPos + x, this.topPos + y, this.leftPos + x + 16, this.topPos + y + 16, 0xB0131822);
    }

    @Override
    protected void renderLabels(final GuiGraphics graphics, final int mouseX, final int mouseY) {
        Ui.text(graphics, this.font, this.title, 8, 5, 140, Ui.TEXT);
        graphics.drawCenteredString(this.font, Component.translatable("schematica.station.fuel"), 20, 26, Ui.DIM);
        graphics.drawCenteredString(this.font, Component.translatable("schematica.station.upgrade"), 20, 64, Ui.DIM);
        final Status status = status();
        if (status == null) {
            return;
        }
        final int width = RIGHT - LEFT;
        final Component speed = Component.translatable("schematica.station.speed", status.speed());
        graphics.drawString(this.font, speed, RIGHT - this.font.width(speed), 5, Ui.DIM);

        final int color = switch (status.status().light) {
            case OFF -> Ui.DIM;
            case GREEN -> Ui.GREEN;
            case YELLOW -> Ui.YELLOW;
            case RED -> Ui.RED;
        };
        Ui.box(graphics, LEFT, 21, 8, 8, 0xFF000000 | color, Ui.EDGE);
        Ui.text(graphics, this.font, StationClient.isSending() ? Component.translatable("schematica.station.sending") : status.status().title(), LEFT + 12, 21, width - 12, color);
        graphics.drawWordWrap(this.font, detail(status), LEFT, 33, width, 0xFF000000 | Ui.TEXT);

        final float progress = StationClient.isSending() ? StationClient.getProgress() : status.total() == 0 ? 0 : (float) status.done() / status.total();
        Ui.box(graphics, LEFT, 63, width, 11, Ui.INSET, Ui.LINE);
        graphics.fill(LEFT + 1, 64, LEFT + 1 + Math.round((width - 2) * progress), 73, Ui.ACCENT);
        if (status.total() > 0) {
            final int percent = (int) (100L * status.done() / status.total());
            graphics.drawCenteredString(this.font, percent + "%  (" + Ui.number(status.done()) + " / " + Ui.number(status.total()) + ")", LEFT + width / 2, 65, Ui.TEXT);
        }
        final int supply = status.powered() ? Ui.GREEN : Ui.YELLOW;
        cell(graphics, 0, "chests", Component.literal(Ui.number(status.chests())), status.chests() > 0 ? Ui.GREEN : Ui.YELLOW);
        cell(graphics, 1, "power", power(status), supply);
        cell(graphics, 2, "heat", usesNoHeat(status) ? Component.translatable("schematica.station.supply.unused") : Component.literal(Ui.number(status.blocksOfHeat())), supply);
    }

    private void cell(final GuiGraphics graphics, final int index, final String label, final Component value, final int color) {
        final int x = LEFT + CELLS[index];
        final int width = CELLS[index + 1] - CELLS[index] - 2;
        Ui.box(graphics, x, CELL_Y, width, CELL_HEIGHT, Ui.INSET, Ui.LINE);
        Ui.text(graphics, this.font, Component.translatable("schematica.station.supply." + label), x + 4, CELL_Y + 3, width - 6, Ui.DIM);
        Ui.text(graphics, this.font, value, x + 4, CELL_Y + 13, width - 6, color);
    }

    private static boolean usesNoHeat(final Status status) {
        return status.freeFuel() || status.drive() == Drive.State.TURNING;
    }

    /** Where the power comes from, or why there is none. */
    private static Component power(final Status status) {
        return Component.translatable("schematica.station.supply." + (status.freeFuel() ? "creative" : status.drive() == Drive.State.TURNING ? "create"
                : status.powered() ? "fuel" : status.drive() == Drive.State.STOPPED ? "stopped" : "none"));
    }

    private void renderCellTooltip(final GuiGraphics graphics, final int mouseX, final int mouseY) {
        final Status status = status();
        final int x = mouseX - this.leftPos - LEFT;
        final int y = mouseY - this.topPos - CELL_Y;
        if (status == null || y < 0 || y >= CELL_HEIGHT || x < CELLS[1] || x >= CELLS[3] - 2) {
            return;
        }
        if (x < CELLS[2]) {
            graphics.renderTooltip(this.font, Component.translatable("schematica.station.supply.sources", status.heatSources()), mouseX, mouseY);
        } else if (!usesNoHeat(status)) {
            graphics.renderTooltip(this.font, Component.translatable("schematica.station.supply.left", Ui.number(status.blocksOfHeat())), mouseX, mouseY);
        }
    }

    private Component detail(final Status status) {
        final String at = status.pos().toShortString();
        final String key = status.status().key() + ".detail";
        return switch (status.status()) {
            case IDLE -> ClientSchematic.get() == null ? Component.translatable(key + ".none") : Component.translatable(key, ClientSchematic.get().getName());
            case PRINTING, CLEARING, LOADING, PAUSED -> status.skipped() == 0 ? Component.literal(status.name())
                    : Component.translatable("schematica.station.skipped", status.name(), status.skipped());
            case NO_FUEL -> Component.translatable(status.drive() == Drive.State.NONE ? key : key + ".drive");
            case NO_MATERIAL -> Component.translatable(key, status.item().getDescription(), at);
            default -> Component.translatable(key, at);
        };
    }

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        renderCellTooltip(graphics, mouseX, mouseY);
        if (isOverList(mouseX, mouseY)) {
            final int index = this.scroll + (mouseY - this.topPos - LIST_Y) / ROW;
            if (index < this.rows.size()) {
                final Row row = this.rows.get(index);
                graphics.renderComponentTooltip(this.font, List.of(row.item().getDescription(),
                        Component.translatable("schematica.station.materials.missing", Ui.number(row.missing())).withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
            }
        }
    }
}
