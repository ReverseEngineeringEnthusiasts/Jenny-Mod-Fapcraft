package com.trolmastercard.sexmod.world;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.ModConfig;
import com.trolmastercard.sexmod.entity.GoblinEntity;
import com.trolmastercard.sexmod.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * The goblin lair, an 11 x 11 room dug where a cave touches solid rock (1.12.2's
 * {@code ConfigWorldGenHandler.generateChunk}): floor and ceiling must be solid and the edge must have
 * one to four openings, and the room is turned so that its open side faces one of them.
 */
public class GoblinLairFeature extends Feature<NoneFeatureConfiguration> {
    public static final Identifier TEMPLATE = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "goblin");
    /** Room size without the floor layer; the template has it, one block lower. */
    public static final int SIZE = 11, HEIGHT = 6;
    private static final int MAX_OPENINGS = 4;
    /** The throne in the template, whose open side is north. */
    private static final Vec3 SEAT = new Vec3(5.5, 2.0, 9.5);

    public GoblinLairFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    /** The feature is placed at a chunk's corner; the room stays inside the chunk. */
    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        if (!ModConfig.WORLD_GENERATION.get()) {
            return false;
        }
        BlockPos corner = context.origin().offset(3, 0, 3);
        Rotation rotation = findOpening(context.level(), corner);
        return rotation != null && build(context.level(), corner, rotation, context.random());
    }

    private static @Nullable Rotation findOpening(WorldGenLevel level, BlockPos corner) {
        int openings = 0;
        Rotation rotation = null;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y : new int[] {-1, HEIGHT, 0, 1, 2, 3, 4, 5}) { // floor and ceiling first: they rule out most places
            for (int x = 0; x < SIZE; x++) {
                for (int z = 0; z < SIZE; z++) {
                    pos.setWithOffset(corner, x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (!state.getFluidState().isEmpty() || (y == -1 || y == HEIGHT) && !state.isSolidRender()) {
                        return null;
                    }
                    boolean edgeX = x == 0 || x == SIZE - 1, edgeZ = z == 0 || z == SIZE - 1;
                    if (y == 0 && (edgeX || edgeZ) && state.isAir() && level.isEmptyBlock(pos.above())) {
                        if (++openings > MAX_OPENINGS) {
                            return null;
                        }
                        if (rotation == null && edgeX != edgeZ) { // not a corner: the walls would block it
                            rotation = z == 0 ? Rotation.NONE : z == SIZE - 1 ? Rotation.CLOCKWISE_180
                                    : x == 0 ? Rotation.COUNTERCLOCKWISE_90 : Rotation.CLOCKWISE_90;
                        }
                    }
                }
            }
        }
        return rotation;
    }

    /** Builds the room with its queen; {@code corner} is the lowest corner of its inside. */
    public static boolean build(WorldGenLevel level, BlockPos corner, Rotation rotation, RandomSource random) {
        Optional<StructureTemplate> template = level.getLevel().getStructureManager().get(TEMPLATE);
        if (template.isEmpty()) {
            Fapcraft.LOGGER.warn("Missing structure {}", TEMPLATE);
            return false;
        }
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation).setIgnoreEntities(true).setRandom(random);
        BlockPos zero = template.get().getZeroPositionWithTransform(corner.below(), Mirror.NONE, rotation);
        template.get().placeInWorld(level, zero, zero, settings, random, Block.UPDATE_CLIENTS);

        GoblinEntity queen = ModEntities.GOBLIN.get().create(level.getLevel(), EntitySpawnReason.STRUCTURE);
        if (queen == null) {
            return false;
        }
        float yaw = switch (rotation) {
            case NONE -> 180.0F;
            case CLOCKWISE_90 -> -90.0F;
            case CLOCKWISE_180 -> 0.0F;
            case COUNTERCLOCKWISE_90 -> 90.0F;
        };
        Vec3 seat = StructureTemplate.transform(SEAT, Mirror.NONE, rotation, BlockPos.ZERO).add(Vec3.atLowerCornerOf(zero));
        queen.snapTo(seat.x, seat.y, seat.z, yaw, 0.0F);
        queen.setYHeadRot(yaw);
        queen.enthrone(seat, yaw);
        level.addFreshEntityWithPassengers(queen);
        return true;
    }
}
