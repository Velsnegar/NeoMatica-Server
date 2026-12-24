package com.github.lunatrius.schematica;

import com.github.lunatrius.schematica.config.ClientConfig;
import com.github.lunatrius.schematica.config.ServerConfig;
import com.github.lunatrius.schematica.create.CreateSupport;
import com.github.lunatrius.schematica.station.StationContent;
import com.github.lunatrius.schematica.station.StationNetwork;
import com.github.lunatrius.schematica.supply.SupplyNetwork;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;

@Mod(Schematica.MODID)
public class Schematica {
    public static final String MODID = "schematica";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Schematica(final IEventBus modBus, final ModContainer container) {
        StationContent.register(modBus);
        if (ModList.get().isLoaded("create")) {
            CreateSupport.register(modBus);
        }
        modBus.addListener(SupplyNetwork::register);
        modBus.addListener(StationNetwork::register);
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        // Synced to clients by NeoForge, which replaces the old MessageCapabilities packet.
        container.registerConfig(ModConfig.Type.SERVER, ServerConfig.SPEC);
    }
}
