package com.trolmastercard.sexmod.item;

import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.form.PlayerForms;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * The girl wand: used on a girl, or in the air by a transformed player, it opens the editor on the
 * client; hitting a girl with it copies her model code and does not hurt her. Changes go to the
 * server ({@link com.trolmastercard.sexmod.network.EditGirlPayload}).
 */
public class GirlWandItem extends Item {
    /** Set by the client entry point; a girl, or the player for their own form. */
    public static Consumer<LivingEntity> openEditor = target -> {};
    /** Set by the client entry point; puts her model code on the clipboard. */
    public static Consumer<BaseGirlEntity> copyCode = girl -> {};

    public GirlWandItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static boolean isHeldBy(Player player) {
        return player.getMainHandItem().getItem() instanceof GirlWandItem || player.getOffhandItem().getItem() instanceof GirlWandItem;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (PlayerForms.get(player) == null) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            openEditor.accept(player);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean onLeftClickEntity(ItemStack stack, Player player, Entity entity) {
        if (!(entity instanceof BaseGirlEntity girl)) {
            return false;
        }
        if (player.level().isClientSide()) {
            copyCode.accept(girl);
        }
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("item.sexmod.girl_wand.use").withStyle(ChatFormatting.GRAY));
    }
}
