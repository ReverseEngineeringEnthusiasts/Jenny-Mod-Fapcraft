package com.trolmastercard.sexmod.form;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * What a transformed player looks like: a synced, saved attachment on the player. 1.12.2 glued a
 * second entity to them instead. {@code changing} is true while they dress or undress.
 */
public record PlayerForm(FormType type, boolean dressed, boolean changing, int look) {
    public static final MapCodec<PlayerForm> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            FormType.CODEC.fieldOf("type").forGetter(PlayerForm::type),
            Codec.BOOL.optionalFieldOf("dressed", true).forGetter(PlayerForm::dressed),
            Codec.INT.optionalFieldOf("look", 0).forGetter(PlayerForm::look)
    ).apply(instance, (type, dressed, look) -> new PlayerForm(type, dressed, false, look)));

    public static final StreamCodec<ByteBuf, PlayerForm> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.idMapper(id -> FormType.values()[Math.floorMod(id, FormType.values().length)], FormType::ordinal), PlayerForm::type,
            ByteBufCodecs.BOOL, PlayerForm::dressed,
            ByteBufCodecs.BOOL, PlayerForm::changing,
            ByteBufCodecs.INT, PlayerForm::look,
            PlayerForm::new);

    public PlayerForm withDressed(boolean dressed) {
        return new PlayerForm(this.type, dressed || !this.type.undresses(), this.changing, this.look);
    }

    public PlayerForm withChanging(boolean changing) {
        return new PlayerForm(this.type, this.dressed, changing, this.look);
    }

    public PlayerForm withLook(int look) {
        return new PlayerForm(this.type, this.dressed, this.changing, look);
    }
}
