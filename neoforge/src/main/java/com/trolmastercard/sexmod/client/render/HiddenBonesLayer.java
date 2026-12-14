package com.trolmastercard.sexmod.client.render;

import com.geckolib.animatable.GeoAnimatable;
import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.GeoRenderer;
import com.geckolib.renderer.base.RenderPassInfo;
import com.geckolib.renderer.layer.GeoRenderLayer;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Hides the bones {@link BaseGirlEntity#hiddenBones()} names, e.g. the slime girl's bed outside doggy. */
public class HiddenBonesLayer<T extends GeoAnimatable, R extends GeoRenderState> extends GeoRenderLayer<T, Void, R> {
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final DataTicket<List<String>> HIDDEN = DataTicket.create(Fapcraft.MOD_ID + "_hidden_bones", (Class) List.class);

    public HiddenBonesLayer(GeoRenderer<T, Void, R> renderer) {
        super(renderer);
    }

    @Override
    public void addRenderData(T animatable, @Nullable Void relatedObject, R renderState, float partialTick) {
        if (animatable instanceof BaseGirlEntity girl) {
            renderState.addGeckolibData(HIDDEN, girl.hiddenBones());
        }
    }

    @Override
    public void preRender(RenderPassInfo<R> pass, SubmitNodeCollector renderTasks) {
        List<String> hidden = pass.getGeckolibData(HIDDEN);
        if (hidden == null || hidden.isEmpty() || !pass.willRender()) {
            return;
        }
        pass.addBoneUpdater((info, snapshots) -> {
            for (String bone : hidden) {
                snapshots.get(bone).ifPresent(snapshot -> snapshot.skipRender(true).skipChildrenRender(true));
            }
        });
    }
}
