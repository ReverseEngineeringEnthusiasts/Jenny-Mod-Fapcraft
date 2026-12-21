package com.trolmastercard.sexmod.client.render;

import com.geckolib.model.GeoModel;
import com.geckolib.renderer.base.GeoRenderState;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.item.DragonStaffItem;
import net.minecraft.resources.Identifier;

/** The Dragon Staff: {@code geckolib/models/kobold/staff.geo.json}. */
public class StaffGeoModel extends GeoModel<DragonStaffItem> {
    private static final Identifier MODEL = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "kobold/staff");
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "textures/entity/kobold/staff.png");

    @Override
    public Identifier getModelResource(GeoRenderState renderState) {
        return MODEL;
    }

    @Override
    public Identifier getTextureResource(GeoRenderState renderState) {
        return TEXTURE;
    }

    @Override
    public Identifier getAnimationResource(DragonStaffItem animatable) {
        return MODEL;
    }
}
