package com.github.lunatrius.schematica.station;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.Map;
import java.util.Set;

/**
 * The lines of a sign are text in JSON. What a client sends could run commands when clicked, unfold into millions of
 * letters, or be so long that nobody can load the chunk any more, so only plain, short text gets through.
 */
final class SignText {
    /** A line that somebody typed has at most a few dozen letters. The rest is for colors. */
    private static final int MAX_LINE = 2048;
    private static final int MAX_DEPTH = 8;
    private static final int LINES = 4;
    private static final int MAX_COLOR = 32;
    private static final String EMPTY = "\"\"";
    /**
     * Not here: actions, everything the server would look up (selectors, scores, data of the world), and the arguments
     * of translations, because those can be used many times each.
     */
    private static final Set<String> KEPT = Set.of("text", "translate", "fallback", "keybind", "extra", "type",
            "color", "bold", "italic", "underlined", "strikethrough", "obfuscated", "font");

    private SignText() {}

    /** One side of a sign. */
    static CompoundTag onlyText(final CompoundTag side) {
        final CompoundTag result = new CompoundTag();
        final ListTag lines = side.getList("messages", Tag.TAG_STRING);
        final ListTag clean = new ListTag();
        for (int i = 0; i < LINES; i++) {
            clean.add(StringTag.valueOf(clean(lines.getString(i))));
        }
        result.put("messages", clean);
        final String color = side.getString("color");
        if (!color.isEmpty() && color.length() <= MAX_COLOR) {
            result.putString("color", color);
        }
        result.putBoolean("has_glowing_text", side.getBoolean("has_glowing_text"));
        return result;
    }

    private static String clean(final String line) {
        if (line.isEmpty() || line.length() > MAX_LINE) {
            return EMPTY;
        }
        try {
            return strip(JsonParser.parseString(line), 0).toString();
        } catch (final JsonParseException e) {
            return EMPTY;
        }
    }

    private static JsonElement strip(final JsonElement element, final int depth) {
        if (depth > MAX_DEPTH) {
            return JsonParser.parseString(EMPTY);
        }
        if (element instanceof JsonArray array) {
            final JsonArray result = new JsonArray();
            array.forEach(entry -> result.add(strip(entry, depth + 1)));
            return result;
        }
        if (element instanceof JsonObject object) {
            final JsonObject result = new JsonObject();
            for (final Map.Entry<String, JsonElement> entry : object.entrySet()) {
                if (KEPT.contains(entry.getKey())) {
                    result.add(entry.getKey(), strip(entry.getValue(), depth + 1));
                }
            }
            if (!result.has("text") && !result.has("translate") && !result.has("keybind")) {
                result.addProperty("text", "");
            }
            return result;
        }
        return element;
    }
}
