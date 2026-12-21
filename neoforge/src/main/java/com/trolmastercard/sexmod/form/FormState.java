package com.trolmastercard.sexmod.form;

import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** SERVER: what is going on with one player's form right now. Never saved or sent. */
public final class FormState {
    /** The potion worked: this player may pick a form once. */
    boolean mayPick;
    /** Ticks into dressing or undressing, or -1. */
    int changeTicks = -1;
    /** Someone waiting for this player's answer. */
    @Nullable Request request;
    /** Askers this player turned down, and until when (game time) they may not ask again. */
    final Map<UUID, Long> declined = new HashMap<>();

    /** {@code girl} is whichever of the two is transformed. */
    record Request(UUID from, UUID girl, String scene, long expires) {
    }
}
