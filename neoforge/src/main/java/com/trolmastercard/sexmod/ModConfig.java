package com.trolmastercard.sexmod;

import net.neoforged.neoforge.common.ModConfigSpec;

/** {@code config/sexmod-common.toml}; replaces 1.12.2's {@code config/sexmod.json}. */
public final class ModConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    /** 1.12.2 {@code shouldGenBuildings}. */
    public static final ModConfigSpec.BooleanValue WORLD_GENERATION = BUILDER
            .comment("Whether new chunks can hold girl houses, goblin lairs and kobold tribes.")
            .define("worldGeneration", true);

    /** 1.12.2 {@code allowFlying}. */
    public static final ModConfigSpec.BooleanValue PLAYER_FORM_FLYING = BUILDER
            .comment("Whether players transformed into a bee, Allie or Galath can fly.")
            .define("playerFormFlying", true);

    public static final ModConfigSpec.BooleanValue GUIDE_BOOK = BUILDER
            .comment("Whether every player gets the guide book once per world.")
            .define("guideBook", true);

    static final ModConfigSpec SPEC = BUILDER.build();

    private ModConfig() {
    }
}
