package com.trolmastercard.sexmod.client.render;

import com.geckolib.cache.model.GeoBone;
import com.geckolib.cache.model.GeoQuad;
import com.geckolib.cache.model.GeoVertex;
import com.geckolib.cache.model.cuboid.CuboidGeoBone;
import com.geckolib.cache.model.cuboid.GeoCube;
import com.geckolib.util.RenderUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.List;
import java.util.function.Predicate;

/**
 * Draws parts of a girl's rig outside GeckoLib's main pass, with another texture, UV offset or
 * colour: the partner body ({@link PartnerBodyLayer}) and the armor ({@link ArmorLayer}).
 * <p>
 * Bone snapshots exist only while a per-bone render task runs, but the geometry is drawn later.
 * So the task captures each cube's pose ({@link #addCubes}, {@link #collect}) and the submitted
 * geometry emits them afterwards ({@link #emit}).
 */
final class RigCubes {
    private RigCubes() {
    }

    /** A cube and the pose it had during the render task. */
    record Posed(GeoCube cube, Matrix4f pose, Matrix3f normal) {
    }

    /** Records {@code bone}'s own cubes at the current pose (the bone's own frame). */
    static void addCubes(GeoBone bone, PoseStack poseStack, List<Posed> out) {
        if (!(bone instanceof CuboidGeoBone cuboid)) {
            return;
        }
        for (GeoCube cube : cuboid.cubes) {
            poseStack.pushPose();
            cube.translateToPivotPoint(poseStack);
            cube.rotate(poseStack);
            cube.translateAwayFromPivotPoint(poseStack);
            out.add(new Posed(cube, new Matrix4f(poseStack.last().pose()), new Matrix3f(poseStack.last().normal())));
            poseStack.popPose();
        }
    }

    /**
     * Records {@code bone} and its subtree. Call it from a per-bone task, whose pose stack sits at
     * the bone's pivot. Bones {@code skip} matches are left out together with their children.
     */
    static void collect(GeoBone bone, PoseStack poseStack, Predicate<GeoBone> skip, List<Posed> out) {
        poseStack.pushPose();
        bone.translateAwayFromPivotPoint(poseStack); // back to the bone's own frame, as the main pass has it
        collectChildren(bone, poseStack, skip, out);
        poseStack.popPose();
    }

    private static void collectChildren(GeoBone bone, PoseStack poseStack, Predicate<GeoBone> skip, List<Posed> out) {
        if (skip.test(bone)) {
            return;
        }
        addCubes(bone, poseStack, out);
        for (GeoBone child : bone.children()) {
            poseStack.pushPose();
            RenderUtil.prepMatrixForBone(poseStack, child);
            collectChildren(child, poseStack, skip, out);
            poseStack.popPose();
        }
    }

    /**
     * Emits the recorded cubes' quads that {@code quads} accepts, with V moved by {@code vOffset}
     * (in UV units, 0..1 of the texture height).
     */
    static void emit(List<Posed> cubes, VertexConsumer buffer, int light, int overlay, int color, float vOffset, Predicate<GeoQuad> quads) {
        Vector4f position = new Vector4f();
        for (Posed posed : cubes) {
            for (GeoQuad quad : posed.cube().quads()) {
                if (quad == null || !quads.test(quad)) {
                    continue;
                }
                Vector3f normal = posed.normal().transform(quad.normalVec(), new Vector3f());
                RenderUtil.fixInvertedFlatCube(posed.cube(), normal);
                for (GeoVertex vertex : quad.vertices()) {
                    posed.pose().transform(position.set(vertex.posX(), vertex.posY(), vertex.posZ(), 1F));
                    buffer.addVertex(position.x(), position.y(), position.z(), color, vertex.texU(), vertex.texV() + vOffset,
                            overlay, light, normal.x(), normal.y(), normal.z());
                }
            }
        }
    }
}
