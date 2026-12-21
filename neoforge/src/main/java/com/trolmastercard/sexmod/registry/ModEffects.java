package com.trolmastercard.sexmod.registry;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.effect.HornyEffect;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.Potions;
import net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEffects {
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, Fapcraft.MOD_ID);
    public static final DeferredRegister<Potion> POTIONS = DeferredRegister.create(Registries.POTION, Fapcraft.MOD_ID);

    public static final DeferredHolder<MobEffect, HornyEffect> HORNY = EFFECTS.register("horny_potion", HornyEffect::new);

    /** The bottle, its splash, lingering and arrow versions; the name keys come from {@code horny_potion}. */
    public static final DeferredHolder<Potion, Potion> HORNY_POTION = POTIONS.register("horny_potion", () -> new Potion("horny_potion",
            new MobEffectInstance(HORNY, HornyEffect.DURATION), new MobEffectInstance(MobEffects.NAUSEA, 200, 1)));

    private ModEffects() {
    }

    static void registerBrewing(RegisterBrewingRecipesEvent event) {
        event.getBuilder().addMix(Potions.MUNDANE, Items.POPPY, HORNY_POTION);
    }
}
