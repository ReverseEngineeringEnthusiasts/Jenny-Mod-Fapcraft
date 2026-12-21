package com.trolmastercard.sexmod.registry;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.entity.AllieEntity;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.entity.BeeGirlEntity;
import com.trolmastercard.sexmod.entity.BiaEntity;
import com.trolmastercard.sexmod.entity.EllieEntity;
import com.trolmastercard.sexmod.entity.EnergyBallEntity;
import com.trolmastercard.sexmod.entity.GalathEntity;
import com.trolmastercard.sexmod.entity.GoblinEntity;
import com.trolmastercard.sexmod.entity.JennyEntity;
import com.trolmastercard.sexmod.entity.KoboldEntity;
import com.trolmastercard.sexmod.entity.LunaEntity;
import com.trolmastercard.sexmod.entity.LunaHookEntity;
import com.trolmastercard.sexmod.entity.SlimeGirlEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    public static final DeferredRegister.Entities ENTITIES = DeferredRegister.createEntities(Fapcraft.MOD_ID);

    // Size and eye height as in 1.12.2 (setSize(0.49F, 1.95F), getEyeHeight() 1.64F).
    public static final DeferredHolder<EntityType<?>, EntityType<JennyEntity>> JENNY = ENTITIES.registerEntityType(
            "jenny", JennyEntity::new, MobCategory.CREATURE,
            builder -> builder.sized(0.49F, 1.95F).eyeHeight(1.64F).clientTrackingRange(10));
    // 1.12.2: the shared girl size; Ellie's eye height is 1.9 (1.53 crouched, not ported).
    public static final DeferredHolder<EntityType<?>, EntityType<EllieEntity>> ELLIE = ENTITIES.registerEntityType(
            "ellie", EllieEntity::new, MobCategory.CREATURE,
            builder -> builder.sized(0.49F, 1.95F).eyeHeight(1.9F).clientTrackingRange(10));

    // 1.12.2: setSize(0.49F, 1.65F); the NPC kept the default eye height (0.85 of the height).
    public static final DeferredHolder<EntityType<?>, EntityType<BiaEntity>> BIA = ENTITIES.registerEntityType(
            "bia", BiaEntity::new, MobCategory.CREATURE,
            builder -> builder.sized(0.49F, 1.65F).eyeHeight(1.4F).clientTrackingRange(10));

    // 1.12.2: the shared girl size and eye height. "slime_girl" keeps vanilla's "slime" name free.
    public static final DeferredHolder<EntityType<?>, EntityType<SlimeGirlEntity>> SLIME_GIRL = ENTITIES.registerEntityType(
            "slime_girl", SlimeGirlEntity::new, MobCategory.CREATURE,
            builder -> builder.sized(0.49F, 1.95F).eyeHeight(1.64F).clientTrackingRange(10));

    // 1.12.2: setSize(0.3F, 1.5F); the player form's eye height 1.3.
    public static final DeferredHolder<EntityType<?>, EntityType<BeeGirlEntity>> BEE = ENTITIES.registerEntityType(
            "bee", BeeGirlEntity::new, MobCategory.CREATURE,
            builder -> builder.sized(0.3F, 1.5F).eyeHeight(1.3F).clientTrackingRange(10));

    // 1.12.2: the shared girl size (LunaEntity never set its own) and eye height 1.34.
    public static final DeferredHolder<EntityType<?>, EntityType<LunaEntity>> LUNA = ENTITIES.registerEntityType(
            "luna", LunaEntity::new, MobCategory.CREATURE,
            builder -> builder.sized(0.49F, 1.95F).eyeHeight(1.34F).clientTrackingRange(10));

    // 1.12.2 set 0.5 x 1.0 (its lamp offset constant), which left most of her model unclickable;
    // she gets the shared girl size. Not saved: she only exists for one wish.
    public static final DeferredHolder<EntityType<?>, EntityType<AllieEntity>> ALLIE = ENTITIES.registerEntityType(
            "allie", AllieEntity::new, MobCategory.MISC,
            builder -> builder.sized(0.49F, 1.95F).eyeHeight(1.64F).clientTrackingRange(10).noSave());

    // 1.12.2: the shared girl size, eye height 1.9. Fire immune as her 1.12.2 damage rules had it.
    public static final DeferredHolder<EntityType<?>, EntityType<GalathEntity>> GALATH = ENTITIES.registerEntityType(
            "galath", GalathEntity::new, MobCategory.MONSTER,
            builder -> builder.sized(0.49F, 1.95F).eyeHeight(1.9F).clientTrackingRange(10).fireImmune());

    public static final DeferredHolder<EntityType<?>, EntityType<EnergyBallEntity>> ENERGY_BALL = ENTITIES.registerEntityType(
            "energy_ball", EnergyBallEntity::new, MobCategory.MISC,
            builder -> builder.sized(0.5F, 0.5F).clientTrackingRange(8).updateInterval(1).noSave().fireImmune());

    public static final DeferredHolder<EntityType<?>, EntityType<LunaHookEntity>> LUNA_HOOK = ENTITIES.registerEntityType(
            "luna_hook", LunaHookEntity::new, MobCategory.MISC,
            builder -> builder.sized(0.25F, 0.25F).clientTrackingRange(4).updateInterval(1).noSave());

    // 1.12.2: setSize(0.5F, 0.99F), eye height 0.75.
    public static final DeferredHolder<EntityType<?>, EntityType<GoblinEntity>> GOBLIN = ENTITIES.registerEntityType(
            "goblin", GoblinEntity::new, MobCategory.CREATURE,
            builder -> builder.sized(0.5F, 0.99F).eyeHeight(0.75F).clientTrackingRange(10).updateInterval(2));

    // 1.12.2: setSize(0.5F, 0.99F), eye height 0.94.
    public static final DeferredHolder<EntityType<?>, EntityType<KoboldEntity>> KOBOLD = ENTITIES.registerEntityType(
            "kobold", KoboldEntity::new, MobCategory.CREATURE,
            builder -> builder.sized(0.5F, 0.99F).eyeHeight(0.94F).clientTrackingRange(10));

    private ModEntities() {
    }

    static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(JENNY.get(), BaseGirlEntity.createAttributes().build());
        event.put(ELLIE.get(), BaseGirlEntity.createAttributes().build());
        event.put(BIA.get(), BaseGirlEntity.createAttributes().build());
        event.put(SLIME_GIRL.get(), BaseGirlEntity.createAttributes().build());
        event.put(BEE.get(), BeeGirlEntity.createBeeAttributes().build());
        event.put(LUNA.get(), BaseGirlEntity.createAttributes().build());
        event.put(GALATH.get(), GalathEntity.createGalathAttributes().build());
        event.put(GOBLIN.get(), BaseGirlEntity.createAttributes().build());
        event.put(KOBOLD.get(), KoboldEntity.createKoboldAttributes().build());
        event.put(ALLIE.get(), BaseGirlEntity.createAttributes().build());
    }
}
