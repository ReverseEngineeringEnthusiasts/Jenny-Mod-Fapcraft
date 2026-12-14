package com.trolmastercard.sexmod.client.scene;

import com.trolmastercard.sexmod.Fapcraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The black wipe from 1.12.2's {@code SceneFadeScreen}: a black band with soft edges sweeps
 * across the screen while a scene cuts (for example Jenny's {@code bjcBlackScreen} keyframe).
 * Halfway through it hides the horny meter. CLIENT only.
 */
public final class SceneFade {
    private static final Identifier LEADING = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "textures/gui/transitionscreen.png");
    private static final Identifier TRAILING = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "textures/gui/mirroredtransitionscreen.png");
    /** Length of the wipe in client ticks (the old overlay ran about 69 of its timer units). */
    private static final float DURATION = 80F;

    private static boolean active;
    private static float ticks;

    private SceneFade() {
    }

    public static void start() {
        active = true;
        ticks = 0;
    }

    public static void render(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        if (!active) {
            return;
        }
        ticks += delta.getRealtimeDeltaTicks();
        if (ticks >= DURATION) {
            active = false;
            return;
        }
        if (ticks > DURATION * 0.45F) {
            HornyMeter.hide();
        }

        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        // Band: 256 px leading edge, solid black, 256 px trailing edge; the black part is wider than the screen.
        int black = width + 64;
        float progress = 0.5F - 0.5F * Mth.cos(Mth.PI * ticks / DURATION);
        int x = (int) Mth.lerp(progress, width, -(256 + black + 256));
        for (int y = 0; y < height; y += 256) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, LEADING, x, y, 0, 0, 256, 256, 256, 256);
            graphics.blit(RenderPipelines.GUI_TEXTURED, TRAILING, x + 256 + black, y, 0, 0, 256, 256, 256, 256);
        }
        graphics.fill(x + 255, 0, x + 256 + black + 1, height, 0xFF000000);
    }
}
