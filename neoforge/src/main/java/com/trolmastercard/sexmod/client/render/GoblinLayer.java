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
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.entity.Action;
import com.trolmastercard.sexmod.entity.GoblinEntity;
import com.trolmastercard.sexmod.entity.GoblinLook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Draws a goblin's body: her own skin, hair and eye colours, one of the ear and hair styles, and the
 * crown for the queen. The main pass skips her body (GeckoLib cannot tint single bones), and
 * everything her clothes cover is never drawn at all.
 */
public class GoblinLayer<T extends GoblinEntity, R extends GeoRenderState> extends GeoRenderLayer<T, Void, R> {
    /** @param tilt pitch in flight; @param hidden the local player carries her and looks out of their own eyes */
    private record Look(GoblinLook look, boolean queen, float tilt, boolean hidden) {
    }

    private static final DataTicket<Look> LOOK = DataTicket.create(Fapcraft.MOD_ID + "_goblin_look", Look.class);
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "textures/entity/goblin/goblin.png");
    private static final String BODY = "body";
    /** From 1.12.2's {@code GoblinRenderer}: which bones take the skin and the hair colour. */
    private static final Set<String> SKIN = Set.of("head", "nose", "neck", "armL", "lowerArmL", "armR", "lowerArmR");
    /** Her leather top; the armor bones alone would leave most of her chest bare. */
    private static final Set<String> TOP = Set.of("meatTorso", "torso", "boobL", "boobL1", "boobL2", "boobR", "boobR1", "boobR2");
    private static final Set<String> LASHES = Set.of("lashR", "lashL", "closedR", "closedL", "browL", "browR");
    private static final Set<String> COVERED = Set.of("preggy", "nippleL", "nippleR", "fuckhole", "vagina", "meatCheekR", "meatCheekL",
            "meatLegL", "meatLegR", "meatShinL", "meatShinR", "meatFootL", "meatFootR", "cum");

    public GoblinLayer(GeoRenderer<T, Void, R> renderer) {
        super(renderer);
    }

    /** On the local player's own shoulder she would fill their view; {@link ArmorLayer} asks as well. */
    static boolean hiddenFromCarrier(GoblinEntity goblin) {
        Minecraft minecraft = Minecraft.getInstance();
        return goblin.isCarried() && goblin.getCurrentAction() != Action.PICK_UP
                && goblin.getCarrier() == minecraft.player && minecraft.options.getCameraType().isFirstPerson();
    }

    @Override
    public void addRenderData(T goblin, @Nullable Void relatedObject, R renderState, float partialTick) {
        float tilt = 0.0F;
        if (goblin.getCurrentAction() == Action.THROWN) {
            // 1.12.2 lerpPositions: -180 degrees flying down, 0 straight up, -90 level or lying.
            Vec3 step = goblin.position().subtract(goblin.xo, goblin.yo, goblin.zo);
            double sum = Math.abs(step.x) + Math.abs(step.y) + Math.abs(step.z);
            double up = sum < 1.0E-3 || goblin.onGround() ? 0.0 : step.y / sum;
            tilt = (float) Mth.lerp(up * 0.5 + 0.5, -Math.PI, 0.0);
        }
        renderState.addGeckolibData(LOOK, new Look(goblin.getLook(), goblin.getRole() == GoblinEntity.Role.QUEEN, tilt, hiddenFromCarrier(goblin)));
    }

    @Override
    public void preRender(RenderPassInfo<R> pass, SubmitNodeCollector renderTasks) {
        Look look = pass.getGeckolibData(LOOK);
        if (look == null || !pass.willRender()) {
            return;
        }
        List<GeoBone> bones = new ArrayList<>();
        pass.model().getBone(BODY).ifPresent(body -> {
            ArrayDeque<GeoBone> queue = new ArrayDeque<>(List.of(body));
            while (!queue.isEmpty()) {
                GeoBone bone = queue.poll();
                bones.add(bone);
                queue.addAll(List.of(bone.children()));
            }
        });
        pass.addBoneUpdater((info, snapshots) -> {
            if (look.hidden) {
                snapshots.get(BODY).ifPresent(body -> body.skipRender(true).skipChildrenRender(true));
                return;
            }
            for (GeoBone bone : bones) {
                snapshots.get(bone).skipRender(true);
            }
            if (look.tilt != 0.0F) {
                snapshots.get(BODY).ifPresent(body -> body.setRotX(look.tilt).setTranslateY(4.0F));
            }
        });
    }

    @Override
    public void addPerBoneRender(RenderPassInfo<R> pass, BiConsumer<GeoBone, PerBoneRender<R>> consumer) {
        Look look = pass.getGeckolibData(LOOK);
        if (pass.willRender() && look != null && !look.hidden) {
            pass.model().getBone(BODY).ifPresent(bone -> consumer.accept(bone, this::submit));
        }
    }

    private void submit(RenderPassInfo<R> pass, GeoBone body, SubmitNodeCollector renderTasks) {
        Look look = pass.getGeckolibData(LOOK);
        PoseStack poseStack = pass.poseStack();
        Map<Integer, List<RigCubes.Posed>> byColor = new LinkedHashMap<>();
        poseStack.pushPose();
        body.translateAwayFromPivotPoint(poseStack);
        collect(body, poseStack, look, byColor);
        poseStack.popPose();
        int light = pass.packedLight(), overlay = pass.packedOverlay(), tint = pass.renderColor();
        byColor.forEach((color, cubes) -> renderTasks.submitCustomGeometry(poseStack, RenderTypes.entityCutout(TEXTURE),
                (pose, buffer) -> RigCubes.emit(cubes, buffer, light, overlay, ARGB.multiply(tint, color), 0.0F, quad -> true)));
    }

    private static void collect(GeoBone bone, PoseStack poseStack, Look look, Map<Integer, List<RigCubes.Posed>> out) {
        String name = bone.name();
        if (COVERED.contains(name) || name.startsWith("armor") || name.contains("crown") && !look.queen) {
            return;
        }
        List<RigCubes.Posed> cubes = new ArrayList<>();
        RigCubes.addCubes(bone, poseStack, cubes);
        if (!cubes.isEmpty()) {
            out.computeIfAbsent(color(name, look.look), color -> new ArrayList<>()).addAll(cubes);
        }
        GoblinLook style = look.look;
        switch (name) {
            case "hair" -> child(bone, style.hair(), poseStack, look, out);
            case "earL" -> ear(bone, style.ears(), style.earLeft(), style.trinketsLeft(), poseStack, look, out);
            case "earR" -> ear(bone, style.ears(), style.earRight(), style.trinketsRight(), poseStack, look, out);
            default -> {
                for (GeoBone child : bone.children()) {
                    into(child, poseStack, () -> collect(child, poseStack, look, out));
                }
            }
        }
    }

    /** One of four ear shapes, each in three cuts, each with up to four rings. */
    private static void ear(GeoBone ear, int shape, int cut, int trinkets, PoseStack poseStack, Look look, Map<Integer, List<RigCubes.Posed>> out) {
        GeoBone[] shapes = ear.children();
        if (shape >= shapes.length || cut >= shapes[shape].children().length) {
            return;
        }
        GeoBone cutBone = shapes[shape].children()[cut];
        into(shapes[shape], poseStack, () -> into(cutBone, poseStack, () -> {
            RigCubes.addCubes(cutBone, poseStack, out.computeIfAbsent(look.look.skinArgb(), color -> new ArrayList<>()));
            GeoBone[] rings = cutBone.children();
            for (int i = 0; i < rings.length; i++) {
                if ((trinkets & 1 << i) != 0) {
                    child(cutBone, i, poseStack, look, out);
                }
            }
        }));
    }

    private static void child(GeoBone parent, int index, PoseStack poseStack, Look look, Map<Integer, List<RigCubes.Posed>> out) {
        if (index < parent.children().length) {
            GeoBone child = parent.children()[index];
            into(child, poseStack, () -> collect(child, poseStack, look, out));
        }
    }

    private static void into(GeoBone bone, PoseStack poseStack, Runnable action) {
        poseStack.pushPose();
        RenderUtil.prepMatrixForBone(poseStack, bone);
        action.run();
        poseStack.popPose();
    }

    private static int color(String bone, GoblinLook look) {
        if (bone.contains("eyeColor")) {
            return look.eyeArgb();
        }
        if (TOP.contains(bone)) {
            return 0xFF000000 | GoblinEntity.LEATHER;
        }
        if (SKIN.contains(bone)) {
            return look.skinArgb();
        }
        return bone.startsWith("hair") || LASHES.contains(bone) ? look.hairArgb() : -1;
    }
}
