package com.github.lunatrius.schematica.station;

import com.github.lunatrius.schematica.Schematica;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Everything the station adds to the game. */
public final class StationContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Schematica.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Schematica.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Schematica.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Schematica.MODID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Schematica.MODID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Schematica.MODID);

    public static final DeferredBlock<StationBlock> STATION = BLOCKS.registerBlock("print_station", StationBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5F).requiresCorrectToolForDrops().sound(SoundType.METAL)
                    .lightLevel(state -> state.getValue(StationBlock.LIGHT) == Light.OFF ? 0 : 7));
    public static final DeferredBlock<CableBlock> CABLE = BLOCKS.registerBlock("print_cable", CableBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(0.5F).sound(SoundType.COPPER).noOcclusion());
    public static final DeferredItem<BlockItem> STATION_ITEM = ITEMS.registerSimpleBlockItem(STATION);
    public static final DeferredItem<BlockItem> CABLE_ITEM = ITEMS.registerSimpleBlockItem(CABLE);
    public static final DeferredItem<WrenchItem> WRENCH = ITEMS.registerItem("wrench", WrenchItem::new, new Item.Properties().stacksTo(1));
    public static final List<DeferredItem<UpgradeItem>> UPGRADES;

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main",
            () -> CreativeModeTab.builder().title(Component.literal("NeoMatica")).icon(StationContent::icon).displayItems((parameters, output) -> showItems(output)).build());

    static {
        final List<DeferredItem<UpgradeItem>> upgrades = new ArrayList<>();
        for (int i = 1; i <= UpgradeItem.LEVELS; i++) {
            final int level = i;
            upgrades.add(ITEMS.registerItem("speed_upgrade_" + level, properties -> new UpgradeItem(level, properties), new Item.Properties().stacksTo(16)));
        }
        UPGRADES = List.copyOf(upgrades);
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StationBlockEntity>> STATION_ENTITY = BLOCK_ENTITIES.register("print_station",
            () -> new BlockEntityType<>(StationBlockEntity::new, Set.of(STATION.get()), null));
    public static final DeferredHolder<MenuType<?>, MenuType<StationMenu>> STATION_MENU = MENUS.register("print_station",
            () -> IMenuTypeExtension.create((id, inventory, data) -> new StationMenu(id, inventory, data.readBlockPos())));
    /** Heat left from the last fuel, so that breaking the station does not waste it. */
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> HEAT = COMPONENTS.registerComponentType("heat",
            builder -> builder.persistent(Codec.intRange(0, Integer.MAX_VALUE)).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** After a restart only the station itself is loaded. It asks for the rest again when it goes on. */
    static final TicketController CHUNKS = new TicketController(ResourceLocation.fromNamespaceAndPath(Schematica.MODID, "stations"), (level, helper) ->
            helper.getBlockTickets().forEach((pos, tickets) -> {
                final long own = ChunkPos.asLong(pos);
                for (final long chunk : tickets.nonTicking().toLongArray()) {
                    if (chunk != own) {
                        helper.removeTicket(pos, chunk, false);
                    }
                }
            }));

    private StationContent() {}

    private static ItemStack icon() {
        return STATION_ITEM.toStack();
    }

    private static void showItems(final CreativeModeTab.Output output) {
        output.accept(STATION_ITEM);
        output.accept(CABLE_ITEM);
        output.accept(WRENCH);
        UPGRADES.forEach(output::accept);
    }

    public static void register(final IEventBus modBus) {
        for (final DeferredRegister<?> register : List.of(BLOCKS, ITEMS, BLOCK_ENTITIES, MENUS, TABS, COMPONENTS)) {
            register.register(modBus);
        }
        modBus.addListener((final RegisterTicketControllersEvent event) -> event.register(CHUNKS));
        modBus.addListener(EventPriority.LOWEST, CableNetwork::onCapabilities);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, WrenchUse::onUse);
        NeoForge.EVENT_BUS.addListener(StationBlockEntity::onEntityJoin);
        // The first one takes much longer than all others, which is better now than while somebody plays.
        NeoForge.EVENT_BUS.addListener((final ServerStartedEvent event) -> FakePlayerFactory.getMinecraft(event.getServer().overworld()));
    }
}
