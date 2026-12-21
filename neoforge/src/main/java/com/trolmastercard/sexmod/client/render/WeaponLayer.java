package com.trolmastercard.sexmod.client.render;

import com.geckolib.cache.model.GeoBone;
import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.GeoRenderer;
import com.geckolib.renderer.layer.builtin.BlockAndItemGeoLayer;
import com.geckolib.util.RenderUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.entity.Action;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.entity.GirlEquipment;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The weapon in her right hand (bone {@code weapon}) while she fights: the main-hand weapon in
 * attack mode 1, the bow in mode 2, nothing otherwise. Poses from 1.12.2's
 * {@code GirlRenderer.renderHeldItem}: bows and slashes turn 140° about X; the stab
 * ({@code attack0}) is moved forward and turned 50°.
 */
public class WeaponLayer<T extends BaseGirlEntity, R extends GeoRenderState> extends BlockAndItemGeoLayer<T, Void, R> {
    private static final String BONE = "weapon", OFFHAND = "offhand";
    private static final DataTicket<Float> OFFHAND_SCALE = DataTicket.create(Fapcraft.MOD_ID + "_offhand_scale", Float.class);
    /** Galath's dash: 1.12.2 drew her sword larger and turned 110 degrees. */
    private static final DataTicket<Boolean> GREATSWORD = DataTicket.create(Fapcraft.MOD_ID + "_weapon_greatsword", Boolean.class);
    private static final DataTicket<Boolean> STAB = DataTicket.create(Fapcraft.MOD_ID + "_weapon_stab", Boolean.class);

    public WeaponLayer(EntityRendererProvider.Context context, GeoRenderer<T, Void, R> renderer) {
        super(context, renderer);
    }

    @Override
    protected List<RenderData> getRelevantBones(T girl, @Nullable Void relatedObject, R renderState, float partialTick) {
        ItemStack stack = switch (girl.getAttackMode()) {
            case 1 -> girl.getItemBySlot(GirlEquipment.WEAPON.slot);
            case 2 -> girl.getItemBySlot(GirlEquipment.BOW.slot);
            default -> girl.shownItem();
        };
        ItemDisplayContext context = ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        List<RenderData> items = new ArrayList<>(2);
        if (!stack.isEmpty()) {
            items.add(RenderData.item(BONE, context, RenderUtil.createRenderStateForItem(stack, this.itemModelResolver, context, girl)));
        }
        ItemStack offhand = girl.shownOffhandItem();
        if (!offhand.isEmpty()) {
            items.add(RenderData.item(OFFHAND, context, RenderUtil.createRenderStateForItem(offhand, this.itemModelResolver, context, girl)));
        }
        return items;
    }

    @Override
    public void addRenderData(T girl, @Nullable Void relatedObject, R renderState, float partialTick) {
        List<RenderData> contents = this.getRelevantBones(girl, relatedObject, renderState, partialTick);
        if (!contents.isEmpty()) {
            renderState.addGeckolibData(CONTENTS, contents);
            renderState.addGeckolibData(OFFHAND_SCALE, girl.offhandItemScale());
            renderState.addGeckolibData(GREATSWORD, girl.getCurrentAction() == Action.ATTACK_SWORD);
            renderState.addGeckolibData(STAB, girl.getAttackMode() == 1 && girl.getCurrentAction() == Action.ATTACK
                    && Math.floorMod(girl.getAttackCount(), 3) == 0);
        }
    }

    @Override
    protected void submitItemStackRender(PoseStack poseStack, GeoBone bone, ItemStackRenderState itemState, ItemDisplayContext context,
                                         R renderState, SubmitNodeCollector renderTasks, int packedLight) {
        poseStack.pushPose();
        if (bone.name().equals(OFFHAND)) {
            Float scale = renderState.getGeckolibData(OFFHAND_SCALE);
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            poseStack.scale(scale == null ? 1.0F : scale, scale == null ? 1.0F : scale, scale == null ? 1.0F : scale);
        } else if (Boolean.TRUE.equals(renderState.getGeckolibData(GREATSWORD))) {
            poseStack.scale(1.5F, 1.0F, 2.0F);
            poseStack.translate(0.0F, 0.0F, 0.05F);
            poseStack.mulPose(Axis.XP.rotationDegrees(110.0F));
        } else if (Boolean.TRUE.equals(renderState.getGeckolibData(STAB))) {
            poseStack.translate(0.0F, -0.03F, -0.2F);
            poseStack.mulPose(Axis.XP.rotationDegrees(50.0F));
        } else {
            poseStack.mulPose(Axis.XP.rotationDegrees(140.0F));
        }
        super.submitItemStackRender(poseStack, bone, itemState, context, renderState, renderTasks, packedLight);
        poseStack.popPose();
    }
}
