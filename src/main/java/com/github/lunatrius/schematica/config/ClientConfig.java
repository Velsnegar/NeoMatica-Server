package com.github.lunatrius.schematica.config;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.schematic.ReplaceMode;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public final class ClientConfig {
    private static final String LANG = "schematica.config.";
    private static final String DEFAULT_DIRECTORY = "./schematics";
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    // general
    public static final ModConfigSpec.ConfigValue<String> SCHEMATIC_DIRECTORY;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> EXTRA_AIR_BLOCKS;
    public static final ModConfigSpec.ConfigValue<String> SORT_TYPE;
    // render
    public static final ModConfigSpec.BooleanValue ALPHA_ENABLED;
    public static final ModConfigSpec.DoubleValue ALPHA;
    public static final ModConfigSpec.BooleanValue HIGHLIGHT;
    public static final ModConfigSpec.BooleanValue HIGHLIGHT_AIR;
    public static final ModConfigSpec.DoubleValue BLOCK_DELTA;
    public static final ModConfigSpec.IntValue RENDER_DISTANCE;
    // printer
    public static final ModConfigSpec.EnumValue<ReplaceMode> REPLACE_MODE;
    public static final ModConfigSpec.BooleanValue PROTECT_BLOCK_ENTITIES;
    public static final ModConfigSpec.BooleanValue PASTE_COMMANDS;
    // tool
    public static final ModConfigSpec.BooleanValue TOOL_ENABLED;
    public static final ModConfigSpec.ConfigValue<String> TOOL_ITEM;
    // debug
    public static final ModConfigSpec.BooleanValue DUMP_BLOCK_LIST;
    public static final ModConfigSpec.BooleanValue SHOW_DEBUG_INFO;

    public static final ModConfigSpec SPEC;

    private static volatile Set<Block> extraAirBlocks = Set.of();

    static {
        push("general");
        SCHEMATIC_DIRECTORY = option("schematicDirectory", "Schematic directory. Relative paths start at the game directory.")
                .define("schematicDirectory", DEFAULT_DIRECTORY, value -> value instanceof String path && isPath(path));
        EXTRA_AIR_BLOCKS = option("extraAirBlocks", "Extra blocks to consider as air for the schematic renderer.")
                .defineListAllowEmpty("extraAirBlocks", List.of(), () -> "",
                        value -> value instanceof String name && ResourceLocation.tryParse(name) != null);
        SORT_TYPE = option("sortType", "Default sort type for the material list.").define("sortType", "");
        TOOL_ENABLED = option("toolEnabled", "Select areas and move the schematic while holding the tool item.").define("toolEnabled", true);
        // Under another name than in the edition without items, where it is a stick.
        TOOL_ITEM = option("wrenchItem", "The item used as the tool.")
                .define("wrenchItem", Schematica.MODID + ":wrench", value -> value instanceof String name && ResourceLocation.tryParse(name) != null);
        BUILDER.pop();

        push("render");
        ALPHA_ENABLED = option("alphaEnabled", "Enable transparent textures.").define("alphaEnabled", false);
        ALPHA = option("alpha", "Alpha value used when rendering the schematic (1.0 = opaque, 0.5 = half transparent, 0.0 = transparent).")
                .defineInRange("alpha", 1.0, 0.0, 1.0);
        HIGHLIGHT = option("highlight", "Highlight invalid placed blocks and to be placed blocks.").define("highlight", true);
        HIGHLIGHT_AIR = option("highlightAir", "Highlight blocks that should be air.").define("highlightAir", true);
        BLOCK_DELTA = option("blockDelta", "Delta value used for highlighting (if you experience z-fighting increase this).")
                .defineInRange("blockDelta", 0.005, 0.0, 0.2);
        RENDER_DISTANCE = option("renderDistance", "Schematic render distance.").defineInRange("renderDistance", 8, 2, 16);
        BUILDER.pop();

        push("printer");
        REPLACE_MODE = option("replaceMode", "What the printer may do to blocks that are already there.").defineEnum("replaceMode", ReplaceMode.KEEP_SOLID);
        PROTECT_BLOCK_ENTITIES = option("protectBlockEntities", "The printer never replaces blocks that hold data, such as chests.").define("protectBlockEntities", true);
        PASTE_COMMANDS = option("pasteCommands", "In creative mode, keep the commands in command blocks. Only for schematics you trust.").define("pasteCommands", false);
        BUILDER.pop();

        push("debug");
        DUMP_BLOCK_LIST = option("dumpBlockList", "Dump all block states on startup.").gameRestart().define("dumpBlockList", false);
        SHOW_DEBUG_INFO = option("showDebugInfo", "Display extra information on the debug screen (F3).").define("showDebugInfo", true);
        BUILDER.pop();

        SPEC = BUILDER.build();
    }

    private ClientConfig() {}

    private static void push(final String category) {
        BUILDER.translation(LANG + "category." + category).push(category);
    }

    private static ModConfigSpec.Builder option(final String name, final String comment) {
        return BUILDER.comment(comment).translation(LANG + name);
    }

    /** Rebuilds values derived from the raw config. */
    public static void refresh() {
        extraAirBlocks = EXTRA_AIR_BLOCKS.get().stream()
                .map(ResourceLocation::parse)
                .map(BuiltInRegistries.BLOCK::get)
                .filter(block -> block != Blocks.AIR)
                .collect(Collectors.toUnmodifiableSet());
    }

    public static boolean isExtraAirBlock(final Block block) {
        return extraAirBlocks.contains(block);
    }

    public static boolean isToolItem(final Item item) {
        return BuiltInRegistries.ITEM.getKey(item).equals(ResourceLocation.tryParse(TOOL_ITEM.get()));
    }

    public static Path getSchematicDirectory() {
        // Also checked here, because a value set while the game runs is not corrected.
        final String directory = SCHEMATIC_DIRECTORY.get();
        return FMLPaths.GAMEDIR.get().resolve(isPath(directory) ? directory : DEFAULT_DIRECTORY).toAbsolutePath().normalize();
    }

    static boolean isPath(final String text) {
        try {
            Path.of(text);
            return true;
        } catch (final InvalidPathException e) {
            return false;
        }
    }
}
