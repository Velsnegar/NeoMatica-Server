package com.github.lunatrius.schematica.client.gui;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.client.Materials;
import com.github.lunatrius.schematica.client.Materials.Mark;
import com.github.lunatrius.schematica.client.Supplies;
import com.github.lunatrius.schematica.config.ClientConfig;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** What the schematic needs and what is still to be collected. */
public class MaterialsScreen extends ModScreen {
    private static final int REFRESH_TICKS = 20;

    private enum Sort {
        MISSING("schematica.gui.materialmissing"), NAME("schematica.gui.materialname"), AMOUNT("schematica.gui.materialamount");

        final Component title;

        Sort(final String key) {
            this.title = Component.translatable(key);
        }

        static Sort current() {
            for (final Sort sort : values()) {
                if (sort.name().equalsIgnoreCase(ClientConfig.SORT_TYPE.get())) {
                    return sort;
                }
            }
            return MISSING;
        }
    }

    private static final String[] NOTHING = { " " };
    private static boolean showHidden;
    private static boolean showCollected = true;

    private ItemList list;
    private int ticks;

    public MaterialsScreen() {
        super(Tab.MATERIALS);
    }

    @Override
    void initContent() {
        final double scroll = this.list == null ? 0 : this.list.getScrollAmount();
        if (this.list == null) {
            this.placement.getMaterials().startCounting();
            this.placement.getMaterials().continueCounting(this.placement, 5_000_000);
            Supplies.query();
        }
        this.list = addRenderableWidget(new ItemList(this.x, this.y + 21, this.w, this.h - 21 - 42));

        final int half = (this.w - GAP) / 2;
        final int right = this.x + this.w - half;
        final UiButton[] sort = new UiButton[1];
        sort[0] = addRenderableWidget(new UiButton(this.x, bottom() - 18, half, 18, sortText(), () -> {
            ClientConfig.SORT_TYPE.set(Sort.values()[(Sort.current().ordinal() + 1) % Sort.values().length].name().toLowerCase(Locale.ROOT));
            ClientConfig.SORT_TYPE.save();
            sort[0].setMessage(sortText());
            this.list.fill();
        }));
        addRenderableWidget(new UiButton(right, bottom() - 18, half, 18, Component.translatable("schematica.gui.materialdump"), this::dump));
        addRenderableWidget(new ToggleRow(this.x, bottom() - 36, half, Component.translatable("schematica.gui.showcollected"), () -> showCollected, () -> {
            showCollected = !showCollected;
            this.list.fill();
        }));
        addRenderableWidget(new ToggleRow(right, bottom() - 36, half, Component.translatable("schematica.gui.showhidden"), () -> showHidden, () -> {
            showHidden = !showHidden;
            this.list.fill();
        }));
        this.list.fill();
        this.list.setScrollAmount(scroll);
    }

    private static Component sortText() {
        return Component.translatable("schematica.gui.materialsort", Sort.current().title);
    }

    @Override
    public void tick() {
        if (this.placement == null) {
            return;
        }
        final Materials materials = this.placement.getMaterials();
        if (materials.isCounting()) {
            if (materials.continueCounting(this.placement, 5_000_000)) {
                this.list.fill();
            }
        } else if (++this.ticks % REFRESH_TICKS == 0) {
            Supplies.query();
            materials.startCounting();
        }
    }

    private void dump() {
        final Materials materials = this.placement.getMaterials();
        final String text = materials.getItems().stream().sorted(Comparator.comparing(item -> item.getDescription().getString()))
                .map(item -> materials.getRequired(item) + " x " + item.getDescription().getString()
                        + " (" + Component.translatable("schematica.gui.materialmissing").getString() + ": " + materials.getMissing(item) + ")")
                .collect(Collectors.joining("\n", "", "\n"));
        final Path file = this.minecraft.gameDirectory.toPath().resolve("schematica-materials.txt");
        try {
            Files.writeString(file, text);
            Util.getPlatform().openPath(file);
        } catch (final IOException e) {
            Schematica.LOGGER.error("Cannot write {}", file, e);
        }
    }

    private static boolean isCollected(final Materials materials, final Item item) {
        return materials.getMissing(item) == 0 || materials.has(Mark.CHECKED, item);
    }

    @Override
    void renderContent(final GuiGraphics graphics, final int mouseX, final int mouseY) {
        final Materials materials = this.placement.getMaterials();
        final List<Item> needed = materials.getItems().stream().filter(item -> !materials.has(Mark.IGNORED, item)).toList();
        final int collected = (int) needed.stream().filter(item -> isCollected(materials, item)).count();
        final boolean all = collected == needed.size();
        label(graphics, Component.translatable("schematica.gui.materialprogress", collected, needed.size()), this.x, this.y, all ? Ui.GREEN : Ui.TEXT);
        Ui.box(graphics, this.x, this.y + 11, this.w, 6, Ui.INSET, Ui.LINE);
        if (!needed.isEmpty()) {
            graphics.fill(this.x + 1, this.y + 12, this.x + 1 + (this.w - 2) * collected / needed.size(), this.y + 16, all ? 0xFF3FBF6F : Ui.ACCENT);
        }
        if (this.list.children().isEmpty()) {
            graphics.drawCenteredString(this.font, Component.translatable("schematica.gui.nothingfound"), this.x + this.w / 2, this.y + this.h / 2, Ui.DIM);
        }
    }

