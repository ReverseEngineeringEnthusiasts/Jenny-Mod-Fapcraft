package com.trolmastercard.sexmod.network;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.tribe.Tribe;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** CLIENT -> SERVER: "I want the wild tribe of this kobold, under this name." Checked by {@link Tribe#claim}. */
public record ClaimTribePayload(int entityId, String name) implements CustomPacketPayload {
    public static final Type<ClaimTribePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "claim_tribe"));

    public static final StreamCodec<ByteBuf, ClaimTribePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClaimTribePayload::entityId,
            ByteBufCodecs.stringUtf8(Tribe.MAX_NAME), ClaimTribePayload::name,
            ClaimTribePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
