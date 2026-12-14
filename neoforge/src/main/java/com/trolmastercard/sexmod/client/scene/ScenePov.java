package com.trolmastercard.sexmod.client.scene;

import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * First-person viewpoint of the local scene partner: the world position of the girl rig's
 * {@code boyCam} bone (or {@code Head2} when a rig has none), captured each frame while her
 * model renders. The camera mixin moves the first-person camera there.
 * <p>
 * CLIENT render thread only.
 */
public final class ScenePov {
    /** A position older than this many milliseconds is stale (the girl stopped rendering). */
    private static final long MAX_AGE_MS = 250;

    private static @Nullable Vec3 position;
    private static long capturedAt;

    private ScenePov() {
    }

    public static void capture(Vec3 worldPos) {
        position = worldPos;
        capturedAt = System.currentTimeMillis();
    }

    public static void clear() {
        position = null;
    }

    /** The captured viewpoint, or null when there is no fresh one. */
    public static @Nullable Vec3 current() {
        if (position != null && System.currentTimeMillis() - capturedAt > MAX_AGE_MS) {
            position = null;
        }
        return position;
    }
}