    private final class ItemList extends UiList<ItemEntry> {
        ItemList(final int x, final int y, final int width, final int height) {
            super(x, y, width, height, 22);
        }

        void fill() {
            final Materials materials = MaterialsScreen.this.placement.getMaterials();
            final Comparator<Item> byName = Comparator.comparing(item -> item.getDescription().getString());
            final Comparator<Item> order = switch (Sort.current()) {
                case NAME -> byName;
                case AMOUNT -> Comparator.<Item>comparingInt(materials::getRequired).reversed().thenComparing(byName);
                case MISSING -> Comparator.<Item>comparingInt(item -> materials.has(Mark.CHECKED, item) || materials.has(Mark.IGNORED, item) ? 0 : materials.getMissing(item))
                        .reversed().thenComparing(byName);
            };
            replaceEntries(materials.getItems().stream()
                    .filter(item -> showHidden || !materials.has(Mark.HIDDEN, item))
                    .filter(item -> showCollected || !isCollected(materials, item))
                    .sorted(order).map(item -> new ItemEntry(materials, item)).toList());
            clampScrollAmount();
        }
    }

    private final class ItemEntry extends ContainerObjectSelectionList.Entry<ItemEntry> {
        private final Materials materials;
        private final Item item;
        private final ItemStack stack;
        private final UiButton check;
        private final UiButton hide;
        private final UiButton ignore;

        ItemEntry(final Materials materials, final Item item) {
            this.materials = materials;
            this.item = item;
            this.stack = new ItemStack(item);
            this.check = new UiButton(0, 0, 16, 16, Component.translatable("schematica.gui.materialcheck"), () -> toggle(Mark.CHECKED));
            this.check.tooltip(this.check.getMessage());
            final boolean hidden = materials.has(Mark.HIDDEN, item);
            this.hide = new UiButton(0, 0, 18, 18, Component.translatable(hidden ? "schematica.gui.show" : "schematica.gui.hide"), () -> toggle(Mark.HIDDEN))
                    .glyph(Ui.EYE, hidden ? Ui.FAINT : Ui.TEXT);
            this.hide.tooltip(Component.translatable(hidden ? "schematica.gui.show" : "schematica.gui.hide.tooltip"));
            final boolean ignored = materials.has(Mark.IGNORED, item);
            this.ignore = new UiButton(0, 0, 18, 18, Component.translatable(ignored ? "schematica.gui.materialuse" : "schematica.gui.materialignore"), () -> toggle(Mark.IGNORED))
                    .glyph(Ui.BAN, ignored ? Ui.RED : Ui.TEXT);
            this.ignore.tooltip(Component.translatable(ignored ? "schematica.gui.materialuse.tooltip" : "schematica.gui.materialignore.tooltip"));
        }

        private void toggle(final Mark mark) {
            this.materials.toggle(mark, this.item);
            MaterialsScreen.this.list.fill();
        }

        @Override
        public void render(final GuiGraphics graphics, final int index, final int top, final int left, final int width, final int height,
                final int mouseX, final int mouseY, final boolean hovering, final float partialTick) {
            final boolean ignored = this.materials.has(Mark.IGNORED, this.item);
            final boolean complete = this.materials.getMissing(this.item) == 0;
            final boolean checked = this.materials.has(Mark.CHECKED, this.item);
            // Green: counted by the mod. Yellow: ticked by the player.
            this.check.glyph(complete || checked ? Ui.CHECK : NOTHING, complete ? Ui.GREEN : Ui.YELLOW);
            this.check.active = !complete && !ignored;
            this.check.setPosition(left, top + 1);
            this.check.render(graphics, mouseX, mouseY, partialTick);
            graphics.renderItem(this.stack, left + 20, top + 1);

            final int right = left + width - 38;
            this.hide.setPosition(right, top);
            this.hide.render(graphics, mouseX, mouseY, partialTick);
            this.ignore.setPosition(right + 20, top);
            this.ignore.render(graphics, mouseX, mouseY, partialTick);

            final int required = this.materials.getRequired(this.item);
            final int have = this.materials.getPlaced(this.item) + this.materials.getAvailable(this.item);
            final String amount = Ui.number(Math.min(have, required)) + " / " + Ui.number(required);
            final var font = MaterialsScreen.this.font;
            final int color = ignored ? Ui.FAINT : complete ? Ui.GREEN : checked ? Ui.YELLOW : Ui.TEXT;
            graphics.drawString(font, amount, right - 6 - font.width(amount), top + 5, color);
            final Component name = this.item.getDescription();
            Ui.text(graphics, font, name, left + 42, top + 5, right - 12 - font.width(amount) - (left + 42), color);

            if (mouseX >= left + 18 && mouseX < right - 4 && mouseY >= top && mouseY < top + height && hovering) {
                setTooltipForNextRenderPass(Component.translatable("schematica.gui.materialdetails", name, Ui.number(this.materials.getPlaced(this.item)),
                        Ui.number(Materials.countInInventory(MaterialsScreen.this.minecraft.player, this.item)), Ui.number(Supplies.count(this.item)),
                        Ui.number(this.materials.getMissing(this.item))));
            }
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(this.check, this.hide, this.ignore);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(this.check, this.hide, this.ignore);
        }
    }
}
