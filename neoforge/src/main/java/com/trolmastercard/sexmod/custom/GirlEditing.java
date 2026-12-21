package com.trolmastercard.sexmod.custom;

import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.form.PlayerForm;
import com.trolmastercard.sexmod.form.PlayerForms;
import com.trolmastercard.sexmod.item.GirlWandItem;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jspecify.annotations.Nullable;

/**
 * The girl wand: who may change how a girl looks, and the change itself. 1.12.2 stored whatever model
 * string any client sent for any girl; here the server checks the wand, the distance and the owner.
 */
public final class GirlEditing {
    private GirlEditing() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(GirlEditing::onInteract);
    }

    /** Why {@code player} may not edit {@code girl}, or null if they may. Both sides ask. */
    public static @Nullable Component refusal(Player player, BaseGirlEntity girl) {
        if (!GirlWandItem.isHeldBy(player)) {
            return Component.translatable("message.sexmod.wand_needed");
        }
        if (!girl.isAlive() || girl.distanceToSqr(player) > BaseGirlEntity.INTERACT_RANGE * BaseGirlEntity.INTERACT_RANGE) {
            return Component.translatable("message.sexmod.too_far");
        }
        if (girl.isInScene() || girl.isPlayedForm()) {
            return Component.translatable("message.sexmod.busy", girl.getDisplayName());
        }
        if (girl.getMaster() != null && !girl.getMaster().equals(player.getUUID()) && !player.hasInfiniteMaterials()) {
            return Component.translatable("message.sexmod.not_your_girl", girl.getDisplayName());
        }
        return null;
    }

    /**
     * SERVER: gives the girl {@code entityId}, or the player's own form with their own id, the design
     * {@code code} stands for.
     */
    public static boolean edit(ServerPlayer player, int entityId, String code) {
        GirlDesign design = GirlDesign.parse(code);
        if (design == null) {
            player.sendOverlayMessage(Component.translatable("message.sexmod.bad_model_code"));
            return false;
        }
        if (entityId == player.getId()) {
            PlayerForm form = PlayerForms.get(player);
            if (form == null || !GirlWandItem.isHeldBy(player)) {
                player.sendOverlayMessage(Component.translatable(form == null ? "message.sexmod.no_girl_to_edit" : "message.sexmod.wand_needed"));
                return false;
            }
            PlayerForms.redesign(player, design);
            return true;
        }
        if (!(player.level().getEntity(entityId) instanceof BaseGirlEntity girl)) {
            return false;
        }
        Component refusal = refusal(player, girl);
        if (refusal != null) {
            player.sendOverlayMessage(refusal);
            return false;
        }
        girl.applyDesign(design);
        return true;
    }

    /** SERVER: {@code /setmodelcode}, for the girl the player looks at or else their own form. */
    public static boolean editLookedAt(ServerPlayer player, String code) {
        Vec3 eyes = player.getEyePosition(), reach = player.getViewVector(1.0F).scale(BaseGirlEntity.INTERACT_RANGE);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eyes, eyes.add(reach), player.getBoundingBox().expandTowards(reach).inflate(1.0),
                entity -> entity instanceof BaseGirlEntity, BaseGirlEntity.INTERACT_RANGE * BaseGirlEntity.INTERACT_RANGE);
        return edit(player, hit == null ? player.getId() : hit.getEntity().getId(), code);
    }

    /** Before the girl's own menu: with the wand in hand, a click on her opens the editor. */
    private static void onInteract(PlayerInteractEvent.EntityInteract event) {
        Entity target = event.getTarget();
        if (target instanceof BaseGirlEntity girl && event.getItemStack().getItem() instanceof GirlWandItem) {
            Player player = event.getEntity();
            if (player.level().isClientSide()) {
                Component refusal = refusal(player, girl);
                if (refusal != null) {
                    player.sendOverlayMessage(refusal);
                } else {
                    GirlWandItem.openEditor.accept(girl);
                }
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }
}
