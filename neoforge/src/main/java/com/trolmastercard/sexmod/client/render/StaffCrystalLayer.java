package com.trolmastercard.sexmod.client.render;

import com.geckolib.cache.model.GeoBone;
import com.geckolib.renderer.GeoItemRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.GeoRenderer;
import com.geckolib.renderer.base.PerBoneRender;
import com.geckolib.renderer.base.RenderPassInfo;
import com.geckolib.renderer.layer.GeoRenderLayer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.trolmastercard.sexmod.item.DragonStaffItem;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Util;
import org.joml.Vector3f;

import java.util.function.BiConsumer;

/** The end crystal floating over the staff (1.12.2 rendered the vanilla crystal model on bone {@code energy}). */
public class StaffCrystalLayer extends GeoRenderLayer<DragonStaffItem, GeoItemRenderer.RenderData, GeoRenderState> {
    private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/entity/end_crystal/end_crystal.png");
    private static final float SIZE = 0.14F;
    /** U, V and size of a face of the glass frame and of the core on the 64 x 32 crystal texture. */
    private static final float[] GLASS = {8.0F, 8.0F}, CORE = {40.0F, 8.0F};

    public StaffCrystalLayer(GeoRenderer<DragonStaffItem, GeoItemRenderer.RenderData, GeoRenderState> renderer) {
        super(renderer);
    }

    @Override
    public void addPerBoneRender(RenderPassInfo<GeoRenderState> pass, BiConsumer<GeoBone, PerBoneRender<GeoRenderState>> consumer) {
        if (pass.willRender()) {
            pass.model().getBone("energy").ifPresent(bone -> consumer.accept(bone, this::submit));
        }
    }

    private void submit(RenderPassInfo<GeoRenderState> pass, GeoBone bone, SubmitNodeCollector renderTasks) {
        PoseStack poseStack = pass.poseStack();
        float turn = Util.getMillis() % 7200L / 20.0F;
        float scale = SIZE;
        poseStack.pushPose();
        for (int layer = 0; layer < 3; layer++) {
            poseStack.mulPose(Axis.YP.rotationDegrees(turn));
            poseStack.mulPose(Axis.of(new Vector3f(1.0F, 0.0F, 1.0F).normalize()).rotationDegrees(60.0F));
            float half = scale / 2.0F;
            float[] uv = layer == 2 ? CORE : GLASS;
            renderTasks.submitCustomGeometry(poseStack, RenderTypes.entityCutout(TEXTURE), (pose, buffer) -> cube(pose, buffer, half, uv));
            scale *= 0.8F;
        }
        poseStack.popPose();
    }

    private static void cube(PoseStack.Pose pose, VertexConsumer buffer, float half, float[] uv) {
        int[][] faces = {{0, 1, 2}, {1, 2, 0}, {2, 0, 1}};
        for (int[] axes : faces) {
            for (int side = -1; side <= 1; side += 2) {
                for (int corner = 0; corner < 4; corner++) {
                    int a = corner == 0 || corner == 3 ? -1 : 1, b = corner < 2 ? -1 : 1;
                    float[] at = new float[3], normal = new float[3];
                    at[axes[0]] = side * half;
                    at[axes[1]] = a * side * half;
                    at[axes[2]] = b * half;
                    normal[axes[0]] = side;
                    buffer.addVertex(pose, at[0], at[1], at[2]).setColor(-1)
                            .setUv((uv[0] + (a + 1) * 4.0F) / 64.0F, (uv[1] + (b + 1) * 4.0F) / 32.0F)
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, normal[0], normal[1], normal[2]);
                }
            }
        }
    }
}
