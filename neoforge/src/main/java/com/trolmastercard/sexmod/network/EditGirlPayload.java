package com.trolmastercard.sexmod.network;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.custom.GirlDesign;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * CLIENT -> SERVER: the girl wand's editor asks for a design ({@link GirlDesign#code}) for a girl, or
 * with the sender's own id for their form. {@link com.trolmastercard.sexmod.custom.GirlEditing#edit}
 * decides.
 */
public record EditGirlPayload(int entityId, String code) implements CustomPacketPayload {
    public static final Type<EditGirlPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "edit_girl"));
    public static final StreamCodec<ByteBuf, EditGirlPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, EditGirlPayload::entityId,
            ByteBufCodecs.stringUtf8(GirlDesign.MAX_CODE), EditGirlPayload::code,
            EditGirlPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
