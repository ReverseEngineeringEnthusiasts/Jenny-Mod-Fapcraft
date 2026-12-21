package com.trolmastercard.sexmod.client;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The custom parts of the loaded resource packs: {@code assets/<namespace>/girl_parts/<name>.json},
 * described in {@code CUSTOM-PARTS.md}. 1.12.2 read its own folders and {@code .cfg} files, and could
 * be sent files by a server; vanilla's server resource packs do that now, and ask first.
 */
public final class GirlParts extends SimpleJsonResourceReloadListener<GirlParts.Part> {
    private static final Identifier ID = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "girl_parts");
    private static Map<Identifier, Part> parts = Map.of();

    /** Where a part goes. The names are bones every rig has; parts for the same one replace each other. */
    private static final Map<String, String> SLOTS = Map.of("head", "customHead", "left_foot", "customShoeL", "right_foot", "customShoeR",
            "left_hand", "customHandL", "right_hand", "customHandR");

    /**
     * @param model    GeckoLib model id, by default the part's own id
     * @param texture  by default {@code textures/girl_parts/<name>.png}
     * @param bone     a slot of {@link #SLOTS} or the name of a bone; without one, every bone of the
     *                 model goes onto the bone of the same name in the girl's rig
     * @param girls    entity ids ({@code jenny}, {@code slime_girl}); empty for all
     * @param hides    bones of the girl it covers
     * @param undressed whether it stays on when she is undressed
     */
    public record Part(Optional<Identifier> model, Optional<Identifier> texture, Optional<String> bone, List<String> girls, List<String> hides,
                       boolean undressed, boolean glowing, Optional<String> author) {
        static final Codec<Part> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Identifier.CODEC.optionalFieldOf("model").forGetter(Part::model),
                Identifier.CODEC.optionalFieldOf("texture").forGetter(Part::texture),
                Codec.STRING.optionalFieldOf("bone").forGetter(Part::bone),
                Codec.STRING.listOf().optionalFieldOf("girls", List.of()).forGetter(Part::girls),
                Codec.STRING.listOf().optionalFieldOf("hides", List.of()).forGetter(Part::hides),
                Codec.BOOL.optionalFieldOf("show_undressed", true).forGetter(Part::undressed),
                Codec.BOOL.optionalFieldOf("glowing", false).forGetter(Part::glowing),
                Codec.STRING.optionalFieldOf("author").forGetter(Part::author)
        ).apply(instance, Part::new));

        public Optional<String> rigBone() {
            return this.bone.map(bone -> SLOTS.getOrDefault(bone, bone));
        }
    }

    private GirlParts() {
        super(Part.CODEC, FileToIdConverter.json("girl_parts"));
    }

    static void register(AddClientReloadListenersEvent event) {
        event.addListener(ID, new GirlParts());
    }

    @Override
    protected void apply(Map<Identifier, Part> loaded, ResourceManager manager, ProfilerFiller profiler) {
        parts = Map.copyOf(loaded);
        if (!loaded.isEmpty()) {
            Fapcraft.LOGGER.info("Loaded {} custom girl parts", loaded.size());
        }
    }

    public static @Nullable Part get(Identifier id) {
        return parts.get(id);
    }

    public static boolean fits(Part part, BaseGirlEntity girl) {
        return girl.wearsParts() && (part.girls.isEmpty() || part.girls.contains(BuiltInRegistries.ENTITY_TYPE.getKey(girl.getType()).getPath()));
    }

    /** Every part {@code girl} can wear, by id. */
    public static List<Identifier> fitting(BaseGirlEntity girl) {
        return parts.entrySet().stream().filter(entry -> fits(entry.getValue(), girl)).map(Map.Entry::getKey)
                .sorted(Comparator.comparing(Identifier::toString)).toList();
    }

    /** The parts that come off when {@code id} goes on: the others in the same slot. */
    public static List<Identifier> replacedBy(Identifier id) {
        Part part = parts.get(id);
        if (part == null || part.bone.isEmpty() || !SLOTS.containsKey(part.bone.get())) {
            return List.of();
        }
        return parts.entrySet().stream().filter(entry -> !entry.getKey().equals(id) && entry.getValue().bone.equals(part.bone)).map(Map.Entry::getKey).toList();
    }

    /** A pack can translate {@code girl_part.<namespace>.<name>}; otherwise the file name is shown. */
    public static Component name(Identifier id) {
        String path = id.getPath().substring(id.getPath().lastIndexOf('/') + 1).replace('_', ' ');
        return Component.translatableWithFallback(id.toLanguageKey("girl_part"), path.isEmpty() ? path : Character.toUpperCase(path.charAt(0)) + path.substring(1));
    }
}
