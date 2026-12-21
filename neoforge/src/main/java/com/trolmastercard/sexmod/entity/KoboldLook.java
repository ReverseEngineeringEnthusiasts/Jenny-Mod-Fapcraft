package com.trolmastercard.sexmod.entity;

import com.trolmastercard.sexmod.custom.LookField;
import net.minecraft.ChatFormatting;
import net.minecraft.util.RandomSource;

import java.util.List;

/**
 * How one kobold looks, packed into {@link BaseGirlEntity#DATA_VARIANT} (1.12.2's "DNA" string). The
 * body colour belongs to the tribe. {@code size} runs from 0 (smallest) to 15 (a leader); {@code pack}
 * is 0 backpack, 1 both, 2 tail pack, 3 none. 1.12.2's gene for the chest size is not ported.
 */
public record KoboldLook(int body, int eyes, int hornsUp, int hornsDown, int eyeSize, int armFreckles, int hipFreckles, int pack, int size) {
    /** 1.12.2's {@code EyeAndKoboldColor}: main colour, belly colour, chat colour. */
    private enum Color {
        GREEN(0x458D71, 0x5BA780, ChatFormatting.DARK_GREEN),
        YELLOW(0xF1B14D, 0xFFE2AA, ChatFormatting.YELLOW),
        RED(0xE61B39, 0xFDE8EF, ChatFormatting.RED),
        PURPLE(0xC494CF, 0xF6BC60, ChatFormatting.DARK_PURPLE),
        LIGHT_GREEN(0xAAD02F, 0xE6D668, ChatFormatting.GREEN),
        OLD_BLUE(0xAD8A80, 0x7697B4, ChatFormatting.LIGHT_PURPLE),
        DARK_GREY(0x5C5C6E, 0xC6C1A5, ChatFormatting.DARK_GRAY),
        BROWN(0xC89170, 0xFDE4C6, ChatFormatting.GOLD),
        DARK_BLUE(0x415474, 0x688992, ChatFormatting.DARK_BLUE),
        LIGHT_BLUE(0x64A3CE, 0x8AEBF2, ChatFormatting.DARK_AQUA),
        SILVER(0x888886, 0xFFFFFF, ChatFormatting.GRAY);

        private final int main;
        private final int belly;
        private final ChatFormatting chat;

        Color(int main, int belly, ChatFormatting chat) {
            this.main = 0xFF000000 | main;
            this.belly = 0xFF000000 | belly;
            this.chat = chat;
        }
    }

    private static final Color[] COLORS = Color.values();
    public static final int COLOR_COUNT = COLORS.length, MAX_SIZE = 15;

    /** What the girl wand's editor offers, as laid out in {@link #pack32}; the first two only for a player's own form. */
    public static final List<LookField> FIELDS = List.of(new LookField("body", 0, 4, COLOR_COUNT), new LookField("size", 22, 4, MAX_SIZE + 1),
            new LookField("eyes", 4, 4, COLOR_COUNT), new LookField("horns_up", 8, 3, 8), new LookField("horns_down", 11, 2, 3),
            new LookField("eye_size", 13, 3, 8), new LookField("arm_freckles", 16, 2, 3), new LookField("hip_freckles", 18, 2, 3), new LookField("pack", 20, 2, 4));

    public static KoboldLook random(RandomSource random) {
        return new KoboldLook(random.nextInt(COLOR_COUNT), random.nextInt(COLOR_COUNT), random.nextInt(8), random.nextInt(3), random.nextInt(8),
                random.nextInt(3), random.nextInt(3), random.nextInt(4), random.nextInt(MAX_SIZE));
    }

    public KoboldLook withBody(int color) {
        return new KoboldLook(color, this.eyes, this.hornsUp, this.hornsDown, this.eyeSize, this.armFreckles, this.hipFreckles, this.pack, this.size);
    }

    public KoboldLook withSize(int size) {
        return new KoboldLook(this.body, this.eyes, this.hornsUp, this.hornsDown, this.eyeSize, this.armFreckles, this.hipFreckles, this.pack, size);
    }

    public int pack32() {
        return this.body | this.eyes << 4 | this.hornsUp << 8 | this.hornsDown << 11 | this.eyeSize << 13 | this.armFreckles << 16
                | this.hipFreckles << 18 | this.pack << 20 | this.size << 22;
    }

    /** Any int gives a valid look, so a bad save cannot break rendering. */
    public static KoboldLook unpack(int packed) {
        return new KoboldLook((packed & 15) % COLOR_COUNT, (packed >> 4 & 15) % COLOR_COUNT, packed >> 8 & 7, (packed >> 11 & 3) % 3,
                packed >> 13 & 7, (packed >> 16 & 3) % 3, (packed >> 18 & 3) % 3, packed >> 20 & 3, packed >> 22 & 15);
    }

    /** Smaller kobolds are drawn at down to three quarters of the leader's size. */
    public float scale() {
        return 0.75F + 0.25F * this.size / MAX_SIZE;
    }

    /** 1.12.2: smaller kobolds sound higher. */
    public float pitch() {
        return 1.1F - 0.2F * this.size / MAX_SIZE;
    }

    public int bodyArgb() {
        return COLORS[this.body].main;
    }

    public int bellyArgb() {
        return COLORS[this.body].belly;
    }

    public int eyeArgb() {
        return COLORS[this.eyes].main;
    }

    public static int tribeArgb(int color) {
        return COLORS[Math.floorMod(color, COLOR_COUNT)].main;
    }

    public static ChatFormatting chatColor(int color) {
        return COLORS[Math.floorMod(color, COLOR_COUNT)].chat;
    }
}
