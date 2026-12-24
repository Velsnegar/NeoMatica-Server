package com.github.lunatrius.schematica.client;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.client.gui.StationScreen;
import com.github.lunatrius.schematica.client.render.SchematicRenderer;
import com.github.lunatrius.schematica.config.ClientConfig;
import com.github.lunatrius.schematica.create.HitchRenderer;
import com.github.lunatrius.schematica.station.StationContent;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Client entry point; never loaded on a dedicated server. */
@Mod(value = Schematica.MODID, dist = Dist.CLIENT)
public class SchematicaClient {
    public SchematicaClient(final IEventBus modEventBus, final ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);

        modEventBus.addListener(KeyBindings::register);
        modEventBus.addListener(SchematicaClient::onConfigLoading);
        modEventBus.addListener(SchematicaClient::onConfigReloading);
        modEventBus.addListener(SchematicaClient::onLoadComplete);
        modEventBus.addListener(SchematicaClient::onRegisterReloadListeners);
        modEventBus.addListener((final RegisterMenuScreensEvent event) -> event.register(StationContent.STATION_MENU.get(), StationScreen::new));
        if (ModList.get().isLoaded("create")) {
            HitchRenderer.register(modEventBus);
        }

        ClientEvents.register();
    }

    private static void onConfigLoading(final ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == ClientConfig.SPEC) {
            ClientConfig.refresh();
        }
    }

    private static void onConfigReloading(final ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == ClientConfig.SPEC) {
            ClientConfig.refresh();
            Minecraft.getInstance().execute(SchematicRenderer::rebuild);
        }
    }

    /** The meshes point into the texture atlas, which is arranged anew with every resource reload. */
    private static void onRegisterReloadListeners(final RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> SchematicRenderer.onResourcesReloaded());
    }

    private static void onLoadComplete(final FMLLoadCompleteEvent event) {
        if (ClientConfig.DUMP_BLOCK_LIST.get()) {
            BuiltInRegistries.BLOCK.forEach(block ->
                    block.getStateDefinition().getPossibleStates().forEach(state -> Schematica.LOGGER.info("{}", state)));
        }
    }
}
