package com.github.lunatrius.schematica.create;

import com.github.lunatrius.schematica.config.ServerConfig;
import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.station.StationContent;
import com.simibubi.create.api.stress.BlockStressValues;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;

/** What the mod adds when Create is installed. Nothing in this package may be touched without Create. */
public final class CreateSupport {
    public static final String CREATE = "create";
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Schematica.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Schematica.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Schematica.MODID);

    public static final DeferredBlock<HitchBlock> HITCH = BLOCKS.registerBlock("rotation_hitch", HitchBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.5F).sound(SoundType.METAL).noOcclusion());
    public static final DeferredItem<BlockItem> HITCH_ITEM = ITEMS.registerSimpleBlockItem(HITCH);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HitchBlockEntity>> HITCH_ENTITY = BLOCK_ENTITIES.register("rotation_hitch",
            () -> new BlockEntityType<>(HitchBlockEntity::new, Set.of(HITCH.get()), null));

    private CreateSupport() {}

    public static void register(final IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        modBus.addListener((final FMLCommonSetupEvent event) -> BlockStressValues.IMPACTS.register(HITCH.get(), () -> ServerConfig.stress(0)));
        modBus.addListener((final BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey().equals(StationContent.TAB.getKey())) {
                event.insertAfter(StationContent.CABLE_ITEM.toStack(), HITCH_ITEM.toStack(), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
            }
        });
    }
}
