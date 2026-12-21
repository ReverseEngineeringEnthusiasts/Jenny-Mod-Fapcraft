package com.trolmastercard.sexmod.registry;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.world.GoblinLairFeature;
import com.trolmastercard.sexmod.world.KoboldTribeFeature;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** World generation; where the features go is in {@code data/sexmod/worldgen} and {@code data/sexmod/neoforge/biome_modifier}. */
public final class ModFeatures {
    public static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, Fapcraft.MOD_ID);

    public static final DeferredHolder<Feature<?>, GoblinLairFeature> GOBLIN_LAIR = FEATURES.register("goblin_lair", GoblinLairFeature::new);

    public static final DeferredHolder<Feature<?>, KoboldTribeFeature> KOBOLD_TRIBE = FEATURES.register("kobold_tribe", KoboldTribeFeature::new);

    private ModFeatures() {
    }
}
