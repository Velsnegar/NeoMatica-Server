package com.github.lunatrius.schematica.client.gui;

import com.github.lunatrius.schematica.schematic.BlockSwaps;
import com.github.lunatrius.schematica.schematic.BlockSwaps.Source;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Chooses the block that takes the place of another. */
class BlockPickerScreen extends ModScreen {
    private static final int CELL = 20;

    /** @param similarity to the block it takes the place of */
    private record Choice(Block block, ItemStack icon, String id, String name, int similarity) {}

    private final SwapScreen parent;
    private final Source source;
    private final Consumer<Block> onChoose;
    private final List<Choice> choices = new ArrayList<>();
    private EditBox search;
    private Grid grid;

    BlockPickerScreen(final SwapScreen parent, final Source source, final Consumer<Block> onChoose) {
        super(Tab.SWAP);
        this.parent = parent;
        this.source = source;
        this.onChoose = onChoose;
        final List<String> wanted = words(source.id());
        BuiltInRegistries.BLOCK.forEach(block -> {
            final ItemStack icon = new ItemStack(block.asItem());
            // Signs on walls and the like share the item of the block they belong to.
            if (!icon.isEmpty() && Block.byItem(block.asItem()) == block && source.accepts(block) && block != source.block()) {
                final String id = BlockSwaps.id(block);
                this.choices.add(new Choice(block, icon, id, block.getName().getString(), similarity(wanted, words(id))));
            }
        });
        // Stairs for stairs, ores for ores: what shares words with the name of the original comes first.
        this.choices.sort(Comparator.comparingInt(choice -> -choice.similarity));
    }

    private static List<String> words(final String id) {
        return List.of(id.substring(id.indexOf(':') + 1).split("[_/]"));
    }

    private static int similarity(final List<String> wanted, final List<String> words) {
        // The last word usually says what it is.
        // An unknown block from a strange file may have no words at all.
        return (int) words.stream().filter(wanted::contains).count()
                + (!wanted.isEmpty() && !words.isEmpty() && wanted.getLast().equals(words.getLast()) ? 2 : 0);
    }

    @Override
    void initContent() {
        final String text = this.search == null ? "" : this.search.getValue();
        this.search = addRenderableWidget(new EditBox(this.font, this.x, this.y + 14, this.w, 16, Component.translatable("schematica.gui.search")));
        this.search.setHint(Component.translatable("schematica.gui.search").withColor(Ui.FAINT));
        this.search.setValue(text);
        this.search.setResponder(value -> {
            this.grid.fill();
            this.grid.setScrollAmount(0);
        });
        final double scroll = this.grid == null ? 0 : this.grid.getScrollAmount();
        this.grid = addRenderableWidget(new Grid(this.x, this.y + 34, this.w, this.h - 34 - 24));
        this.grid.fill();
        this.grid.setScrollAmount(scroll);
        final int width = (this.w - GAP) / 2;
        addRenderableWidget(new UiButton(this.x, bottom() - 20, width, 20, Component.translatable("schematica.gui.leaveout"), () -> choose(Blocks.AIR)));
        addRenderableWidget(new UiButton(this.x + this.w - width, bottom() - 20, width, 20, CommonComponents.GUI_BACK, this::onClose));
        setInitialFocus(this.search);
    }

    private void choose(final Block block) {
        this.onChoose.accept(block);
        onClose();
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    @Override
    void renderContent(final GuiGraphics graphics, final int mouseX, final int mouseY) {
        Ui.text(graphics, this.font, Component.translatable("schematica.gui.swapfor", SwapScreen.name(this.source)), this.x, this.y + 1, this.w, Ui.TEXT);
        if (this.grid.children().isEmpty()) {
            graphics.drawCenteredString(this.font, Component.translatable("schematica.gui.nothingfound"), this.x + this.w / 2, this.y + this.h / 2, Ui.DIM);
        }
    }

    private final class Grid extends UiList<GridRow> {
        Grid(final int x, final int y, final int width, final int height) {
            super(x, y, width, height, CELL);
        }

        void fill() {
            final String wanted = BlockPickerScreen.this.search.getValue().strip().toLowerCase(Locale.ROOT);
            final List<Choice> found = BlockPickerScreen.this.choices.stream()
                    .filter(choice -> choice.name.toLowerCase(Locale.ROOT).contains(wanted) || choice.id.contains(wanted)).toList();
            final int columns = Math.max(1, getRowWidth() / CELL);
            final List<GridRow> rows = new ArrayList<>();
            for (int i = 0; i < found.size(); i += columns) {
                rows.add(new GridRow(found.subList(i, Math.min(found.size(), i + columns))));
            }
            replaceEntries(rows);
        }
    }

    private final class GridRow extends ContainerObjectSelectionList.Entry<GridRow> {
        private final List<UiButton> buttons = new ArrayList<>();

        GridRow(final List<Choice> choices) {
            for (final Choice choice : choices) {
                this.buttons.add(new UiButton(0, 0, CELL - 1, CELL - 1, Component.literal(choice.name), () -> choose(choice.block)) {
                    @Override
                    protected void renderWidget(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick) {
                        if (isHoveredOrFocused()) {
                            Ui.box(graphics, getX(), getY(), getWidth(), getHeight(), Ui.BUTTON_HOVER, Ui.ACCENT);
                        }
                        graphics.renderItem(choice.icon, getX() + 1, getY() + 1);
                        if (isHovered()) {
                            setTooltipForNextRenderPass(Component.literal(choice.name).append("\n").append(Component.literal(choice.id).withColor(Ui.DIM)));
                        }
                    }
                });
            }
        }

        @Override
        public void render(final GuiGraphics graphics, final int index, final int top, final int left, final int width, final int height,
                final int mouseX, final int mouseY, final boolean hovering, final float partialTick) {
            for (int i = 0; i < this.buttons.size(); i++) {
                this.buttons.get(i).setPosition(left + i * CELL, top);
                this.buttons.get(i).render(graphics, mouseX, mouseY, partialTick);
            }
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return this.buttons;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return this.buttons;
        }
    }
}
