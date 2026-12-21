package com.trolmastercard.sexmod.world;

import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.registry.ModStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.phys.Vec3;

/** Places the house, fills the gap to the ground below it and puts the girl inside. */
public class GirlHousePiece extends TemplateStructurePiece {
    private final EntityType<?> girl;
    private final Vec3 girlPosition;
    private final boolean onWater;

    public GirlHousePiece(StructureTemplateManager templates, Identifier template, BlockPos corner, EntityType<?> girl, Vec3 girlPosition, boolean onWater) {
        super(ModStructures.GIRL_HOUSE_PIECE.get(), 0, templates, template, template.toString(), settings(), corner);
        this.girl = girl;
        this.girlPosition = girlPosition;
        this.onWater = onWater;
        this.coverFoundation();
    }

    public GirlHousePiece(StructureTemplateManager templates, CompoundTag tag) {
        super(ModStructures.GIRL_HOUSE_PIECE.get(), tag, templates, template -> settings());
        this.girl = tag.read("Girl", BuiltInRegistries.ENTITY_TYPE.byNameCodec()).orElseThrow();
        this.girlPosition = tag.read("GirlPosition", Vec3.CODEC).orElse(Vec3.ZERO);
        this.onWater = tag.getBooleanOr("OnWater", false);
        this.coverFoundation();
    }

    private static StructurePlaceSettings settings() {
        // the girl is spawned below; the templates' own entities are leftovers from building them
        return new StructurePlaceSettings().setIgnoreEntities(true).setKnownShape(true) // see connect
                .addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK)
                .setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING);
    }

    /** One block around the house is filled up too, so the piece also has to run in those chunks. */
    private void coverFoundation() {
        BoundingBox box = this.template.getBoundingBox(this.placeSettings, this.templatePosition);
        this.boundingBox = this.onWater ? box : new BoundingBox(box.minX() - 1, box.minY(), box.minZ() - 1, box.maxX() + 1, box.maxY(), box.maxZ() + 1);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        super.addAdditionalSaveData(context, tag);
        tag.store("Girl", BuiltInRegistries.ENTITY_TYPE.byNameCodec(), this.girl);
        tag.store("GirlPosition", Vec3.CODEC, this.girlPosition);
        tag.putBoolean("OnWater", this.onWater);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox chunkBB, ChunkPos chunkPos, BlockPos reference) {
        super.postProcess(level, structures, generator, random, chunkBB, chunkPos, reference); // resets the bounding box
        this.coverFoundation();
        this.connect(level, chunkBB);
        if (!this.onWater) {
            this.fillBelow(level, chunkBB);
        }
        Vec3 spot = Vec3.atLowerCornerOf(this.templatePosition).add(this.girlPosition);
        if (chunkBB.isInside(BlockPos.containing(spot))
                && this.girl.create(level.getLevel(), EntitySpawnReason.STRUCTURE) instanceof BaseGirlEntity entity) {
            entity.snapTo(spot.x, spot.y, spot.z, random.nextFloat() * 360.0F, 0.0F);
            entity.setYHeadRot(entity.getYRot());
            entity.setYBodyRot(entity.getYRot());
            entity.setHome(BlockPos.containing(spot));
            entity.finalizeSpawn(level, level.getCurrentDifficultyAt(entity.blockPosition()), EntitySpawnReason.STRUCTURE, null);
            level.addFreshEntityWithPassengers(entity);
        }
    }

    /**
     * Joins fences, panes and stairs, whose shapes 1.12.2 templates do not hold. The template code
     * would do this too, but it removes a bed whose other half is in a chunk that comes later.
     */
    private void connect(WorldGenLevel level, BoundingBox chunkBB) {
        BoundingBox box = this.template.getBoundingBox(this.placeSettings, this.templatePosition);
        for (BlockPos pos : BlockPos.betweenClosed(Math.max(box.minX(), chunkBB.minX() - 1), box.minY(), Math.max(box.minZ(), chunkBB.minZ() - 1),
                Math.min(box.maxX(), chunkBB.maxX() + 1), box.maxY(), Math.min(box.maxZ(), chunkBB.maxZ() + 1))) {
            BlockState state = level.getBlockState(pos);
            if (!state.isAir()) {
                BlockState joined = Block.updateFromNeighbourShapes(state, level, pos);
                if (joined != state && joined.is(state.getBlock())) {
                    level.setBlock(pos, joined, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
    }

    /** Earth from the house down to the ground, with grass where it can be seen from above. */
    private void fillBelow(WorldGenLevel level, BoundingBox chunkBB) {
        int top = this.templatePosition.getY() - 1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = Math.max(this.boundingBox.minX(), chunkBB.minX()); x <= Math.min(this.boundingBox.maxX(), chunkBB.maxX()); x++) {
            for (int z = Math.max(this.boundingBox.minZ(), chunkBB.minZ()); z <= Math.min(this.boundingBox.maxZ(), chunkBB.maxZ()); z++) {
                boolean edge = x == this.boundingBox.minX() || x == this.boundingBox.maxX() || z == this.boundingBox.minZ() || z == this.boundingBox.maxZ();
                for (int y = top; y > level.getMinY() && canFill(level.getBlockState(pos.set(x, y, z))); y--) {
                    boolean grass = edge && y == top && level.isEmptyBlock(pos.above());
                    level.setBlock(pos.set(x, y, z), (grass ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    private static boolean canFill(BlockState state) {
        return state.isAir() || state.canBeReplaced();
    }

    @Override
    protected void handleDataMarker(String marker, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox chunkBB) {
    }
}
