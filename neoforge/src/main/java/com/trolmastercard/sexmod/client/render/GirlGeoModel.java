package com.trolmastercard.sexmod.client.render;

import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.model.GeoModel;
import com.geckolib.renderer.base.GeoRenderState;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import net.minecraft.resources.Identifier;

/**
 * GeckoLib model for a girl with a dressed and a nude geometry sharing one texture,
 * e.g. {@code geckolib/models/jenny/jennydressed.geo.json} and {@code jennynude.geo.json}.
 */
public class GirlGeoModel<T extends BaseGirlEntity> extends GeoModel<T> {
    public static final DataTicket<Boolean> DRESSED = DataTicket.create("sexmod_dressed", Boolean.class);

    private final Identifier dressedModel;
    private final Identifier nudeModel;
    private final Identifier texture;
    private final Identifier animations;

    /** {@code name} is both the folder and the file prefix, e.g. {@code "jenny"}. */
    public GirlGeoModel(String name) {
        this(name, name + "dressed", name + "nude");
    }

    /** For rigs whose files are named differently, e.g. Ellie's {@code dressed} and {@code nude}. */
    public GirlGeoModel(String name, String dressedFile, String nudeFile) {
        this.dressedModel = id(name + "/" + dressedFile);
        this.nudeModel = id(name + "/" + nudeFile);
        this.texture = id("textures/entity/" + name + "/" + name + ".png");
        this.animations = id(name + "/" + name);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, path);
    }

    @Override
    public Identifier getModelResource(GeoRenderState renderState) {
        return renderState.getOrDefaultGeckolibData(DRESSED, true) ? this.dressedModel : this.nudeModel;
    }

    @Override
    public Identifier getTextureResource(GeoRenderState renderState) {
        return this.texture;
    }

    @Override
    public Identifier getAnimationResource(T animatable) {
        return this.animations;
    }
}
