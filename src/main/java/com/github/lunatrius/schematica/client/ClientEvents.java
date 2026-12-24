package com.github.lunatrius.schematica.client;

import com.github.lunatrius.schematica.client.gui.ChestsScreen;
import com.github.lunatrius.schematica.client.gui.ControlScreen;
import com.github.lunatrius.schematica.client.gui.LoadScreen;
import com.github.lunatrius.schematica.client.gui.MaterialsScreen;
import com.github.lunatrius.schematica.client.gui.PrintScreen;
import com.github.lunatrius.schematica.client.gui.SaveScreen;
import com.github.lunatrius.schematica.client.gui.SwapScreen;
import com.github.lunatrius.schematica.client.printer.CreativePaste;
import com.github.lunatrius.schematica.client.render.FrameRenderer;
import com.github.lunatrius.schematica.client.render.SchematicRenderer;
import com.github.lunatrius.schematica.client.render.SelectionRenderer;
import com.github.lunatrius.schematica.config.ClientConfig;
import com.github.lunatrius.schematica.schematic.Schematic;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;

import java.util.function.Consumer;
import java.util.function.Supplier;

final class ClientEvents {
    private ClientEvents() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(ClientEvents::onClientTick);
        NeoForge.EVENT_BUS.addListener(ClientEvents::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(ClientEvents::onChunkLoad);
        NeoForge.EVENT_BUS.addListener(ClientEvents::onDebugText);
        NeoForge.EVENT_BUS.addListener(SchematicRenderer::onRenderStage);
        NeoForge.EVENT_BUS.addListener(SelectionRenderer::onRenderStage);
        NeoForge.EVENT_BUS.addListener(ToolHandler::onMouseButton);
        NeoForge.EVENT_BUS.addListener(ToolHandler::onScroll);
        NeoForge.EVENT_BUS.addListener(ToolHandler::onMovementInput);
        NeoForge.EVENT_BUS.addListener(ToolHandler::onRenderGui);
        NeoForge.EVENT_BUS.addListener(FrameRenderer::onRenderStage);
        NeoForge.EVENT_BUS.addListener(CreativePaste::onServerTick);
        NeoForge.EVENT_BUS.addListener(CreativePaste::onServerStopping);
        Supplies.register();
        StationClient.register();
        FrameRenderer.register();
    }

    private static void onClientTick(final ClientTickEvent.Post event) {
        openOnPress(KeyBindings.LOAD, LoadScreen::new);
        openOnPress(KeyBindings.SAVE, SaveScreen::new);
        openOnPress(KeyBindings.CONTROL, ControlScreen::new);
        openOnPress(KeyBindings.MATERIALS, MaterialsScreen::new);
        openOnPress(KeyBindings.SWAP, SwapScreen::new);
        openOnPress(KeyBindings.CHESTS, ChestsScreen::new);
        while (KeyBindings.PRINTER_TOGGLE.consumeClick()) {
            final Minecraft minecraft = Minecraft.getInstance();
            if (CreativePaste.isRunning()) {
                CreativePaste.cancel();
            } else if (minecraft.screen == null && minecraft.player != null) {
                minecraft.setScreen(new PrintScreen()); // the same key starts it there
            }
        }
        onPress(KeyBindings.LAYER_INC, placement -> changeLayer(placement, 1));
        onPress(KeyBindings.LAYER_DEC, placement -> changeLayer(placement, -1));
        onPress(KeyBindings.LAYER_TOGGLE, placement -> placement.setLayerMode(placement.getLayerMode().next()));
        onPress(KeyBindings.RENDER_TOGGLE, Placement::toggleVisible);
        onPress(KeyBindings.MOVE_HERE, placement -> placement.moveTo(Minecraft.getInstance().player));
        onPress(KeyBindings.PICK_BLOCK, placement -> PreviewPicker.pickFar());
        StationClient.onTick();
        FrameRenderer.onTick();
    }

    private static void openOnPress(final KeyMapping key, final Supplier<Screen> screen) {
        final Minecraft minecraft = Minecraft.getInstance();
        while (key.consumeClick()) {
            if (minecraft.screen == null && minecraft.player != null) {
                minecraft.setScreen(screen.get());
            }
        }
    }

    private static void onPress(final KeyMapping key, final Consumer<Placement> action) {
        while (key.consumeClick()) {
            final Placement placement = ClientSchematic.get();
            if (placement != null && Minecraft.getInstance().player != null) {
                action.accept(placement);
            }
        }
    }

    private static void changeLayer(final Placement placement, final int amount) {
        if (placement.getLayerMode() != LayerMode.ALL) {
            placement.setLayer(placement.getLayer() + amount);
        }
    }

    private static void onLoggingOut(final ClientPlayerNetworkEvent.LoggingOut event) {
        ClientSchematic.unload();
        AreaSelection.clear();
        Supplies.clear();
        StationClient.clear();
        FrameRenderer.clear();
    }

    private static void onChunkLoad(final ChunkEvent.Load event) {
        if (event.getLevel().isClientSide()) {
            SchematicRenderer.onWorldChunkLoaded(event.getChunk());
        }
    }

    private static void onDebugText(final CustomizeGuiOverlayEvent.DebugText event) {
        final Placement placement = ClientSchematic.get();
        if (placement != null && ClientConfig.SHOW_DEBUG_INFO.get() && Minecraft.getInstance().getDebugOverlay().showDebugScreen()) {
            final Schematic schematic = placement.getSchematic();
            event.getLeft().add("");
            event.getLeft().add("[NeoMatica] WHL: " + schematic.getWidth() + " / " + schematic.getHeight() + " / " + schematic.getLength()
                    + " @ " + placement.getOrigin().toShortString());
        }
    }
}
