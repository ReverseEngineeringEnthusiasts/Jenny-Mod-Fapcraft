package com.trolmastercard.sexmod.network;

import com.trolmastercard.sexmod.Fapcraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * CLIENT -> SERVER: the form picked ("" for the player's own body). It only counts once per potion
 * ({@link com.trolmastercard.sexmod.form.PlayerForms#pick}); 1.12.2 let any client change at will.
 */
public record PickFormPayload(String form) implements CustomPacketPayload {
    public static final Type<PickFormPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "pick_form"));
    public static final StreamCodec<ByteBuf, PickFormPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.stringUtf8(16), PickFormPayload::form, PickFormPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
