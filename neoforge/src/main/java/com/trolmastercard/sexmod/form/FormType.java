package com.trolmastercard.sexmod.form;

import com.trolmastercard.sexmod.entity.AllieEntity;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.entity.BeeGirlEntity;
import com.trolmastercard.sexmod.entity.BiaEntity;
import com.trolmastercard.sexmod.entity.EllieEntity;
import com.trolmastercard.sexmod.entity.GoblinLook;
import com.trolmastercard.sexmod.entity.KoboldLook;
import com.trolmastercard.sexmod.entity.LunaEntity;
import com.trolmastercard.sexmod.entity.SlimeGirlEntity;
import com.trolmastercard.sexmod.registry.ModEntities;
import com.mojang.serialization.Codec;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.EntityType;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * The girls a player can turn into. {@code scenes} are the option ids another player may ask for;
 * Galath, the goblin and the kobold have none, like their NPCs (see CONTENT-EXCLUSIONS.md).
 */
public enum FormType implements StringRepresentable {
    JENNY(ModEntities.JENNY, 1.64F, false, "blowjob", "boobjob", "doggy"),
    ELLIE(ModEntities.ELLIE, 1.9F, false, EllieEntity.FACE_FUCK, EllieEntity.COWGIRL, EllieEntity.MISSIONARY),
    BIA(ModEntities.BIA, 1.5F, false, BiaEntity.HEAD_PAT, BiaEntity.ANAL, BiaEntity.DOGGY),
    SLIME(ModEntities.SLIME_GIRL, 1.64F, false, SlimeGirlEntity.BLOWJOB, SlimeGirlEntity.DOGGY),
    BEE(ModEntities.BEE, 1.3F, true, BeeGirlEntity.SEX),
    ALLIE(ModEntities.ALLIE, 1.63F, true, AllieEntity.DEEPTHROAT, AllieEntity.REVERSE_COWGIRL),
    LUNA(ModEntities.LUNA, 1.34F, false, LunaEntity.TOUCH_BOOBS, LunaEntity.HEAD_PAT, LunaEntity.SEX),
    KOBOLD(ModEntities.KOBOLD, 0.94F, false),
    GOBLIN(ModEntities.GOBLIN, 0.75F, false),
    GALATH(ModEntities.GALATH, 1.9F, true);

    public static final Codec<FormType> CODEC = StringRepresentable.fromEnum(FormType::values);

    private final Supplier<? extends EntityType<? extends BaseGirlEntity>> entity;
    public final float eyeHeight;
    /** Whether the form can fly, as in 1.12.2 (config {@code playerFormFlying}). */
    public final boolean flies;
    public final List<String> scenes;

    FormType(Supplier<? extends EntityType<? extends BaseGirlEntity>> entity, float eyeHeight, boolean flies, String... scenes) {
        this.entity = entity;
        this.eyeHeight = eyeHeight;
        this.flies = flies;
        this.scenes = List.of(scenes);
    }

    public EntityType<? extends BaseGirlEntity> entity() {
        return this.entity.get();
    }

    /** Whether her looks are drawn at random from genes. */
    public boolean hasLook() {
        return this == KOBOLD || this == GOBLIN;
    }

    public int randomLook(RandomSource random) {
        return switch (this) {
            case KOBOLD -> KoboldLook.random(random).pack32();
            case GOBLIN -> GoblinLook.random(random).pack();
            default -> 0;
        };
    }

    /** {@code look} as it is stored: any int a client sends becomes a look the game could have rolled. */
    public int validLook(int look) {
        return switch (this) {
            case KOBOLD -> KoboldLook.unpack(look).pack32();
            case GOBLIN -> GoblinLook.unpack(look).pack();
            default -> 0;
        };
    }

    /** Goblins and kobolds never undress; the rest of the exclusions have nothing to take off either. */
    public boolean undresses() {
        return !this.scenes.isEmpty();
    }

    @Override
    public String getSerializedName() {
        return this.name().toLowerCase(Locale.ROOT);
    }

    public static @Nullable FormType byId(String id) {
        for (FormType type : values()) {
            if (type.getSerializedName().equals(id)) {
                return type;
            }
        }
        return null;
    }

    /** The form that looks like {@code girl}. */
    public static @Nullable FormType of(BaseGirlEntity girl) {
        for (FormType type : values()) {
            if (type.entity() == girl.getType()) {
                return type;
            }
        }
        return null;
    }
}
