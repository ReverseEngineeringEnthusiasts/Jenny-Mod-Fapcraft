package com.trolmastercard.sexmod.network;

import com.trolmastercard.sexmod.Fapcraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * CLIENT -> SERVER: a transformed player's menu. With the sender's own entity id and
 * {@link #CLOTHES} they dress or undress; with another player's id it asks that player for the scene
 * {@code option}, who then has to accept ({@link com.trolmastercard.sexmod.form.FormScenes#ask}).
 */
public record FormActionPayload(int playerId, String option) implements CustomPacketPayload {
    public static final String CLOTHES = "clothes";
    public static final Type<FormActionPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "form_action"));
    public static final StreamCodec<ByteBuf, FormActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FormActionPayload::playerId,
            ByteBufCodecs.stringUtf8(32), FormActionPayload::option,
            FormActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
