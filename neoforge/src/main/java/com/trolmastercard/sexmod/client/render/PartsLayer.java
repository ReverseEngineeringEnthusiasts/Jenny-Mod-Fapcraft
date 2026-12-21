package com.trolmastercard.sexmod.client.render;

import com.geckolib.animatable.GeoAnimatable;
import com.geckolib.cache.GeckoLibResources;
import com.geckolib.cache.model.BakedGeoModel;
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
import com.trolmastercard.sexmod.client.GirlParts;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Draws the custom parts a girl wears ({@link GirlParts}) and hides the bones they cover. A part for
 * one bone is modelled around that bone's pivot, as in 1.12.2; an outfit is modelled on the girl and
 * each of its bones follows the bone of the same name.
 */
public class PartsLayer<T extends GeoAnimatable, R extends GeoRenderState> extends GeoRenderLayer<T, Void, R> {
    private record Worn(GirlParts.Part part, BakedGeoModel model, Identifier texture) {
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final DataTicket<List<Worn>> WORN = DataTicket.create(Fapcraft.MOD_ID + "_parts", (Class) List.class);
    /** Outfit bones 1.12.2's part makers had to name differently from the girl's. */
    private static final Map<String, String> RIG_NAMES = Map.of("customLegL", "legL", "customShinL", "shinL", "customLegR", "legR", "customShinR", "shinR",
            "top", "upperBody", "customArmL", "armL", "customLowerArmL", "lowerArmL", "customArmR", "armR", "customLowerArmR", "lowerArmR");
    /** The slime girl's dressed rig calls the bone on her head differently. */
    private static final Map<String, String> FALLBACKS = Map.of("customHead", "customHat");

    public PartsLayer(GeoRenderer<T, Void, R> renderer) {
        super(renderer);
    }

    @Override
    public void addRenderData(T animatable, @Nullable Void relatedObject, R renderState, float partialTick) {
        if (!(animatable instanceof BaseGirlEntity girl) || girl.getWornParts().isEmpty()) {
            return;
        }
        List<Worn> worn = new ArrayList<>();
        for (Identifier id : girl.getWornParts()) {
            GirlParts.Part part = GirlParts.get(id);
            if (part == null || !GirlParts.fits(part, girl) || !part.undressed() && !girl.isDressed()) {
                continue;
            }
            BakedGeoModel model = GeckoLibResources.getBakedModels().cache().get(part.model().orElse(id));
            if (model != null) {
                worn.add(new Worn(part, model, part.texture().orElse(id.withPath(path -> "textures/girl_parts/" + path + ".png"))));
            }
        }
        renderState.addGeckolibData(WORN, worn);
    }

    @Override
    public void preRender(RenderPassInfo<R> pass, SubmitNodeCollector renderTasks) {
        List<Worn> worn = pass.getGeckolibData(WORN);
        if (worn == null || worn.isEmpty() || !pass.willRender()) {
            return;
        }
        pass.addBoneUpdater((info, snapshots) -> {
            for (Worn part : worn) {
                for (String bone : part.part.hides()) {
                    snapshots.get(bone).ifPresent(snapshot -> snapshot.skipRender(true).skipChildrenRender(true));
                }
            }
        });
    }

    @Override
    public void addPerBoneRender(RenderPassInfo<R> pass, BiConsumer<GeoBone, PerBoneRender<R>> consumer) {
        List<Worn> worn = pass.getGeckolibData(WORN);
        if (worn == null || !pass.willRender()) {
            return;
        }
        for (Worn part : worn) {
            String name = part.part.rigBone().orElse(null);
            if (name == null) {
                for (GeoBone bone : part.model.topLevelBones()) {
                    this.addOutfit(pass, part, bone, consumer);
                }
                continue;
            }
            pass.model().getBone(name).or(() -> pass.model().getBone(FALLBACKS.getOrDefault(name, name))).ifPresent(rigBone ->
                    consumer.accept(rigBone, (info, bone, tasks) -> {
                        List<RigCubes.Posed> cubes = new ArrayList<>();
                        for (GeoBone root : part.model.topLevelBones()) {
                            collect(info, root, info.poseStack(), false, cubes);
                        }
                        submit(info, part, cubes, tasks);
                    }));
        }
    }

    private static @Nullable GeoBone rigBone(RenderPassInfo<?> pass, GeoBone bone) {
        return pass.model().getBone(RIG_NAMES.getOrDefault(bone.name(), bone.name())).orElse(null);
    }

    /** Hands {@code bone} and everything below it to the girl's bones of the same names. */
    private void addOutfit(RenderPassInfo<R> pass, Worn part, GeoBone bone, BiConsumer<GeoBone, PerBoneRender<R>> consumer) {
        GeoBone rigBone = rigBone(pass, bone);
        if (rigBone != null) {
            consumer.accept(rigBone, (info, self, tasks) -> {
                List<RigCubes.Posed> cubes = new ArrayList<>();
                PoseStack poseStack = info.poseStack();
                poseStack.pushPose();
                self.translateAwayFromPivotPoint(poseStack);
                RigCubes.addCubes(bone, poseStack, cubes);
                for (GeoBone child : bone.children()) {
                    collect(info, child, poseStack, true, cubes);
                }
                poseStack.popPose();
                submit(info, part, cubes, tasks);
            });
        }
        for (GeoBone child : bone.children()) {
            this.addOutfit(pass, part, child, consumer);
        }
    }

    /** {@code outfit}: leave out bones that follow a bone of the girl themselves. */
    private static void collect(RenderPassInfo<?> pass, GeoBone bone, PoseStack poseStack, boolean outfit, List<RigCubes.Posed> out) {
        if (outfit && rigBone(pass, bone) != null) {
            return;
        }
        poseStack.pushPose();
        RenderUtil.prepMatrixForBone(poseStack, bone);
        RigCubes.addCubes(bone, poseStack, out);
        for (GeoBone child : bone.children()) {
            collect(pass, child, poseStack, outfit, out);
        }
        poseStack.popPose();
    }

    private static <R extends GeoRenderState> void submit(RenderPassInfo<R> pass, Worn part, List<RigCubes.Posed> cubes, SubmitNodeCollector tasks) {
        if (cubes.isEmpty()) {
            return;
        }
        int light = part.part.glowing() ? LightCoordsUtil.FULL_BRIGHT : pass.packedLight(), overlay = pass.packedOverlay(), tint = pass.renderColor();
        tasks.submitCustomGeometry(pass.poseStack(), RenderTypes.entityCutout(part.texture),
                (pose, buffer) -> RigCubes.emit(cubes, buffer, light, overlay, tint, 0.0F, quad -> true));
    }
}
