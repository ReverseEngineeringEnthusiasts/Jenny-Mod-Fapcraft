package com.trolmastercard.sexmod.client.render;

import com.geckolib.constant.DataTickets;
import com.geckolib.renderer.GeoEntityRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Renders any {@link BaseGirlEntity} with a {@link GirlGeoModel}, plus her armor, her weapon and the
 * scene partner's body.
 */
public class GirlRenderer<T extends BaseGirlEntity> extends GeoEntityRenderer<T, LivingEntityRenderState> {
    // GeckoLib injects GeoRenderState into LivingEntityRenderState at runtime only, so the layer's
    // generic bound cannot be met statically here: attach it raw.
    @SuppressWarnings({"unchecked", "rawtypes"})
    public GirlRenderer(EntityRendererProvider.Context context, String name, ArmorBones armor) {
        this(context, name, new GirlGeoModel<>(name), armor);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public GirlRenderer(EntityRendererProvider.Context context, String name, GirlGeoModel<T> model, ArmorBones armor) {
        super(context, model);
        this.shadowRadius = 0.4F;
        this.withRenderLayer((com.geckolib.renderer.layer.GeoRenderLayer) new ArmorLayer((com.geckolib.renderer.base.GeoRenderer) this, armor,
                Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "textures/entity/" + name + "/" + name + ".png")));
        this.withRenderLayer((com.geckolib.renderer.layer.GeoRenderLayer) new WeaponLayer(context, (com.geckolib.renderer.base.GeoRenderer) this));
        this.withRenderLayer((com.geckolib.renderer.layer.GeoRenderLayer) new PartnerBodyLayer((com.geckolib.renderer.base.GeoRenderer) this));
        this.withRenderLayer((com.geckolib.renderer.layer.GeoRenderLayer) new HiddenBonesLayer((com.geckolib.renderer.base.GeoRenderer) this));
        this.withRenderLayer((com.geckolib.renderer.layer.GeoRenderLayer) new PartsLayer((com.geckolib.renderer.base.GeoRenderer) this));
        this.withRenderLayer((com.geckolib.renderer.layer.GeoRenderLayer) new ScaleLayer((com.geckolib.renderer.base.GeoRenderer) this));
    }

    /** Adds a layer of her own, attached raw like the others. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void addLayer(java.util.function.Function<com.geckolib.renderer.base.GeoRenderer, com.geckolib.renderer.layer.GeoRenderLayer> layer) {
        this.withRenderLayer(layer.apply((com.geckolib.renderer.base.GeoRenderer) this));
    }

    @Override
    public void addRenderData(T girl, @Nullable Void relatedObject, LivingEntityRenderState renderState, float partialTick) {
        // GeckoLib mixes GeoRenderState into every EntityRenderState at runtime.
        ((GeoRenderState) renderState).addGeckolibData(GirlGeoModel.DRESSED, girl.isDressed());
        Player carrier = girl.attachedTo();
        if (carrier != null) { // exactly on them, whichever of the two ticked first
            renderState.x = Mth.lerp(partialTick, carrier.xOld, carrier.getX());
            renderState.y = Mth.lerp(partialTick, carrier.yOld, carrier.getY());
            renderState.z = Mth.lerp(partialTick, carrier.zOld, carrier.getZ());
            ((GeoRenderState) renderState).addGeckolibData(DataTickets.POSITION, new Vec3(renderState.x, renderState.y, renderState.z));
        }
    }

    /** The girl stays visible while the camera sits inside her rig's partner head. */
    @Override
    public boolean shouldRender(T girl, net.minecraft.client.renderer.culling.Frustum frustum, double camX, double camY, double camZ) {
        return girl.isInScene() || super.shouldRender(girl, frustum, camX, camY, camZ);
    }
}
