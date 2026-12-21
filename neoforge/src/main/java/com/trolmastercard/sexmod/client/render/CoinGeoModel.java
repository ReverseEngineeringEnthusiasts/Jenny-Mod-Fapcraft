package com.trolmastercard.sexmod.client.render;

import com.geckolib.model.GeoModel;
import com.geckolib.renderer.base.GeoRenderState;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.item.GalathCoinItem;
import net.minecraft.resources.Identifier;

/** Galath's coin with its summon animation. */
public class CoinGeoModel extends GeoModel<GalathCoinItem> {
    private static final Identifier MODEL = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "galath/galath_coin");
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "textures/items/galath_coin/galath_coin.png");

    @Override
    public Identifier getModelResource(GeoRenderState renderState) {
        return MODEL;
    }

    @Override
    public Identifier getTextureResource(GeoRenderState renderState) {
        return TEXTURE;
    }

    @Override
    public Identifier getAnimationResource(GalathCoinItem animatable) {
        return MODEL;
    }
}
