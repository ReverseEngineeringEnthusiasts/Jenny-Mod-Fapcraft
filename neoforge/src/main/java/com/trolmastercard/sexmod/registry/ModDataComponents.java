package com.trolmastercard.sexmod.registry;

import com.mojang.serialization.Codec;
import com.trolmastercard.sexmod.Fapcraft;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModDataComponents {
    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Fapcraft.MOD_ID);

    /** Wishes used on an Allie's lamp, 0-3 (1.12.2 NBT {@code sexmodUses}). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> LAMP_USES =
            COMPONENTS.registerComponentType("lamp_uses", builder -> builder.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** The one player a Galath coin works for. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<UUID>> COIN_OWNER =
            COMPONENTS.registerComponentType("coin_owner", builder -> builder.persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC));

    private ModDataComponents() {
    }
}
