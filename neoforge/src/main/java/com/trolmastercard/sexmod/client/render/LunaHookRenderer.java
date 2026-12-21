package com.trolmastercard.sexmod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.trolmastercard.sexmod.entity.LunaEntity;
import com.trolmastercard.sexmod.entity.LunaHookEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.FishingHookRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Vanilla's fishing hook and line, tied to Luna's rod instead of a player's. */
public class LunaHookRenderer extends EntityRenderer<LunaHookEntity, FishingHookRenderState> {
    private static final RenderType HOOK = RenderTypes.entityCutoutCull(Identifier.withDefaultNamespace("textures/entity/fishing/fishing_hook.png"));
    private static final int SEGMENTS = 16;
    /** The tip of her rod while she waits: to her right, up and forward. */
    private static final Vec3 ROD_TIP = new Vec3(0.25, 0.95, 1.0);

    public LunaHookRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public FishingHookRenderState createRenderState() {
        return new FishingHookRenderState();
    }

    @Override
    public void extractRenderState(LunaHookEntity hook, FishingHookRenderState state, float partialTick) {
        super.extractRenderState(hook, state, partialTick);
        LunaEntity luna = hook.getLuna();
        state.lineOriginOffset = Vec3.ZERO;
        if (luna != null) {
            float yaw = Mth.lerp(partialTick, luna.yBodyRotO, luna.yBodyRot) * Mth.DEG_TO_RAD;
            Vec3 tip = new Vec3(-Mth.cos(yaw) * ROD_TIP.x - Mth.sin(yaw) * ROD_TIP.z, ROD_TIP.y, -Mth.sin(yaw) * ROD_TIP.x + Mth.cos(yaw) * ROD_TIP.z);
            state.lineOriginOffset = luna.getPosition(partialTick).add(tip).subtract(hook.getPosition(partialTick).add(0.0, 0.25, 0.0));
        }
    }

    @Override
    protected boolean affectedByCulling(LunaHookEntity hook) {
        return false;
    }

    @Override
    public void submit(FishingHookRenderState state, PoseStack poseStack, SubmitNodeCollector renderTasks, CameraRenderState camera) {
        poseStack.pushPose();
        poseStack.pushPose();
        poseStack.scale(0.5F, 0.5F, 0.5F);
        poseStack.mulPose(camera.orientation);
        renderTasks.submitCustomGeometry(poseStack, HOOK, (pose, buffer) -> {
            corner(buffer, pose, state.lightCoords, 0, 0);
            corner(buffer, pose, state.lightCoords, 1, 0);
            corner(buffer, pose, state.lightCoords, 1, 1);
            corner(buffer, pose, state.lightCoords, 0, 1);
        });
        poseStack.popPose();
        if (!state.lineOriginOffset.equals(Vec3.ZERO)) {
            float width = Minecraft.getInstance().gameRenderer.getGameRenderState().windowRenderState.appropriateLineWidth;
            Vec3 line = state.lineOriginOffset;
            renderTasks.submitCustomGeometry(poseStack, RenderTypes.lines(), (pose, buffer) -> {
                for (int i = 0; i < SEGMENTS; i++) {
                    Vec3 a = pointOn(line, i / (double) SEGMENTS), b = pointOn(line, (i + 1) / (double) SEGMENTS);
                    Vec3 along = b.subtract(a).normalize();
                    end(buffer, pose, a, along, width);
                    end(buffer, pose, b, along, width);
                }
            });
        }
        poseStack.popPose();
        super.submit(state, poseStack, renderTasks, camera);
    }

    /** The line sags as vanilla's does. */
    private static Vec3 pointOn(Vec3 line, double part) {
        return new Vec3(line.x * part, line.y * (part * part + part) * 0.5 + 0.25, line.z * part);
    }

    private static void end(VertexConsumer buffer, PoseStack.Pose pose, Vec3 at, Vec3 along, float width) {
        buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(0xFF000000)
                .setNormal(pose, (float) along.x, (float) along.y, (float) along.z).setLineWidth(width);
    }

    private static void corner(VertexConsumer buffer, PoseStack.Pose pose, int light, int x, int y) {
        buffer.addVertex(pose, x - 0.5F, y - 0.5F, 0.0F).setColor(-1).setUv(x, 1 - y).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
