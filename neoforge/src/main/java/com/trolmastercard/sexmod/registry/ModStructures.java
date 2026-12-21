package com.trolmastercard.sexmod.registry;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.world.GirlHousePiece;
import com.trolmastercard.sexmod.world.GirlHouseStructure;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The girl houses; the structures themselves are data ({@code data/sexmod/worldgen/structure}). */
public final class ModStructures {
    public static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, Fapcraft.MOD_ID);
    public static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, Fapcraft.MOD_ID);

    public static final DeferredHolder<StructureType<?>, StructureType<GirlHouseStructure>> GIRL_HOUSE =
            TYPES.register("girl_house", () -> () -> GirlHouseStructure.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> GIRL_HOUSE_PIECE =
            PIECES.register("girl_house", () -> (StructurePieceType.StructureTemplateType) GirlHousePiece::new);

    private ModStructures() {
    }
}
