package com.trolmastercard.sexmod.client.render;

import com.geckolib.animatable.GeoAnimatable;
import com.geckolib.cache.model.GeoBone;
import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.GeoRenderer;
import com.geckolib.renderer.base.RenderPassInfo;
import com.geckolib.renderer.layer.GeoRenderLayer;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import org.jspecify.annotations.Nullable;

/**
 * Draws a girl at {@link BaseGirlEntity#renderScale} by scaling her rig's top-level bones (Allie
 * shrinks as she leaves). A layer, because {@code GirlRenderer} cannot override GeckoLib's
 * render-state generic methods.
 */
public class ScaleLayer<T extends GeoAnimatable, R extends GeoRenderState> extends GeoRenderLayer<T, Void, R> {
    private static final DataTicket<Float> SCALE = DataTicket.create(Fapcraft.MOD_ID + "_scale", Float.class);

    public ScaleLayer(GeoRenderer<T, Void, R> renderer) {
        super(renderer);
    }

    @Override
    public void addRenderData(T animatable, @Nullable Void relatedObject, R renderState, float partialTick) {
        if (animatable instanceof BaseGirlEntity girl) {
            renderState.addGeckolibData(SCALE, girl.renderScale(partialTick));
        }
    }

    @Override
    public void preRender(RenderPassInfo<R> pass, SubmitNodeCollector renderTasks) {
        float scale = pass.getOrDefaultGeckolibData(SCALE, 1.0F);
        if (scale >= 1.0F || !pass.willRender()) {
            return;
        }
        GeoBone[] roots = pass.model().topLevelBones();
        pass.addBoneUpdater((info, snapshots) -> {
            for (GeoBone root : roots) {
                var snapshot = snapshots.get(root);
                snapshot.setScale(snapshot.getScaleX() * scale, snapshot.getScaleY() * scale, snapshot.getScaleZ() * scale);
            }
        });
    }
}
