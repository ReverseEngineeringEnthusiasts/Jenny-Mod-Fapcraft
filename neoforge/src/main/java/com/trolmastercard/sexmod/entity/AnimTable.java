package com.trolmastercard.sexmod.entity;

import com.geckolib.animation.RawAnimation;
import org.jspecify.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;

/**
 * Which animation of a girl's file plays for each {@link Action}, as a 1.12.2
 * {@code animationPredicate} switch did. Names are prefixed with {@code animation.<girl>.}.
 */
public final class AnimTable {
    /** One animation: played once and held, or looped. */
    public record Anim(String name, boolean loop, RawAnimation raw) {
        public Anim(String name, boolean loop) {
            this(name, loop, loop ? RawAnimation.begin().thenLoop(name) : RawAnimation.begin().thenPlayAndHold(name));
        }
    }

    private final String prefix;
    private final Map<Action, Anim> byAction = new EnumMap<>(Action.class);

    public AnimTable(String girl) {
        this.prefix = "animation." + girl + ".";
    }

    public AnimTable once(Action action, String name) {
        this.byAction.put(action, this.anim(name, false));
        return this;
    }

    public AnimTable loop(Action action, String name) {
        this.byAction.put(action, this.anim(name, true));
        return this;
    }

    public @Nullable Anim get(Action action) {
        return this.byAction.get(action);
    }

    public Anim anim(String name, boolean loop) {
        return new Anim(this.prefix + name, loop);
    }

    /** {@code count} numbered variants, e.g. {@code attack0..2} or (from 1) {@code carry_slow1..4}. */
    public Anim[] variants(String name, int from, int count, boolean loop) {
        Anim[] anims = new Anim[count];
        for (int i = 0; i < count; i++) {
            anims[i] = this.anim(name + (from + i), loop);
        }
        return anims;
    }

    public RawAnimation playing(String name) {
        return RawAnimation.begin().thenPlayAndHold(this.prefix + name);
    }

    public RawAnimation looping(String name) {
        return RawAnimation.begin().thenLoop(this.prefix + name);
    }
}
