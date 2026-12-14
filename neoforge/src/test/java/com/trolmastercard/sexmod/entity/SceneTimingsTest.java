package com.trolmastercard.sexmod.entity;

import org.junit.jupiter.api.Test;

import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Checks the server reads scene timing from the shipped (migrated) Jenny animation file. */
class SceneTimingsTest {
    private static final String FILE = JennyEntity.ANIMATION_FILE;

    @Test
    void stripEndsOnItsDoneKeyframe() {
        // strip: becomeNude at 3.0 s, stripDone at 5.0 s
        assertEquals(OptionalInt.of(60), SceneTimings.eventTick(FILE, "animation.jenny.strip", "becomeNude"));
        assertEquals(OptionalInt.of(100), SceneTimings.doneTick(FILE, "animation.jenny.strip"));
    }

    @Test
    void doneKeyframeWinsOverLength() {
        // blowjobintro is 49.28 s long with bjiDone at 49.24 s
        assertEquals(OptionalInt.of(985), SceneTimings.doneTick(FILE, "animation.jenny.blowjobintro"));
        // payment: paymentDone at 9.16 s
        assertEquals(OptionalInt.of(183), SceneTimings.doneTick(FILE, "animation.jenny.payment"));
    }

    @Test
    void earliestDoneKeyframeWins() {
        // paizuri_cum has bjcDone at 10.16 s and paizuri_cumDone at 11.32 s
        assertEquals(OptionalInt.of(203), SceneTimings.doneTick(FILE, "animation.jenny.paizuri_cum"));
    }

    @Test
    void lengthIsUsedWithoutDoneKeyframe() {
        // wave has no keyframes, only a 3.54167 s length; 1.12.2 hard-coded the same 71 ticks
        assertEquals(OptionalInt.of(71), SceneTimings.doneTick(FILE, "animation.jenny.wave"));
        assertEquals(Action.WAVE.length, SceneTimings.doneTick(FILE, "animation.jenny.wave").getAsInt());
    }

    @Test
    void keyframeNamesAreCaseInsensitive() {
        assertEquals(SceneTimings.eventTick(FILE, "animation.jenny.strip", "becomenude"),
                SceneTimings.eventTick(FILE, "animation.jenny.strip", "BECOMENUDE"));
    }

    @Test
    void unknownAnimationHasNoTiming() {
        assertTrue(SceneTimings.doneTick(FILE, "animation.jenny.does_not_exist").isEmpty());
        assertTrue(SceneTimings.doneTick("nobody/nothing", "animation.x").isEmpty());
    }
}
