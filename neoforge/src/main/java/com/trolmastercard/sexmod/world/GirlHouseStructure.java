package com.trolmastercard.sexmod.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trolmastercard.sexmod.ModConfig;
import com.trolmastercard.sexmod.registry.ModStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/**
 * The house a girl lives in (1.12.2's {@code ConfigWorldGenHandler.BiomeRule}): a template on fairly
 * even ground, or on the water for Luna, with the girl inside. Which biomes and how far apart is in
 * {@code data/sexmod/worldgen/structure} and {@code structure_set}.
 */
public class GirlHouseStructure extends Structure {
    public static final MapCodec<GirlHouseStructure> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            settingsCodec(instance),
            Identifier.CODEC.fieldOf("template").forGetter(s -> s.template),
            BuiltInRegistries.ENTITY_TYPE.byNameCodec().fieldOf("girl").forGetter(s -> s.girl),
            Vec3.CODEC.fieldOf("girl_position").forGetter(s -> s.girlPosition),
            Codec.intRange(0, 32).fieldOf("max_height_difference").forGetter(s -> s.maxHeightDifference),
            Codec.BOOL.optionalFieldOf("on_water", false).forGetter(s -> s.onWater)
    ).apply(instance, GirlHouseStructure::new));
    /** Blocks between two height samples; the noise the heights come from is no finer. */
    private static final int SAMPLE_STEP = 4;

    private final Identifier template;
    private final EntityType<?> girl;
    /** Relative to the template's corner. */
    private final Vec3 girlPosition;
    private final int maxHeightDifference;
    private final boolean onWater;

    public GirlHouseStructure(StructureSettings settings, Identifier template, EntityType<?> girl, Vec3 girlPosition, int maxHeightDifference, boolean onWater) {
        super(settings);
        this.template = template;
        this.girl = girl;
        this.girlPosition = girlPosition;
        this.maxHeightDifference = maxHeightDifference;
        this.onWater = onWater;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        if (!ModConfig.WORLD_GENERATION.get() || context.chunkGenerator() instanceof FlatLevelSource) { // 1.12.2: nothing in flat worlds
            return Optional.empty();
        }
        int centerX = context.chunkPos().getMiddleBlockX(), centerZ = context.chunkPos().getMiddleBlockZ();
        // much cheaper than the heights; the caller checks the biome again at the real height
        if (!context.validBiome().test(context.biomeSource().getNoiseBiome(QuartPos.fromBlock(centerX),
                QuartPos.fromBlock(context.chunkGenerator().getSeaLevel()), QuartPos.fromBlock(centerZ), context.randomState().sampler()))) {
            return Optional.empty();
        }
        int centerY = this.surface(context, centerX, centerZ);
        Vec3i size = context.structureTemplateManager().getOrCreate(this.template).getSize();
        int startX = centerX - size.getX() / 2, startZ = centerZ - size.getZ() / 2;
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        for (int dx = 0; dx < size.getX() + SAMPLE_STEP - 1; dx += SAMPLE_STEP) {
            for (int dz = 0; dz < size.getZ() + SAMPLE_STEP - 1; dz += SAMPLE_STEP) {
                int x = startX + Math.min(dx, size.getX() - 1), z = startZ + Math.min(dz, size.getZ() - 1);
                int surface = this.surface(context, x, z);
                boolean water = surface > context.chunkGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
                min = Math.min(min, surface);
                max = Math.max(max, surface);
                if (water != this.onWater || max - min > this.maxHeightDifference) {
                    return Optional.empty();
                }
            }
        }
        BlockPos corner = new BlockPos(startX, max, startZ); // the template's lowest layer is the ground itself
        return Optional.of(new GenerationStub(new BlockPos(centerX, centerY, centerZ), builder -> builder.addPiece(
                new GirlHousePiece(context.structureTemplateManager(), this.template, corner, this.girl, this.girlPosition, this.onWater))));
    }

    private int surface(GenerationContext context, int x, int z) {
        return context.chunkGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
    }

    @Override
    public StructureType<?> type() {
        return ModStructures.GIRL_HOUSE.get();
    }
}
