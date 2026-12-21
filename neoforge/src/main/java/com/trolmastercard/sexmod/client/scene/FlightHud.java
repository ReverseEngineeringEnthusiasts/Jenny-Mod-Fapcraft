package com.trolmastercard.sexmod.client.scene;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.entity.GalathEntity;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/**
 * Galath's boost charges while the local player rides her (1.12.2 {@code GalathFlightHud}). The
 * server counts them; this only shows the synced number, fading a charge out as it is spent and in
 * as it returns.
 */
final class FlightHud {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "textures/gui/galath_flight_ui.png");
    private static final float[] charges = new float[GalathEntity.MAX_BOOSTS];
    private static float alpha;

    private FlightHud() {
    }

    static void render(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        boolean riding = minecraft.player != null && minecraft.player.getVehicle() instanceof GalathEntity;
        float dt = delta.getRealtimeDeltaTicks();
        alpha = Mth.clamp(alpha + (riding ? dt : -dt) / 10.0F, 0.0F, 1.0F);
        if (alpha <= 0.02F) {
            return;
        }
        int boosts = riding ? ((GalathEntity) minecraft.player.getVehicle()).getBoosts() : 0;
        int center = graphics.guiWidth() / 2, top = graphics.guiHeight() - 70;
        blit(graphics, center - 64, top, 0, 77, 128, 41, alpha);
        for (int i = 0; i < charges.length; i++) {
            int x = center + (int) ((i - 1.5F) * 23.0F);
            blit(graphics, x + 1, top + 3, 23, 2, 20, 31, alpha);
            if (riding) {
                charges[i] = Mth.clamp(charges[i] + (i < boosts ? dt : -dt) / 6.0F, 0.0F, 1.0F);
            }
            blit(graphics, x, top, 0, 0, 23, 36, alpha * charges[i]);
            blit(graphics, x, top, 0, 36, 23, 36, alpha * Mth.sin(Mth.PI * charges[i]) * 0.5F);
        }
    }

    private static void blit(GuiGraphicsExtractor graphics, int x, int y, int u, int v, int width, int height, float alpha) {
        if (alpha > 0.02F) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, u, v, width, height, 256, 256, ARGB.white(alpha));
        }
    }
}
