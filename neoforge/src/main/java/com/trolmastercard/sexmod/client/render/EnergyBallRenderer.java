package com.trolmastercard.sexmod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.entity.EnergyBallEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;

/** Galath's energy ball: two billboards that swap cyan and magenta (1.12.2 {@code DragonChargeRenderer}). */
public class EnergyBallRenderer extends EntityRenderer<EnergyBallEntity, EntityRenderState> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "textures/entity/galath/energy_ball.png");
    private static final int CYAN = ARGB.color(255, 0, 255, 251), MAGENTA = ARGB.color(255, 255, 0, 236);

    public EnergyBallRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public EntityRenderState createRenderState() {
        return new EntityRenderState();
    }

    @Override
    public void submit(EntityRenderState state, PoseStack poseStack, SubmitNodeCollector renderTasks, CameraRenderState camera) {
        submitBall(poseStack, renderTasks, camera, state.ageInTicks, 1.0F);
        super.submit(state, poseStack, renderTasks, camera);
    }

    /** Draws a ball of {@code size} (1 = thrown) standing on the pose stack's origin. */
    static void submitBall(PoseStack poseStack, SubmitNodeCollector renderTasks, CameraRenderState camera, float age, float size) {
        float swap = 0.5F * Mth.sin(age * 0.5F) + 0.5F;
        int outer = size < 1.0F ? CYAN : ARGB.srgbLerp(swap, CYAN, MAGENTA);
        int inner = size < 1.0F ? CYAN : ARGB.srgbLerp(swap, MAGENTA, CYAN);
        poseStack.pushPose();
        poseStack.mulPose(camera.orientation);
        poseStack.scale(size, size, size);
        renderTasks.submitCustomGeometry(poseStack, RenderTypes.entityTranslucentEmissive(TEXTURE), (pose, buffer) -> {
            quad(buffer, pose, outer, 0.25F, 0.0F, 0.0F);
            quad(buffer, pose, inner, 0.1875F, 0.05625F, 0.002F);
        });
        poseStack.popPose();
    }

    private static void quad(VertexConsumer buffer, PoseStack.Pose pose, int color, float half, float bottom, float z) {
        vertex(buffer, pose, color, -half, bottom, z, 0, 1);
        vertex(buffer, pose, color, half, bottom, z, 1, 1);
        vertex(buffer, pose, color, half, bottom + 2 * half, z, 1, 0);
        vertex(buffer, pose, color, -half, bottom + 2 * half, z, 0, 0);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, int color, float x, float y, float z, float u, float v) {
        buffer.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
