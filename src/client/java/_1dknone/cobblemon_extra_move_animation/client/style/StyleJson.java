package _1dknone.cobblemon_extra_move_animation.client.style;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the numbers out of an effect's style file. Anything missing or of the wrong kind falls back, so a
 * resource pack can override a single value and a typo never breaks a move.
 */
public final class StyleJson {

    private StyleJson() {
    }

    /** A size that follows a Pokemon's own: {@code scale * size + add}, kept within min..max. */
    public record Size(float scale, float add, float min, float max) {
        public float of(float size) {
            return Mth.clamp(scale * size + add, min, max);
        }
    }

    public static JsonObject object(JsonObject json, String key) {
        JsonElement element = json.get(key);
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : new JsonObject();
    }

    public static float number(JsonObject json, String key, float fallback) {
        JsonElement element = json.get(key);
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber() ? element.getAsFloat() : fallback;
    }

    public static float[] numbers(JsonObject json, String key, float[] fallback) {
        JsonElement element = json.get(key);
        if (element == null || !element.isJsonArray()) {
            return fallback;
        }
        List<Float> list = new ArrayList<>();
        for (JsonElement entry : element.getAsJsonArray()) {
            if (entry.isJsonPrimitive() && entry.getAsJsonPrimitive().isNumber()) {
                list.add(entry.getAsFloat());
            }
        }
        float[] values = new float[list.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = list.get(i);
        }
        return values;
    }

    public static String string(JsonObject json, String key, String fallback) {
        JsonElement element = json.get(key);
        return element != null && element.isJsonPrimitive() ? element.getAsString() : fallback;
    }

    public static Size size(JsonObject json, Size fallback) {
        float min = number(json, "min", fallback.min());
        return new Size(number(json, "scale", fallback.scale()), number(json, "add", fallback.add()),
                min, Math.max(min, number(json, "max", fallback.max())));
    }

    /** A list of effect ids (or just one). */
    public static List<ResourceLocation> locations(JsonObject json, String key) {
        JsonElement element = json.get(key);
        List<ResourceLocation> list = new ArrayList<>();
        if (element != null && element.isJsonArray()) {
            for (JsonElement entry : element.getAsJsonArray()) {
                add(list, entry);
            }
        } else if (element != null) {
            add(list, element);
        }
        return List.copyOf(list);
    }

    private static void add(List<ResourceLocation> list, JsonElement entry) {
        ResourceLocation id = entry.isJsonPrimitive() ? ResourceLocation.tryParse(entry.getAsString()) : null;
        if (id != null && !id.getPath().isEmpty()) {
            list.add(id);
        }
    }
}
