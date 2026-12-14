package com.trolmastercard.sexmod.client.render;

import com.geckolib.cache.model.GeoBone;
import com.geckolib.cache.model.GeoQuad;
import com.geckolib.cache.model.GeoVertex;
import com.geckolib.cache.model.cuboid.CuboidGeoBone;
import com.geckolib.cache.model.cuboid.GeoCube;
import com.geckolib.constant.DataTickets;
import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.GeoRenderer;
import com.geckolib.renderer.base.PerBoneRender;
import com.geckolib.renderer.base.RenderPassInfo;
import com.geckolib.renderer.layer.GeoRenderLayer;
import com.geckolib.util.RenderUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.client.scene.ScenePov;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Draws the scene partner as part of the girl's rig.
 * <p>
 * Every girl model carries a {@code steve} bone: a full player body that the animations pose
 * together with the girl. The 1.12.2 renderer drew that subtree in a second pass with the
 * partner's skin; this layer does the same for GeckoLib 5. The main pass always hides
 * {@code steve}; while a scene with a partner runs, a per-bone task walks the subtree, captures
 * every cube's pose (bone snapshots only exist during the task) and submits the cubes with the
 * partner's skin.
 * <p>
 * It also hides {@code Head2} for the local partner in first person (the camera sits inside
 * it) and reports the viewpoint to {@link ScenePov}: the {@code boyCam} bone for actions with
 * {@link com.trolmastercard.sexmod.entity.Action#useBoyCam}, otherwise the partner's eyes.
 */
public class PartnerBodyLayer<T extends BaseGirlEntity, R extends GeoRenderState> extends GeoRenderLayer<T, Void, R> {
    public static final DataTicket<Identifier> PARTNER_SKIN = DataTicket.create(Fapcraft.MOD_ID + "_partner_skin", Identifier.class);
    public static final DataTicket<Boolean> PARTNER_SLIM = DataTicket.create(Fapcraft.MOD_ID + "_partner_slim", Boolean.class);
    /** The local player is this scene's partner and sees it in first person. */
    public static final DataTicket<Boolean> LOCAL_POV = DataTicket.create(Fapcraft.MOD_ID + "_local_pov", Boolean.class);
    /** The current action views the scene from the rig's {@code boyCam} bone. */
    public static final DataTicket<Boolean> BOY_CAM = DataTicket.create(Fapcraft.MOD_ID + "_boy_cam", Boolean.class);

    /** The mod's skin-tone pixels, standing in for the top-left corner of the skin the rig samples. */
    static final Identifier TINT = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "textures/entity/partner_tint.png");
    /** UV bounds of that corner in a 64x64 skin: x 0..7, y 0..3. */
    private static final float TINT_MAX_U = 7F / 64F;
    private static final float TINT_MAX_V = 3F / 64F;

    private static final String BODY = "steve";
    /** Eye height above the {@code Head2} pivot, in blocks (the player head is 8 px tall). */
    private static final float HEAD_EYE_OFFSET = 4.5F / 16F;
    private static final Set<String> SLIM_ONLY = Set.of("leftArmAlex", "rightArmAlex", "leftLowerArmAlex", "rightLowerArmAlex");
    private static final Set<String> WIDE_ONLY = Set.of("leftArmSteve", "rightArmSteve", "leftLowerArmSteve", "rightLowerArmSteve");

    public PartnerBodyLayer(GeoRenderer<T, Void, R> renderer) {
        super(renderer);
    }

    @Override
    public void addRenderData(T girl, @Nullable Void relatedObject, R renderState, float partialTick) {
        R state = renderState;
        Player partner = girl.getCurrentAction().hasPlayer ? girl.getPartner() : null;
        if (partner instanceof AbstractClientPlayer clientPartner) {
            var skin = clientPartner.getSkin();
            state.addGeckolibData(PARTNER_SKIN, skin.body().texturePath());
            state.addGeckolibData(PARTNER_SLIM, skin.model() == PlayerModelType.SLIM);
            Minecraft minecraft = Minecraft.getInstance();
            state.addGeckolibData(LOCAL_POV, partner == minecraft.player && minecraft.options.getCameraType().isFirstPerson());
            state.addGeckolibData(BOY_CAM, girl.getCurrentAction().useBoyCam);
        }
    }

    @Override
    public void preRender(RenderPassInfo<R> pass, SubmitNodeCollector renderTasks) {
        if (!pass.willRender()) {
            return;
        }
        // The main pass never draws the partner body with the girl's texture; submitBody does it.
        pass.addBoneUpdater((info, snapshots) ->
                snapshots.get(BODY).ifPresent(snapshot -> snapshot.skipRender(true).skipChildrenRender(true)));
    }

    @Override
    public void addPerBoneRender(RenderPassInfo<R> pass, BiConsumer<GeoBone, PerBoneRender<R>> consumer) {
        if (!pass.willRender() || pass.getGeckolibData(PARTNER_SKIN) == null) {
            return;
        }
        pass.model().getBone(BODY).ifPresent(bone -> consumer.accept(bone, this::submitBody));
    }

    /** Runs with the pose stack at the {@code steve} bone's pivot and live bone snapshots. */
    private void submitBody(RenderPassInfo<R> pass, GeoBone body, SubmitNodeCollector renderTasks) {
        Identifier skin = pass.getGeckolibData(PARTNER_SKIN);
        boolean slim = Boolean.TRUE.equals(pass.getGeckolibData(PARTNER_SLIM));
        boolean pov = Boolean.TRUE.equals(pass.getGeckolibData(LOCAL_POV));
        PoseStack poseStack = pass.poseStack();

        // The player stands at her origin, so in first person the view always moves into the rig:
        // to boyCam for actions made for it, else to the partner's eyes.
        String viewBone = !pov ? null
                : Boolean.TRUE.equals(pass.getGeckolibData(BOY_CAM)) && pass.model().getBone("boyCam").isPresent() ? "boyCam" : "Head2";

        List<PosedCube> cubes = new ArrayList<>();
        poseStack.pushPose();
        body.translateAwayFromPivotPoint(poseStack); // back to the bone's own frame, as the main pass has it
        this.collect(pass, body, poseStack, slim, pov, viewBone, false, cubes);
        poseStack.popPose();
        if (cubes.isEmpty()) {
            return;
        }

        int light = pass.packedLight();
        int overlay = pass.packedOverlay();
        int color = pass.renderColor();
        renderTasks.submitCustomGeometry(poseStack, RenderTypes.entityCutout(skin),
                (pose, buffer) -> emit(cubes, buffer, light, overlay, color, false));
        renderTasks.submitCustomGeometry(poseStack, RenderTypes.entityCutout(TINT),
                (pose, buffer) -> emit(cubes, buffer, light, overlay, color, true));
    }

    /**
     * Walks the partner subtree, recording each visible cube's pose. For the local partner in first
     * person ({@code pov}) {@code Head2} and everything under it stays invisible, since the camera
     * sits inside the head; {@code viewBone}, if set, reports its position to {@link ScenePov}.
     */
    private void collect(RenderPassInfo<R> pass, GeoBone bone, PoseStack poseStack, boolean slim, boolean pov,
                         @Nullable String viewBone, boolean hidden, List<PosedCube> out) {
        String name = bone.name();
        if ((slim && WIDE_ONLY.contains(name)) || (!slim && SLIM_ONLY.contains(name))) {
            return;
        }
        if (name.equals(viewBone)) {
            // GeckoLib's worldPos goes through float matrices and drifts far from the origin; add the
            // small local offset to the entity's double position instead.
            Vec3 origin = pass.getGeckolibData(DataTickets.POSITION);
            poseStack.pushPose();
            bone.translateToPivotPoint(poseStack); // GeckoLib reports bones at their pivot
            if (name.equals("Head2")) {
                poseStack.translate(0F, HEAD_EYE_OFFSET, 0F); // Head2 pivots at the neck
            }
            RenderUtil.providePositionsToListeners(poseStack, pass, new RenderPassInfo.BonePositionListener[] {
                    (worldPos, modelPos, localPos) -> {
                        if (origin != null && localPos != null) {
                            ScenePov.capture(origin.add(localPos));
                        }
                    }});
            poseStack.popPose();
        }
        hidden |= pov && name.equals("Head2");
        if (!hidden && bone instanceof CuboidGeoBone cuboid) {
            for (GeoCube cube : cuboid.cubes) {
                poseStack.pushPose();
                cube.translateToPivotPoint(poseStack);
                cube.rotate(poseStack);
                cube.translateAwayFromPivotPoint(poseStack);
                out.add(new PosedCube(cube, new Matrix4f(poseStack.last().pose()), new Matrix3f(poseStack.last().normal())));
                poseStack.popPose();
            }
        }
        for (GeoBone child : bone.children()) {
            poseStack.pushPose();
            RenderUtil.prepMatrixForBone(poseStack, child);
            this.collect(pass, child, poseStack, slim, pov, viewBone, hidden, out);
            poseStack.popPose();
        }
    }

    private static void emit(List<PosedCube> cubes, VertexConsumer buffer, int light, int overlay, int color, boolean tintPass) {
        Vector4f position = new Vector4f();
        for (PosedCube posed : cubes) {
            for (GeoQuad quad : posed.cube.quads()) {
                if (quad == null || isTintQuad(quad) != tintPass) {
                    continue;
                }
                Vector3f normal = posed.normal.transform(quad.normalVec(), new Vector3f());
                RenderUtil.fixInvertedFlatCube(posed.cube, normal);
                for (GeoVertex vertex : quad.vertices()) {
                    posed.pose.transform(position.set(vertex.posX(), vertex.posY(), vertex.posZ(), 1F));
                    buffer.addVertex(position.x(), position.y(), position.z(), color, vertex.texU(), vertex.texV(),
                            overlay, light, normal.x(), normal.y(), normal.z());
                }
            }
        }
    }

    /** Quads that sample only the skin's unused top-left corner get the mod's skin tones instead. */
    private static boolean isTintQuad(GeoQuad quad) {
        for (GeoVertex vertex : quad.vertices()) {
            if (vertex.texU() > TINT_MAX_U || vertex.texV() > TINT_MAX_V) {
                return false;
            }
        }
        return true;
    }

    private record PosedCube(GeoCube cube, Matrix4f pose, Matrix3f normal) {
    }
}
