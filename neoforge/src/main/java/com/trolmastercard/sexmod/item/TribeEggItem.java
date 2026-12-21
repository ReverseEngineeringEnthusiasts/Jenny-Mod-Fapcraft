package com.trolmastercard.sexmod.item;

import com.trolmastercard.sexmod.tribe.Tribes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

/** 1.12.2's tribe egg: a whole wild tribe where it is used. */
public class TribeEggItem extends Item {
    public TribeEggItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getLevel() instanceof ServerLevel level) {
            Tribes.spawn(level, Vec3.atBottomCenterOf(context.getClickedPos().relative(context.getClickedFace())), EntitySpawnReason.SPAWN_ITEM_USE);
            context.getItemInHand().consume(1, context.getPlayer());
        }
        return InteractionResult.SUCCESS;
    }
}
