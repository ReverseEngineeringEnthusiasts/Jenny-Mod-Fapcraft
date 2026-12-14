package com.trolmastercard.sexmod.network;

import com.trolmastercard.sexmod.Fapcraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * CLIENT -> SERVER: "I picked {@code optionId} in this girl's menu."
 * <p>
 * Carries no player id: the server uses the connection's player. The option id is only
 * matched against the girl's own option list, so an unknown id does nothing.
 */
public record RequestGirlActionPayload(int entityId, String optionId) implements CustomPacketPayload {
    public static final Type<RequestGirlActionPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "request_girl_action"));

    public static final StreamCodec<ByteBuf, RequestGirlActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RequestGirlActionPayload::entityId,
            ByteBufCodecs.stringUtf8(32), RequestGirlActionPayload::optionId,
            RequestGirlActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
