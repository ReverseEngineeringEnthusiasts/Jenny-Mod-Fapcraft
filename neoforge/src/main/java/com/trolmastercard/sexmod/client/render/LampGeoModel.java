package com.trolmastercard.sexmod.client.render;

import com.geckolib.model.GeoModel;
import com.geckolib.renderer.base.GeoRenderState;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.item.AlliesLampItem;
import net.minecraft.resources.Identifier;

/** Allie's lamp: {@code geckolib/models/allie/lamp.geo.json} with its rub animation (1.12.2 {@code AlliesLampModel}). */
public class LampGeoModel extends GeoModel<AlliesLampItem> {
    private static final Identifier MODEL = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "allie/lamp");
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "textures/entity/allie/lamp.png");

    @Override
    public Identifier getModelResource(GeoRenderState renderState) {
        return MODEL;
    }

    @Override
    public Identifier getTextureResource(GeoRenderState renderState) {
        return TEXTURE;
    }

    @Override
    public Identifier getAnimationResource(AlliesLampItem animatable) {
        return MODEL;
    }
}
