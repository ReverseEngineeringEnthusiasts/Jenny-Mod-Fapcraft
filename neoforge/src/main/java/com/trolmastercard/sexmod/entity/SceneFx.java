package com.trolmastercard.sexmod.entity;

import net.minecraft.network.chat.Component;

/**
 * Client-only scene effects that girls trigger from animation keyframes: dialogue, the horny
 * meter and the black transition screen. Common code calls {@link #get()}; the client entry
 * point installs the real implementation, a dedicated server keeps the no-op.
 */
public interface SceneFx {
    SceneFx NONE = new SceneFx() {
    };

    static SceneFx get() {
        return Holder.instance;
    }

    static void install(SceneFx fx) {
        Holder.instance = fx;
    }

    /** {@code <girl> line}, shown to the local player if they are near her. */
    default void say(BaseGirlEntity girl, Component line) {
    }

    /** {@code <partner> line}: what the scene partner says, shown near the girl. */
    default void partnerSays(BaseGirlEntity girl, Component line) {
    }

    /** Whether the local player is this girl's scene partner. */
    default boolean isLocalPartner(BaseGirlEntity girl) {
        return false;
    }

    default void meterShow(BaseGirlEntity girl) {
    }

    default void meterHide(BaseGirlEntity girl) {
    }

    default void meterReset(BaseGirlEntity girl) {
    }

    default void meterAdd(BaseGirlEntity girl, double amount) {
    }

    /** Fade to black and back (the 1.12.2 {@code bjcBlackScreen} keyframe). */
    default void fadeToBlack(BaseGirlEntity girl) {
    }

    final class Holder {
        private static SceneFx instance = NONE;

        private Holder() {
        }
    }
}
