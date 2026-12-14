package com.trolmastercard.sexmod.registry;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.trolmastercard.sexmod.Fapcraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jspecify.annotations.Nullable;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registers every sound in {@code sounds.json} and groups them the way 1.12.2's
 * {@code SoundHandler} arrays did.
 * <p>
 * A key such as {@code girls.jenny.huh.huh1} belongs to group {@code girls.jenny.huh}, index 1;
 * {@code SoundHandler.GIRLS_JENNY_HUH[1]} becomes {@code ModSounds.get("girls.jenny.huh", 1)} and
 * {@code SoundHandler.randomSound(GIRLS_JENNY_GIGGLE)} becomes {@code ModSounds.random("girls.jenny.giggle", random)}.
 */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, Fapcraft.MOD_ID);

    private static final Map<String, List<DeferredHolder<SoundEvent, SoundEvent>>> GROUPS = new HashMap<>();
    private static final Map<String, Integer> LAST_PICK = new ConcurrentHashMap<>();

    static {
        try (InputStream in = ModSounds.class.getResourceAsStream("/assets/" + Fapcraft.MOD_ID + "/sounds.json")) {
            if (in == null) {
                Fapcraft.LOGGER.error("sounds.json missing; no mod sounds registered");
            } else {
                JsonObject sounds = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                for (String key : sounds.keySet()) {
                    Identifier id = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, key);
                    DeferredHolder<SoundEvent, SoundEvent> holder = SOUNDS.register(key, () -> SoundEvent.createVariableRangeEvent(id));
                    int dot = key.lastIndexOf('.');
                    String group = dot < 0 ? key : key.substring(0, dot);
                    int index = trailingNumber(key);
                    List<DeferredHolder<SoundEvent, SoundEvent>> list = GROUPS.computeIfAbsent(group, g -> new ArrayList<>());
                    while (list.size() <= index) {
                        list.add(null);
                    }
                    list.set(index, holder);
                }
            }
        } catch (Exception e) {
            Fapcraft.LOGGER.error("Could not read sounds.json", e);
        }
    }

    private ModSounds() {
    }

    private static int trailingNumber(String key) {
        int end = key.length();
        int start = end;
        while (start > 0 && Character.isDigit(key.charAt(start - 1))) {
            start--;
        }
        return start == end ? 0 : Integer.parseInt(key.substring(start, end));
    }

    /** The {@code index}th sound of {@code group}, or {@code null} if it does not exist. */
    public static @Nullable SoundEvent get(String group, int index) {
        List<DeferredHolder<SoundEvent, SoundEvent>> list = GROUPS.get(group);
        if (list == null || index < 0 || index >= list.size() || list.get(index) == null) {
            return null;
        }
        return list.get(index).get();
    }

    /** A random sound of {@code group}, never the same one twice in a row (as in 1.12.2). */
    public static @Nullable SoundEvent random(String group, RandomSource random) {
        List<DeferredHolder<SoundEvent, SoundEvent>> list = GROUPS.get(group);
        if (list == null || list.isEmpty()) {
            return null;
        }
        int size = list.size();
        int last = LAST_PICK.getOrDefault(group, -1);
        int pick = random.nextInt(size);
        if (size > 1 && pick == last) {
            pick = (pick + 1 + random.nextInt(size - 1)) % size;
        }
        LAST_PICK.put(group, pick);
        DeferredHolder<SoundEvent, SoundEvent> holder = list.get(pick);
        return holder == null ? null : holder.get();
    }

    public static int size(String group) {
        List<DeferredHolder<SoundEvent, SoundEvent>> list = GROUPS.get(group);
        return list == null ? 0 : list.size();
    }
}
