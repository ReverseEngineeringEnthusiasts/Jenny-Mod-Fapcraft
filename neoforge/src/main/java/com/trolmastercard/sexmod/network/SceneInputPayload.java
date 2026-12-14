package com.trolmastercard.sexmod.network;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.entity.SceneInput;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** CLIENT -> SERVER: scene input from the girl's current partner (sneak, jump, leave). */
public record SceneInputPayload(int entityId, SceneInput input) implements CustomPacketPayload {
    public static final Type<SceneInputPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "scene_input"));

    private static final StreamCodec<ByteBuf, SceneInput> INPUT_CODEC = ByteBufCodecs.idMapper(
            id -> SceneInput.values()[Math.floorMod(id, SceneInput.values().length)], SceneInput::ordinal);

    public static final StreamCodec<ByteBuf, SceneInputPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SceneInputPayload::entityId,
            INPUT_CODEC, SceneInputPayload::input,
            SceneInputPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
