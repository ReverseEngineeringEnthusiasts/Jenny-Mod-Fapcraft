package com.trolmastercard.sexmod.client.scene;

import com.trolmastercard.sexmod.Fapcraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The scene meter ("the balls") from 1.12.2's {@code HornyMeterHud}. It slides in when a scene
 * starts, fills from animation keyframes and, once full, shows the jump prompt; jumping then
 * sends FINISH and the meter empties out of the screen.
 * <p>
 * The meter is client-side only and gates nothing on the server: it is a cue for the player.
 * CLIENT only; one meter per client.
 */
public final class HornyMeter {
    private static final Identifier BUTTONS = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "textures/gui/buttons.png");
    private static final Identifier METER = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "textures/gui/hornymeter.png");

    private static boolean visible;
    private static double value;
    private static double smoothed;
    private static float slideIn;
    private static float slideOut;
    private static boolean finishing;

    private HornyMeter() {
    }

    public static void show() {
        if (!visible) {
            reset();
            visible = true;
        }
    }

    public static void hide() {
        reset();
        visible = false;
    }

    public static void reset() {
        value = 0;
        smoothed = 0;
        slideIn = 0;
        slideOut = 0;
        finishing = false;
    }

    public static void add(double amount) {
        value = Math.min(1.0, value + amount);
    }

    public static boolean isVisible() {
        return visible;
    }

    public static boolean isFull() {
        return visible && value >= 1.0;
    }

    /** Called when FINISH is sent: the full bar drains off the screen. */
    public static void finish() {
        finishing = true;
    }

    /** Draws the meter. {@code sneakDown}/{@code jumpDown} light up the key prompts. */
    public static void render(GuiGraphicsExtractor graphics, DeltaTracker delta, boolean sneakDown, boolean jumpDown) {
        if (!visible) {
            return;
        }
        float dt = delta.getRealtimeDeltaTicks();
        slideIn = Math.min(1F, slideIn + dt / 25F);
        smoothed = Mth.lerp(Math.min(1.0, dt * 0.25), smoothed, value);

        // Key prompts at 0.35 scale: the jump prompt once the meter is full, the sneak prompt otherwise.
        graphics.pose().pushMatrix();
        graphics.pose().scale(0.35F, 0.35F);
        if (value >= 1.0) {
            int v = 108 + (finishing || jumpDown ? 54 : 0);
            graphics.blit(RenderPipelines.GUI_TEXTURED, BUTTONS, 240, 160, 0, v, 256, 52, 256, 256);
        }
        if (!finishing) {
            int x = (int) Mth.lerp(slideIn, -200F, 98F);
            graphics.blit(RenderPipelines.GUI_TEXTURED, BUTTONS, x, 405, 0, sneakDown ? 54 : 0, 158, 54, 256, 256);
        }
        graphics.pose().popMatrix();

        // The meter itself at 0.75 scale.
        graphics.pose().pushMatrix();
        graphics.pose().scale(0.75F, 0.75F);
        graphics.blit(RenderPipelines.GUI_TEXTURED, METER, 10, (int) Mth.lerp(slideIn, -200F, 10F), 0, 0, 146, 175, 256, 256);
        double s = smoothed;
        if (!finishing) {
            int fillHeight = (int) Mth.lerp(s, 0.0, 160.0);
            int fillV = (int) Mth.lerp(s, 167.0, 8.0);
            int fillY = (int) Mth.lerp(slideIn, -45.0, Mth.lerp(s, 178.0, 18.0));
            if (fillHeight > 0) {
                graphics.blit(RenderPipelines.GUI_TEXTURED, METER, 67, fillY, 159, fillV, 32, fillHeight, 256, 256);
            }
            int ballY = (int) Mth.lerp(slideIn, -58.0, Mth.lerp(1 - s, 178.0, 149.0));
            int ballV = (int) Mth.lerp(1 - s, 169.0, 141.0);
            int ballHeight = (int) Mth.lerp(1 - s, 1.0, 29.0);
            graphics.blit(RenderPipelines.GUI_TEXTURED, METER, 120, ballY, 212, ballV, 28, ballHeight, 256, 256);
            graphics.blit(RenderPipelines.GUI_TEXTURED, METER, 18, ballY, 212, ballV, 28, ballHeight, 256, 256);
        } else {
            slideOut += dt / 15F;
            graphics.blit(RenderPipelines.GUI_TEXTURED, METER, 67, (int) Mth.lerp(Math.min(slideOut, 1F), 18F, -300F), 159, 8, 32, 160, 256, 256);
        }
        graphics.pose().popMatrix();
    }
}
