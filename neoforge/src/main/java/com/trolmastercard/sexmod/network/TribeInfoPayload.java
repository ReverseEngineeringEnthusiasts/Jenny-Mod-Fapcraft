package com.trolmastercard.sexmod.network;

import com.trolmastercard.sexmod.Fapcraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * SERVER -> CLIENT: what the Dragon Staff shows its holder about their own tribe. {@code color} is
 * -1 for a player without one.
 */
public record TribeInfoPayload(int color, boolean following, List<BlockPos> members, List<BlockPos> beds, List<BlockPos> chests,
                               List<BlockPos> targets) implements CustomPacketPayload {
    public static final TribeInfoPayload NONE = new TribeInfoPayload(-1, false, List.of(), List.of(), List.of(), List.of());
    public static final int MAX_BLOCKS = 1024;
    public static final Type<TribeInfoPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "tribe_info"));

    private static final StreamCodec<ByteBuf, List<BlockPos>> BLOCKS = BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_BLOCKS));
    public static final StreamCodec<ByteBuf, TribeInfoPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TribeInfoPayload::color,
            ByteBufCodecs.BOOL, TribeInfoPayload::following,
            BLOCKS, TribeInfoPayload::members,
            BLOCKS, TribeInfoPayload::beds,
            BLOCKS, TribeInfoPayload::chests,
            BLOCKS, TribeInfoPayload::targets,
            TribeInfoPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
