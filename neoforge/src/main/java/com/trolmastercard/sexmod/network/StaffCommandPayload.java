package com.trolmastercard.sexmod.network;

import com.trolmastercard.sexmod.Fapcraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * CLIENT -> SERVER: "I picked {@code command} on the Dragon Staff's wheel." The server checks the
 * staff and the tribe and finds the block the player looks at by itself; 1.12.2 sent block lists.
 */
public record StaffCommandPayload(String command) implements CustomPacketPayload {
    public static final Type<StaffCommandPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "staff_command"));

    public static final StreamCodec<ByteBuf, StaffCommandPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.stringUtf8(16), StaffCommandPayload::command, StaffCommandPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
