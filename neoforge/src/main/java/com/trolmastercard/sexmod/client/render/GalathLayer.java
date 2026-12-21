package com.trolmastercard.sexmod.client.render;

import com.geckolib.cache.model.GeoBone;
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
import com.trolmastercard.sexmod.entity.Action;
import com.trolmastercard.sexmod.entity.GalathEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * What 1.12.2's {@code GalathRenderer} built by hand from marker bones: the membranes of her wings,
 * two strands of hair, the ring of stars over her head while she is knocked out and the energy balls
 * growing in her hands. It also tilts her with her flight.
 * <p>
 * As in {@link RigCubes}, the per-bone task records the markers' poses and the geometry is emitted
 * from them later.
 */
public class GalathLayer<T extends GalathEntity, R extends GeoRenderState> extends GeoRenderLayer<T, Void, R> {
    /** Everything the layer needs from the entity. {@code ball*}: size 0..1. */
    private record Look(float pitch, float roll, float bodyPitch, boolean stars, float ballLeft, float ballRight, float age) {
    }

    private static final DataTicket<Look> LOOK = DataTicket.create(Fapcraft.MOD_ID + "_galath_look", Look.class);
    private static final String ROOT = "rotationTool", BODY = "body", STARS = "stars", BALL_L = "energyBallL", BALL_R = "energyBallR";
    private static final Identifier SKIN = id("entity/galath/galath"), WHITE = id("line"), STAR = id("star");
    private static final int HAIR = 0xFF544258, RING = 0xFFD4AF37;
    private static final float WING_UV = 0.125F;
    private static final Vector3f ORIGIN = new Vector3f();

