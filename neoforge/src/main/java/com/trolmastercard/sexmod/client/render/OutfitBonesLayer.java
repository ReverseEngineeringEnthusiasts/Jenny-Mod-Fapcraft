package com.trolmastercard.sexmod.client.render;

import com.geckolib.animatable.GeoAnimatable;
import com.geckolib.cache.model.BakedGeoModel;
import com.geckolib.cache.model.GeoBone;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.GeoRenderer;
import com.geckolib.renderer.base.RenderPassInfo;
import com.geckolib.renderer.layer.GeoRenderLayer;
import net.minecraft.client.renderer.SubmitNodeCollector;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Hides the outfit armor bones ({@code armor*}). In 1.12.2 they only showed for equipped armor
 * slots; equipment comes with the companion port, so until then they stay hidden, as they did
 * with empty slots.
 */
public class OutfitBonesLayer<T extends GeoAnimatable, R extends GeoRenderState> extends GeoRenderLayer<T, Void, R> {
    private static final Map<BakedGeoModel, List<String>> ARMOR_BONES = Collections.synchronizedMap(new WeakHashMap<>());

    public OutfitBonesLayer(GeoRenderer<T, Void, R> renderer) {
        super(renderer);
    }

    @Override
    public void preRender(RenderPassInfo<R> pass, SubmitNodeCollector renderTasks) {
        if (!pass.willRender()) {
            return;
        }
        List<String> bones = ARMOR_BONES.computeIfAbsent(pass.model(), OutfitBonesLayer::armorBones);
        pass.addBoneUpdater((info, snapshots) -> {
            for (String bone : bones) {
                snapshots.get(bone).ifPresent(snapshot -> snapshot.skipRender(true).skipChildrenRender(true));
            }
        });
    }

    private static List<String> armorBones(BakedGeoModel model) {
        List<String> names = new ArrayList<>();
        ArrayDeque<GeoBone> queue = new ArrayDeque<>(List.of(model.topLevelBones()));
        while (!queue.isEmpty()) {
            GeoBone bone = queue.poll();
            if (bone.name().startsWith("armor")) {
                names.add(bone.name());
            }
            queue.addAll(List.of(bone.children()));
        }
        return List.copyOf(names);
    }
}
