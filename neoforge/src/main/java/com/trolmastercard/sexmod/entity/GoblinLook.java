package com.trolmastercard.sexmod.entity;

import com.trolmastercard.sexmod.custom.LookField;
import net.minecraft.util.RandomSource;

import java.util.List;

/**
 * How one goblin looks, packed into {@link BaseGirlEntity#DATA_VARIANT} (1.12.2 kept it as a string
 * of ten numbers, the "DNA"). {@code trinkets*} are bit masks over the rings in each ear.
 */
public record GoblinLook(int ears, int earLeft, int earRight, int trinketsLeft, int trinketsRight, int hair, int hairColor, int skinColor, int eyeColor) {
    /** 1.12.2's {@code HairColor}, {@code SkinColor} and {@code EyeColor}. */
    private static final int[] HAIR = {rgb(103, 39, 123), rgb(251, 153, 56), rgb(30, 33, 38), rgb(88, 83, 186),
            rgb(63, 35, 34), rgb(247, 102, 109), rgb(241, 69, 49), rgb(75, 143, 106)};
    private static final int[] SKIN = {rgb(213, 239, 150), rgb(189, 165, 91), rgb(160, 183, 135), rgb(234, 176, 102), rgb(187, 203, 252)};
    private static final int[] EYES = {rgb(255, 0, 0), rgb(132, 30, 156), rgb(243, 247, 0), rgb(105, 60, 9), rgb(0, 206, 217), rgb(0, 0, 255)};

    /** What the girl wand's editor offers, as laid out in {@link #pack}. */
    public static final List<LookField> FIELDS = List.of(new LookField("ears", 0, 2, 4), new LookField("ear_left", 2, 2, 3), new LookField("ear_right", 4, 2, 3),
            new LookField("rings_left", 6, 4, 16), new LookField("rings_right", 10, 4, 16), new LookField("hair", 14, 3, 6),
            new LookField("hair_color", 17, 3, HAIR.length), new LookField("skin", 20, 3, SKIN.length), new LookField("eyes", 23, 3, EYES.length));

    private static int rgb(int r, int g, int b) {
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    public static GoblinLook random(RandomSource random) {
        return new GoblinLook(random.nextInt(4), random.nextInt(3), random.nextInt(3), random.nextInt(16) & random.nextInt(16),
                random.nextInt(16) & random.nextInt(16), random.nextInt(6), random.nextInt(HAIR.length), random.nextInt(SKIN.length), random.nextInt(EYES.length));
    }

    /** A clan shares its queen's skin colour. */
    public GoblinLook withSkin(int skin) {
        return new GoblinLook(this.ears, this.earLeft, this.earRight, this.trinketsLeft, this.trinketsRight, this.hair, this.hairColor, skin, this.eyeColor);
    }

    public int pack() {
        return this.ears | this.earLeft << 2 | this.earRight << 4 | this.trinketsLeft << 6 | this.trinketsRight << 10
                | this.hair << 14 | this.hairColor << 17 | this.skinColor << 20 | this.eyeColor << 23;
    }

    /** Any int gives a valid look, so a bad save cannot break rendering. */
    public static GoblinLook unpack(int packed) {
        return new GoblinLook(packed & 3, (packed >> 2 & 3) % 3, (packed >> 4 & 3) % 3, packed >> 6 & 15, packed >> 10 & 15,
                (packed >> 14 & 7) % 6, packed >> 17 & 7, (packed >> 20 & 7) % SKIN.length, (packed >> 23 & 7) % EYES.length);
    }

    public int hairArgb() {
        return HAIR[this.hairColor];
    }

    public int skinArgb() {
        return SKIN[this.skinColor];
    }

    public int eyeArgb() {
        return EYES[this.eyeColor];
    }
}
