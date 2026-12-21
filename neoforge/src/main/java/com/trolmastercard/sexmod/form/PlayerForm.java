package com.trolmastercard.sexmod.form;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trolmastercard.sexmod.custom.GirlDesign;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * What a transformed player looks like: a synced, saved attachment on the player. 1.12.2 glued a
 * second entity to them instead. {@code changing} is true while they dress or undress;
 * {@code look} and {@code parts} are what the girl wand edits.
 */
public record PlayerForm(FormType type, boolean dressed, boolean changing, int look, List<Identifier> parts) {
    public static final MapCodec<PlayerForm> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            FormType.CODEC.fieldOf("type").forGetter(PlayerForm::type),
            Codec.BOOL.optionalFieldOf("dressed", true).forGetter(PlayerForm::dressed),
            Codec.INT.optionalFieldOf("look", 0).forGetter(PlayerForm::look),
            Identifier.CODEC.listOf(0, GirlDesign.MAX_PARTS).optionalFieldOf("parts", List.of()).forGetter(PlayerForm::parts)
    ).apply(instance, (type, dressed, look, parts) -> new PlayerForm(type, dressed, false, look, parts)));

    public static final StreamCodec<ByteBuf, PlayerForm> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.idMapper(id -> FormType.values()[Math.floorMod(id, FormType.values().length)], FormType::ordinal), PlayerForm::type,
            ByteBufCodecs.BOOL, PlayerForm::dressed,
            ByteBufCodecs.BOOL, PlayerForm::changing,
            ByteBufCodecs.INT, PlayerForm::look,
            Identifier.STREAM_CODEC.apply(ByteBufCodecs.list(GirlDesign.MAX_PARTS)), PlayerForm::parts,
            PlayerForm::new);

    public PlayerForm withDressed(boolean dressed) {
        return new PlayerForm(this.type, dressed || !this.type.undresses(), this.changing, this.look, this.parts);
    }

    public PlayerForm withChanging(boolean changing) {
        return new PlayerForm(this.type, this.dressed, changing, this.look, this.parts);
    }

    public GirlDesign design() {
        return new GirlDesign(this.look, this.parts);
    }

    public PlayerForm withDesign(GirlDesign design) {
        return new PlayerForm(this.type, this.dressed, this.changing, this.type.validLook(design.look()), this.type.hasLook() ? List.of() : design.parts());
    }
}
