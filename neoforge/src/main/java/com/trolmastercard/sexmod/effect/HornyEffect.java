package com.trolmastercard.sexmod.effect;

import com.trolmastercard.sexmod.form.FormScenes;
import com.trolmastercard.sexmod.form.PlayerForms;
import com.trolmastercard.sexmod.registry.ModEffects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;

/**
 * The horny potion. A player may pick a form five seconds after drinking it; animals go into love
 * mode. It does nothing to anyone else: 1.12.2 also made the girls and villagers start a scene,
 * which is not ported (see CONTENT-EXCLUSIONS.md).
 */
public class HornyEffect extends MobEffect {
    public static final int DURATION = 3600;
    /** It wears off for a player once this much is left, or at once when it started with less. */
    public static final int PICK_AT = 3500;

    public HornyEffect() {
        super(MobEffectCategory.NEUTRAL, 16736968);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int tickCount, int amplification) {
        return true;
    }

    /** Returning false takes the effect off. */
    @Override
    public boolean applyEffectTick(ServerLevel level, LivingEntity mob, int amplification) {
        if (mob instanceof ServerPlayer player) {
            MobEffectInstance effect = player.getEffect(ModEffects.HORNY);
            if (effect != null && effect.getDuration() > PICK_AT || FormScenes.isBusy(player)) {
                return true;
            }
            PlayerForms.offerPick(player);
            return false;
        }
        if (mob instanceof Animal animal && !animal.isBaby()) {
            animal.setAge(0);
            animal.setInLove(level.getNearestPlayer(animal, 30.0));
        }
        return false;
    }
}
