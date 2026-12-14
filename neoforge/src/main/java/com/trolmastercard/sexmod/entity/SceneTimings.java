package com.trolmastercard.sexmod.entity;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.trolmastercard.sexmod.Fapcraft;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Reads keyframe timings out of the mod's own GeckoLib animation files so the SERVER can
 * drive scenes.
 * <p>
 * In 1.12.2 a scene advanced when the client's animation reached a sound keyframe such as
 * {@code stripDone}; the client then told the server which action came next. That let any
 * client set any girl's state. Here the server looks up the same keyframe times in the
 * animation JSON shipped in the jar (which a dedicated server also has) and advances the
 * scene itself, so the animations stay the single source of truth for timing.
 */
public final class SceneTimings {
    private static final Map<String, Map<String, Animation>> FILES = new ConcurrentHashMap<>();

    private SceneTimings() {
    }

    /** Ticks from the start of {@code animation} until the keyframe named {@code event}, if present. */
    public static OptionalInt eventTick(String file, String animation, String event) {
        Animation anim = animation(file, animation);
        if (anim == null) {
            return OptionalInt.empty();
        }
        Double seconds = anim.events.get(event.toLowerCase(Locale.ROOT));
        return seconds == null ? OptionalInt.empty() : OptionalInt.of(toTicks(seconds));
    }

    /**
     * Which occurrence of keyframe {@code event} fires {@code ticks} into {@code animation}: 0 for
     * the first, 1 for the second, ... or -1 if none does. Some animations repeat a keyframe,
     * e.g. {@code throwpearl} fires {@code pearl} at the throw and again at the landing.
     */
    public static int occurrenceAt(String file, String animation, String event, int ticks) {
        Animation anim = animation(file, animation);
        if (anim == null) {
            return -1;
        }
        java.util.List<Double> times = anim.allEvents.get(event.toLowerCase(Locale.ROOT));
        if (times == null) {
            return -1;
        }
        for (int i = 0; i < times.size(); i++) {
            if (toTicks(times.get(i)) == ticks) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Ticks until the animation's {@code ...Done} keyframe, falling back to its length.
     * Empty for animations with neither (pure loops), which only end on player input.
     */
    public static OptionalInt doneTick(String file, String animation) {
        Animation anim = animation(file, animation);
        if (anim == null) {
            return OptionalInt.empty();
        }
        if (anim.doneSeconds != null) {
            return OptionalInt.of(toTicks(anim.doneSeconds));
        }
        return anim.lengthSeconds == null ? OptionalInt.empty() : OptionalInt.of(toTicks(anim.lengthSeconds));
    }

    private static int toTicks(double seconds) {
        return Math.max(1, (int) Math.round(seconds * 20.0));
    }

    private static Animation animation(String file, String animation) {
        return FILES.computeIfAbsent(file, SceneTimings::load).get(animation);
    }

    /** {@code file} is a GeckoLib animation id path, e.g. {@code "jenny/jenny"}. */
    private static Map<String, Animation> load(String file) {
        String path = "/assets/" + Fapcraft.MOD_ID + "/geckolib/animations/" + file + ".animation.json";
        Map<String, Animation> result = new HashMap<>();
        try (InputStream in = SceneTimings.class.getResourceAsStream(path)) {
            if (in == null) {
                Fapcraft.LOGGER.error("Scene timings: missing animation file {}", path);
                return result;
            }
            JsonObject animations = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("animations");
            for (Map.Entry<String, JsonElement> entry : animations.entrySet()) {
                result.put(entry.getKey(), parse(entry.getValue().getAsJsonObject()));
            }
        } catch (Exception e) {
            Fapcraft.LOGGER.error("Scene timings: could not read {}", path, e);
        }
        return result;
    }

    private static Animation parse(JsonObject json) {
        Animation anim = new Animation();
        if (json.has("animation_length")) {
            anim.lengthSeconds = json.get("animation_length").getAsDouble();
        }
        JsonObject sounds = json.has("sound_effects") ? json.getAsJsonObject("sound_effects") : new JsonObject();
        for (Map.Entry<String, JsonElement> keyframe : sounds.entrySet()) {
            double time = Double.parseDouble(keyframe.getKey());
            JsonElement value = keyframe.getValue();
            JsonArray effects = value.isJsonArray() ? value.getAsJsonArray() : new JsonArray();
            if (value.isJsonObject()) {
                effects.add(value);
            }
            for (JsonElement effect : effects) {
                String name = effect.getAsJsonObject().get("effect").getAsString();
                String key = name.toLowerCase(Locale.ROOT);
                anim.events.merge(key, time, Math::min);
                anim.allEvents.computeIfAbsent(key, k -> new java.util.ArrayList<>()).add(time);
                if (key.endsWith("done") && (anim.doneSeconds == null || time < anim.doneSeconds)) {
                    anim.doneSeconds = time;
                }
            }
        }
        anim.allEvents.values().forEach(java.util.Collections::sort);
        return anim;
    }

    private static final class Animation {
        Double lengthSeconds;
        Double doneSeconds;
        final Map<String, Double> events = new HashMap<>();
        /** Every time each keyframe fires, sorted. */
        final Map<String, java.util.List<Double>> allEvents = new HashMap<>();
    }
}
