package com.trolmastercard.sexmod.client.render;

import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.jspecify.annotations.Nullable;

/** Renders any {@link BaseGirlEntity} with a {@link GirlGeoModel}. */
public class GirlRenderer<T extends BaseGirlEntity> extends GeoEntityRenderer<T, LivingEntityRenderState> {
    public GirlRenderer(EntityRendererProvider.Context context, String name) {
        super(context, new GirlGeoModel<>(name));
        this.shadowRadius = 0.4F;
    }

    @Override
    public void addRenderData(T girl, @Nullable Void relatedObject, LivingEntityRenderState renderState, float partialTick) {
        // GeckoLib mixes GeoRenderState into every EntityRenderState at runtime.
        ((GeoRenderState) renderState).addGeckolibData(GirlGeoModel.DRESSED, girl.isDressed());
    }
}
