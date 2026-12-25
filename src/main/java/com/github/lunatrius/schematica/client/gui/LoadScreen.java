package com.github.lunatrius.schematica.client.gui;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.client.ClientSchematic;
import com.github.lunatrius.schematica.config.ClientConfig;
import com.github.lunatrius.schematica.schematic.SchematicReader;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

/** Lists the schematic folder and loads the chosen file. */
public class LoadScreen extends ModScreen {
    private record FileInfo(Path path, String label, boolean isDirectory, long bytes) {}

    private final Path root = ClientConfig.getSchematicDirectory();
    private Path directory = this.root;
    private List<FileInfo> files = List.of();
    private EditBox search;
    private FileList list;
    private UiButton loadButton;

    public LoadScreen() {
        super(Tab.LOAD);
    }

    @Override
    void initContent() {
        final String text = this.search == null ? "" : this.search.getValue();
        this.search = addRenderableWidget(new EditBox(this.font, this.x, this.y, this.w, 16, Component.translatable("schematica.gui.search")));
        this.search.setHint(Component.translatable("schematica.gui.search").withColor(Ui.FAINT));
        this.search.setValue(text);
        this.search.setResponder(value -> this.list.fill());
        final FileList before = this.list;
        this.list = addRenderableWidget(new FileList(this.x, this.y + 32, this.w, this.h - 32 - 25));
        final int width = (this.w - GAP) / 2;
        addRenderableWidget(new UiButton(this.x, bottom() - 20, width, 20, Component.translatable("schematica.gui.openFolder"),
                () -> Util.getPlatform().openPath(this.directory)));
        this.loadButton = addRenderableWidget(new UiButton(this.x + this.w - width, bottom() - 20, width, 20, Component.translatable("schematica.gui.load"),
                () -> activate(this.list.getSelected())).fill(Ui.GO));
        if (before == null) {
            read();
        } else {
            this.list.fill();
            this.list.setScrollAmount(before.getScrollAmount());
            final FileInfo selected = before.getSelected() == null ? null : before.getSelected().file;
            this.list.children().stream().filter(entry -> entry.file == selected).findFirst().ifPresent(this.list::setSelected);
        }
    }

    private void read() {
        final List<FileInfo> found = new ArrayList<>();
        try {
            Files.createDirectories(this.root);
            // This way the folder tells the sizes too. Asking for each file takes long with hundreds of them.
            Files.walkFileTree(this.directory, EnumSet.of(FileVisitOption.FOLLOW_LINKS), 1, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(final Path path, final BasicFileAttributes attributes) {
                    final String name = path.getFileName().toString();
                    if (attributes.isDirectory()) {
                        found.add(new FileInfo(path, name + "/", true, 0));
                    } else if (attributes.isRegularFile() && SchematicReader.isSchematicFile(path)) {
                        found.add(new FileInfo(path, name, false, attributes.size()));
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(final Path path, final IOException e) throws IOException {
                    if (path.equals(LoadScreen.this.directory)) {
                        throw e;
                    }
                    return FileVisitResult.CONTINUE; // a link that leads nowhere, for example
                }
            });
        } catch (final IOException e) {
            Schematica.LOGGER.error("Could not list {}", this.directory, e);
        }
        found.sort(Comparator.comparing((FileInfo file) -> !file.isDirectory).thenComparing(FileInfo::label, String.CASE_INSENSITIVE_ORDER));
        if (!this.directory.equals(this.root)) {
            found.addFirst(new FileInfo(this.directory.getParent(), "..", true, 0));
        }
        this.files = found;
        this.list.fill();
    }

    private void activate(@Nullable final FileEntry entry) {
        if (entry == null) {
            return;
        }
        if (entry.file.isDirectory) {
            this.directory = entry.file.path;
            this.search.setValue("");
            read();
        } else {
            onClose();
            ClientSchematic.load(entry.file.path);
        }
    }

    @Override
    void renderContent(final GuiGraphics graphics, final int mouseX, final int mouseY) {
        final Path place = this.root.getParent() == null ? this.directory : this.root.getParent().relativize(this.directory);
        Ui.text(graphics, this.font, Component.literal(place.toString().replace('\\', '/') + "/"), this.x, this.y + 21, this.w, Ui.DIM);
        if (this.list.children().isEmpty()) {
            graphics.drawCenteredString(this.font, Component.translatable(this.files.isEmpty() ? "schematica.gui.emptyfolder" : "schematica.gui.nothingfound"),
                    this.x + this.w / 2, this.y + this.h / 2, Ui.DIM);
        }
    }

    private static String size(final long bytes) {
        return bytes < 1024 * 1024 ? Ui.number(Math.max(1, bytes / 1024)) + " KB" : String.format("%.1f MB", bytes / 1048576.0);
    }

    private final class FileList extends UiList<FileEntry> {
        FileList(final int x, final int y, final int width, final int height) {
            super(x, y, width, height, 20);
        }

        @Override
        public void setSelected(@Nullable final FileEntry entry) {
            super.setSelected(entry);
            LoadScreen.this.loadButton.active = entry != null;
        }

        void fill() {
            final String wanted = LoadScreen.this.search.getValue().strip().toLowerCase(Locale.ROOT);
            replaceEntries(LoadScreen.this.files.stream().filter(file -> file.label.toLowerCase(Locale.ROOT).contains(wanted)).map(FileEntry::new).toList());
            setSelected(null);
            setFocused(null);
            setScrollAmount(0);
        }
    }

    private final class FileEntry extends ContainerObjectSelectionList.Entry<FileEntry> {
        private final FileInfo file;
        private final ItemStack icon;
        private final UiButton button;
        private long lastClick;

        FileEntry(final FileInfo file) {
            this.file = file;
            this.icon = new ItemStack(file.isDirectory ? Items.CHEST : Items.FILLED_MAP);
            this.button = new UiButton(0, 0, 100, 19, Component.literal(file.label), this::click) {
                @Override
                protected void renderWidget(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick) {
                    final boolean chosen = LoadScreen.this.list.getSelected() == FileEntry.this;
                    if (chosen || isHoveredOrFocused()) {
                        Ui.box(graphics, getX(), getY(), getWidth(), getHeight(), chosen ? 0xFF2A5B8F : Ui.BUTTON, chosen ? Ui.ACCENT : Ui.LINE);
                    }
                    final var font = LoadScreen.this.font;
                    graphics.renderItem(FileEntry.this.icon, getX() + 2, getY() + 1);
                    final String detail = file.isDirectory ? "" : size(file.bytes);
                    graphics.drawString(font, detail, getRight() - 4 - font.width(detail), getY() + 6, Ui.DIM);
                    Ui.text(graphics, font, getMessage(), getX() + 22, getY() + 6, getWidth() - 32 - font.width(detail), Ui.TEXT);
                }
            };
        }

        /** A click selects, a second one opens. Folders open at once. */
        private void click() {
            final long now = Util.getMillis();
            final boolean twice = LoadScreen.this.list.getSelected() == this && now - this.lastClick < 400;
            this.lastClick = now;
            LoadScreen.this.list.setSelected(this);
            if (this.file.isDirectory || twice) {
                activate(this);
            }
        }

        @Override
        public void render(final GuiGraphics graphics, final int index, final int top, final int left, final int width, final int height,
                final int mouseX, final int mouseY, final boolean hovering, final float partialTick) {
            this.button.setPosition(left, top - 1);
            this.button.setWidth(width);
            this.button.render(graphics, mouseX, mouseY, partialTick);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(this.button);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(this.button);
        }
    }
}
