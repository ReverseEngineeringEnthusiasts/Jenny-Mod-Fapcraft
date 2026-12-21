package com.trolmastercard.sexmod.client.render;

import com.mojang.serialization.MapCodec;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** {@code sexmod:points_at_girl}: the girl wand lights up while its holder looks at a girl. */
public record PointsAtGirl() implements ConditionalItemModelProperty {
    public static final MapCodec<PointsAtGirl> MAP_CODEC = MapCodec.unit(new PointsAtGirl());

    @Override
    public boolean get(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner, int seed, ItemDisplayContext context) {
        Minecraft minecraft = Minecraft.getInstance();
        return owner != null && owner == minecraft.player && minecraft.crosshairPickEntity instanceof BaseGirlEntity;
    }

    @Override
    public MapCodec<PointsAtGirl> type() {
        return MAP_CODEC;
    }
}