    public GalathLayer(GeoRenderer<T, Void, R> renderer) {
        super(renderer);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "textures/" + path + ".png");
    }

    @Override
    public void addRenderData(T galath, @Nullable Void relatedObject, R renderState, float partialTick) {
        Action action = galath.getCurrentAction();
        float ticks = galath.getStageTicks() + partialTick;
        float pitch = galath.getFlightPitch(partialTick);
        if (action == Action.BOOST && ticks > 13 && ticks < 40) {
            pitch += 45.0F; // the boost animation leans her forward by itself
        }
        float charge = action == Action.SUMMON_SKELETON
                ? Mth.clamp((ticks - GalathEntity.BALL_START) / (GalathEntity.BALL_THROW - GalathEntity.BALL_START), 0.0F, 1.0F) : 0.0F;
        renderState.addGeckolibData(LOOK, new Look(pitch * Mth.DEG_TO_RAD, galath.getFlightRoll(partialTick) * Mth.DEG_TO_RAD,
                action == Action.KNOCK_OUT_FLY ? -Mth.HALF_PI : 0.0F, galath.isKnockedOut(),
                galath.hasBall(true) ? charge : 0.0F, galath.hasBall(false) ? charge : 0.0F, galath.tickCount + partialTick));
    }

    @Override
    public void preRender(RenderPassInfo<R> pass, SubmitNodeCollector renderTasks) {
        Look look = pass.getGeckolibData(LOOK);
        if (look == null || !pass.willRender()) {
            return;
        }
        pass.addBoneUpdater((info, snapshots) -> {
            snapshots.get(ROOT).ifPresent(root -> root.setRotX(root.getRotX() + look.pitch).setRotZ(root.getRotZ() + look.roll));
            if (look.bodyPitch != 0.0F) {
                snapshots.get(BODY).ifPresent(body -> body.setRotX(look.bodyPitch));
            }
        });
    }

    @Override
    public void addPerBoneRender(RenderPassInfo<R> pass, BiConsumer<GeoBone, PerBoneRender<R>> consumer) {
        if (pass.willRender() && pass.getGeckolibData(LOOK) != null) {
            pass.model().getBone(ROOT).ifPresent(bone -> consumer.accept(bone, this::submit));
        }
    }

    private void submit(RenderPassInfo<R> pass, GeoBone root, SubmitNodeCollector renderTasks) {
        Look look = pass.getGeckolibData(LOOK);
        PoseStack poseStack = pass.poseStack();
        Map<String, Matrix4f> markers = new HashMap<>();
        poseStack.pushPose();
        root.translateAwayFromPivotPoint(poseStack);
        collect(root, poseStack, markers);
        poseStack.popPose();

        int light = pass.packedLight(), overlay = pass.packedOverlay();
        renderTasks.submitCustomGeometry(poseStack, RenderTypes.entityCutout(SKIN), (pose, buffer) -> {
            Quads quads = new Quads(buffer, light, overlay);
            wing(quads, markers, "wingRV");
            wing(quads, markers, "wingLV");
        });
        renderTasks.submitCustomGeometry(poseStack, RenderTypes.entityCutout(WHITE), (pose, buffer) -> {
            Quads quads = new Quads(buffer, light, overlay);
            hair(quads, markers, "R");
            hair(quads, markers, "L");
        });
        Matrix4f stars = markers.get(STARS);
        if (look.stars && stars != null) {
            Matrix4f ring = new Matrix4f(stars)
                    .rotateX(Mth.sin(look.age * 0.2F) * 5.0F * Mth.DEG_TO_RAD)
                    .rotateY(look.age * 3.0F * Mth.DEG_TO_RAD)
                    .rotateZ(Mth.cos(look.age * 0.2F) * 5.0F * Mth.DEG_TO_RAD);
            renderTasks.submitCustomGeometry(poseStack, RenderTypes.entityCutout(WHITE),
                    (pose, buffer) -> ring(new Quads(buffer, light, overlay), ring));
            renderTasks.submitCustomGeometry(poseStack, RenderTypes.entityCutout(STAR),
                    (pose, buffer) -> stars(new Quads(buffer, light, overlay), ring));
        }
        ball(pass, renderTasks, markers.get(BALL_L), look.ballLeft, look.age);
        ball(pass, renderTasks, markers.get(BALL_R), look.ballRight, look.age);
    }

    /** Records the pose at the pivot of every marker bone below {@code bone}. */
    private static void collect(GeoBone bone, PoseStack poseStack, Map<String, Matrix4f> markers) {
        String name = bone.name();
        if (name.equals("steve")) {
            return;
        }
        if (name.startsWith("wingRV") || name.startsWith("wingLV") || name.startsWith("hairStrand")
                || name.equals(STARS) || name.equals(BALL_L) || name.equals(BALL_R)) {
            poseStack.pushPose();
            bone.translateToPivotPoint(poseStack);
            markers.put(name, new Matrix4f(poseStack.last().pose()));
            poseStack.popPose();
        }
        for (GeoBone child : bone.children()) {
            poseStack.pushPose();
            RenderUtil.prepMatrixForBone(poseStack, child);
            collect(child, poseStack, markers);
            poseStack.popPose();
        }
    }

    // ------------------------------------------------------------------ geometry

    /** 1.12.2 {@code renderLineStrip}: a triangle at each end and two panels between the wing's fingers. */
    private static void wing(Quads quads, Map<String, Matrix4f> markers, String prefix) {
        Vector3f[] p = new Vector3f[14];
        for (int i = 0; i < p.length; i++) {
            p[i] = at(markers.get(prefix + i), ORIGIN);
            if (p[i] == null) {
                return;
            }
        }
        float u = 0.25F, v = 0.125F, s = WING_UV;
        quads.add(-1, p[0], u, v, p[1], u + s, v, p[2], u + s, v + s, p[2], u + s, v + s);
        quads.add(-1, p[11], u, v, p[12], u + s, v, p[13], u + s, v + s, p[13], u + s, v + s);
        u = 0.375F;
        for (int i = 3; i <= 7; i += 4) {
            quads.add(-1, p[i], u, v + s, p[i + 1], u, v, p[i + 2], u + s, v, p[i + 3], u + s, v + s);
        }
    }

    /** 1.12.2 {@code buildBodyBoneMesh}: a strand bent at its middle, thinner at its end. */
    private static void hair(Quads quads, Map<String, Matrix4f> markers, String side) {
        Vector3f[] start = section(markers.get("hairStrandStart" + side), 0.0296875F, 0.06484375F, false);
        Vector3f[] middle = section(markers.get("hairStrandMid" + side), 0.0296875F, 0.06484375F, true);
        Vector3f[] end = section(markers.get("hairStrandEnd" + side), 0.026125F, 0.0570625F, false);
        if (start == null || middle == null || end == null) {
            return;
        }
        quads.plain(HAIR, start[0], start[1], start[2], start[3]);
        quads.plain(HAIR, end[0], end[1], end[2], end[3]);
        for (int i = 0; i < 4; i++) {
            int next = (i + 1) % 4;
            quads.plain(HAIR, start[i], start[next], middle[next], middle[i]);
            quads.plain(HAIR, middle[i], middle[next], end[next], end[i]);
        }
    }

    private static Vector3f @Nullable [] section(@Nullable Matrix4f pose, float x, float depth, boolean upright) {
        if (pose == null) {
            return null;
        }
        float y = upright ? depth : 0.0F, z = upright ? 0.0F : -depth;
        return new Vector3f[] {at(pose, new Vector3f(x, y, z)), at(pose, new Vector3f(-x, y, z)),
                at(pose, new Vector3f(-x, -y, -z)), at(pose, new Vector3f(x, -y, -z))};
    }

    private static void ring(Quads quads, Matrix4f pose) {
        int steps = 40;
        for (int i = 0; i < steps; i++) {
            float a = Mth.TWO_PI * i / steps, b = Mth.TWO_PI * (i + 1) / steps;
            quads.plain(RING, circle(pose, a, -0.006F), circle(pose, b, -0.006F), circle(pose, b, 0.006F), circle(pose, a, 0.006F));
        }
    }

    private static Vector3f circle(Matrix4f pose, float angle, float y) {
        return at(pose, new Vector3f(Mth.sin(angle) * 0.3F, y, Mth.cos(angle) * 0.3F));
    }

    private static void stars(Quads quads, Matrix4f pose) {
        for (int i = 0; i < 6; i++) {
            float x = Mth.sin(Mth.TWO_PI * i / 6) * 0.3F, z = Mth.cos(Mth.TWO_PI * i / 6) * 0.3F;
            quads.add(-1, at(pose, new Vector3f(x - 0.1F, 0.1F, z)), 0, 0, at(pose, new Vector3f(x + 0.1F, 0.1F, z)), 1, 0,
                    at(pose, new Vector3f(x + 0.1F, -0.1F, z)), 1, 1, at(pose, new Vector3f(x - 0.1F, -0.1F, z)), 0, 1);
        }
    }

    private void ball(RenderPassInfo<R> pass, SubmitNodeCollector renderTasks, @Nullable Matrix4f pose, float size, float age) {
        Vector3f position = at(pose, ORIGIN);
        if (size > 0.0F && position != null) {
            PoseStack stack = new PoseStack();
            stack.translate(position.x(), position.y() - 0.25F * size, position.z());
            EnergyBallRenderer.submitBall(stack, renderTasks, pass.cameraState(), age, size);
        }
    }

    private static @Nullable Vector3f at(@Nullable Matrix4f pose, Vector3f offset) {
        return pose == null ? null : pose.transformPosition(offset, new Vector3f());
    }

    /** Emits quads whose corners are already in the pose's space. */
    private record Quads(VertexConsumer buffer, int light, int overlay) {
        void plain(int color, Vector3f a, Vector3f b, Vector3f c, Vector3f d) {
            this.add(color, a, 0.5F, 0.5F, b, 0.5F, 0.5F, c, 0.5F, 0.5F, d, 0.5F, 0.5F);
        }

        void add(int color, Vector3f a, float au, float av, Vector3f b, float bu, float bv,
                 Vector3f c, float cu, float cv, Vector3f d, float du, float dv) {
            Vector3f normal = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
            if (normal.lengthSquared() < 1.0E-12F) {
                normal.set(0.0F, 1.0F, 0.0F);
            }
            normal.normalize();
            this.vertex(color, a, au, av, normal);
            this.vertex(color, b, bu, bv, normal);
            this.vertex(color, c, cu, cv, normal);
            this.vertex(color, d, du, dv, normal);
        }

        private void vertex(int color, Vector3f at, float u, float v, Vector3f normal) {
            this.buffer.addVertex(at.x(), at.y(), at.z(), color, u, v, this.overlay, this.light, normal.x(), normal.y(), normal.z());
        }
    }
}
