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
import com.trolmastercard.sexmod.entity.GoblinEntity;
import com.trolmastercard.sexmod.entity.KoboldEntity;
import com.trolmastercard.sexmod.entity.KoboldLook;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Draws a kobold's body in her tribe's colours, with her own horns, freckles, packs and eyes, and
 * the crown for the leader. As with {@link GoblinLayer} the main pass skips her body, and what her
 * clothes cover is never drawn.
 */
public class KoboldLayer<T extends KoboldEntity, R extends GeoRenderState> extends GeoRenderLayer<T, Void, R> {
    private record Look(KoboldLook look, boolean leader) {
    }

    private static final DataTicket<Look> LOOK = DataTicket.create(Fapcraft.MOD_ID + "_kobold_look", Look.class);
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "textures/entity/kobold/kobold.png");
    private static final String BODY = "body";
    private static final Set<String> COVERED = Set.of("boobs", "fleshL", "fleshR", "vagina", "fuckhole", "assholeCoverUp", "assholeCoverUp2",
            "tounge", "egg", "blush", "blowOpening", "curvesL", "curvesR", "kneeL", "kneeR");
    /** Mouth shapes; only the plain one shows. */
    private static final Set<String> MOODS = Set.of("happy", "sad", "open");
    private static final Set<String> TOP = Set.of("torsoL", "torsoR", "torso");
    /** From 1.12.2's {@code KoboldRenderer}: which bones take the belly colour. */
    private static final Pattern BELLY = Pattern.compile("frontNeck|layer2?|down\\d?|hornD[RL]3S");
    private static final Pattern MAIN = Pattern.compile(
            "neck|head|snout|hip|(leg|shin|toes|arm|lowerArm|side)[LR]|ellbow[LR]|tail\\d?|horn(UL|UR)\\d|hornD[RL]\\d+M?|freckles\\w+");
    private static final Pattern HORN = Pattern.compile("horn([UD])[LR](\\d)");
    private static final Pattern FRECKLES = Pattern.compile("freckles([AH])[LR](\\d)");

    public KoboldLayer(GeoRenderer<T, Void, R> renderer) {
        super(renderer);
    }

    @Override
    public void addRenderData(T kobold, @Nullable Void relatedObject, R renderState, float partialTick) {
        renderState.addGeckolibData(LOOK, new Look(kobold.getLook(), kobold.isLeader()));
    }

    @Override
    public void preRender(RenderPassInfo<R> pass, SubmitNodeCollector renderTasks) {
        if (!pass.willRender()) {
            return;
        }
        Look look = pass.getGeckolibData(LOOK);
        List<GeoBone> bones = new ArrayList<>();
        pass.model().getBone(BODY).ifPresent(body -> {
            ArrayDeque<GeoBone> queue = new ArrayDeque<>(List.of(body));
            while (!queue.isEmpty()) {
                GeoBone bone = queue.poll();
                bones.add(bone);
                queue.addAll(List.of(bone.children()));
            }
        });
        float eyes = look == null ? 1.0F : 1.0F + 0.2F * look.look.eyeSize() / 7.0F;
        pass.addBoneUpdater((info, snapshots) -> {
            for (GeoBone bone : bones) {
                snapshots.get(bone).skipRender(true);
            }
            for (String eye : new String[] {"eyeL", "eyeR"}) {
                snapshots.get(eye).ifPresent(bone -> bone.setScale(bone.getScaleX() * eyes, bone.getScaleY() * eyes, bone.getScaleZ()));
            }
        });
    }

    @Override
    public void addPerBoneRender(RenderPassInfo<R> pass, BiConsumer<GeoBone, PerBoneRender<R>> consumer) {
        if (pass.willRender() && pass.getGeckolibData(LOOK) != null) {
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

    private static boolean isHidden(String name, Look look) {
        if (COVERED.contains(name) || MOODS.contains(name) || name.startsWith("armor") || name.equals("crown") && !look.leader) {
            return true;
        }
        KoboldLook style = look.look;
        Matcher horn = HORN.matcher(name);
        if (horn.matches()) {
            return Integer.parseInt(horn.group(2)) != (horn.group(1).equals("U") ? style.hornsUp() : style.hornsDown());
        }
        Matcher freckles = FRECKLES.matcher(name);
        if (freckles.matches()) {
            return Integer.parseInt(freckles.group(2)) != (freckles.group(1).equals("A") ? style.armFreckles() : style.hipFreckles());
        }
        return name.equals("backpack") && style.pack() > 1 || name.equals("tailpack") && style.pack() != 1 && style.pack() != 2;
    }

    private static void collect(GeoBone bone, PoseStack poseStack, Look look, Map<Integer, List<RigCubes.Posed>> out) {
        if (isHidden(bone.name(), look)) {
            return;
        }
        collect(bone, poseStack, look, color(bone.name(), look.look), out);
    }

    private static void collect(GeoBone bone, PoseStack poseStack, Look look, int color, Map<Integer, List<RigCubes.Posed>> out) {
        List<RigCubes.Posed> cubes = new ArrayList<>();
        RigCubes.addCubes(bone, poseStack, cubes);
        if (!cubes.isEmpty()) {
            out.computeIfAbsent(color, key -> new ArrayList<>()).addAll(cubes);
        }
        for (GeoBone child : bone.children()) {
            poseStack.pushPose();
            RenderUtil.prepMatrixForBone(poseStack, child);
            collect(child, poseStack, look, out);
            poseStack.popPose();
        }
    }

    private static int color(String bone, KoboldLook look) {
        if (bone.startsWith("iris")) {
            return look.eyeArgb();
        }
        if (TOP.contains(bone)) {
            return 0xFF000000 | GoblinEntity.LEATHER;
        }
        if (BELLY.matcher(bone).matches()) {
            return look.bellyArgb();
        }
        return MAIN.matcher(bone).matches() ? look.bodyArgb() : -1;
    }
}
