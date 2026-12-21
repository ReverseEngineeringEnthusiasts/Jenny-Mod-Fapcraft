package com.trolmastercard.sexmod.network;

import com.trolmastercard.sexmod.Fapcraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** SERVER -> CLIENT: the horny potion worked, show the form picker. */
public record OpenFormPickerPayload() implements CustomPacketPayload {
    public static final OpenFormPickerPayload INSTANCE = new OpenFormPickerPayload();
    public static final Type<OpenFormPickerPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "open_form_picker"));
    public static final StreamCodec<ByteBuf, OpenFormPickerPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
