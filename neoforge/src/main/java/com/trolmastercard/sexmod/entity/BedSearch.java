package com.trolmastercard.sexmod.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/**
 * SERVER: finds where a girl sits down at a bed for a bed scene.
 * <p>
 * Port of 1.12.2's {@code GirlBlockScan.findNearestBed} (radius 22, three blocks up and down)
 * combined with the per-girl table of sit poses ({@code EllieEntity.getRandomSitPose}). For every
 * bed block in range, each {@link Pose} is tried: its {@code free} block must be air and its
 * {@code bed} block must be part of a bed. The pose nearest to the girl wins.
 * <p>
 * 1.12.2 took the first bed of its spiral scan, then the nearest pose at that bed; this takes the
 * nearest pose overall, which is what the spiral approximated. Only loaded chunks are read, so a
 * search never loads or generates terrain.
 */
public final class BedSearch {
    public static final int RADIUS = 22;
    public static final int HEIGHT = 3;

    /** Where she stands (her rig's origin) and which way she faces. */
    public record Spot(Vec3 pos, float yaw) {
    }

    /**
     * A sit pose relative to a bed block: {@code sit} is her position offset from the block's
     * corner, {@code free} the block that must be air, {@code bed} the block that must be bed.
     */
    public record Pose(Vec3 sit, BlockPos free, BlockPos bed, float yaw) {
    }

    /** Ellie's poses: at the end of the bed, facing along it (1.12.2 {@code getRandomSitPose}). */
    public static final List<Pose> BED_END = List.of(
            new Pose(new Vec3(0.5, 0.0, -0.18), new BlockPos(0, 0, -1), new BlockPos(0, 0, 1), 0.0F),
            new Pose(new Vec3(0.5, 0.0, 1.18), new BlockPos(0, 0, 1), new BlockPos(0, 0, -1), 180.0F),
            new Pose(new Vec3(-0.18, 0.0, 0.5), new BlockPos(-1, 0, 0), new BlockPos(1, 0, 0), -90.0F),
            new Pose(new Vec3(1.18, 0.0, 0.5), new BlockPos(1, 0, 0), new BlockPos(-1, 0, 0), 90.0F));

    /**
     * Bia's anal poses (1.12.2 {@code BiaEntity.BED_OFFSETS} with {@code findNearestBedVector}):
     * on the edge of any bed block with a free side, facing the bed.
     */
    public static final List<Pose> BED_EDGE = List.of(
            new Pose(new Vec3(0.5, 0.0, -0.5), new BlockPos(0, 0, -1), BlockPos.ZERO, 0.0F),
            new Pose(new Vec3(0.5, 0.0, 1.5), new BlockPos(0, 0, 1), BlockPos.ZERO, 180.0F),
            new Pose(new Vec3(-0.5, 0.0, 0.5), new BlockPos(-1, 0, 0), BlockPos.ZERO, -90.0F),
            new Pose(new Vec3(1.5, 0.0, 0.5), new BlockPos(1, 0, 0), BlockPos.ZERO, 90.0F));

    /**
     * Bia's prone doggy poses (the same offsets with {@code getBedVector}): the bed must go on past
     * the block, so she can lie along it.
     */
    public static final List<Pose> BED_EDGE_ALONG = List.of(
            new Pose(new Vec3(0.5, 0.0, -0.5), new BlockPos(0, 0, -1), new BlockPos(0, 0, 1), 0.0F),
            new Pose(new Vec3(0.5, 0.0, 1.5), new BlockPos(0, 0, 1), new BlockPos(0, 0, -1), 180.0F),
            new Pose(new Vec3(-0.5, 0.0, 0.5), new BlockPos(-1, 0, 0), new BlockPos(1, 0, 0), -90.0F),
            new Pose(new Vec3(1.5, 0.0, 0.5), new BlockPos(1, 0, 0), new BlockPos(-1, 0, 0), 90.0F));

    private BedSearch() {
    }

    public static Optional<Spot> nearest(Level level, Vec3 from, List<Pose> poses) {
        BlockPos center = BlockPos.containing(from);
        Spot best = null;
        double bestDist = Double.MAX_VALUE;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                for (int dy = -HEIGHT; dy <= HEIGHT; dy++) {
                    pos.setWithOffset(center, dx, dy, dz);
                    if (!level.hasChunkAt(pos) || !isBed(level, pos)) {
                        continue;
                    }
                    for (Pose pose : poses) {
                        BlockPos free = pos.offset(pose.free());
                        BlockPos bed = pos.offset(pose.bed());
                        if (!level.hasChunkAt(free) || !level.hasChunkAt(bed)
                                || !level.getBlockState(free).isAir() || !isBed(level, bed)) {
                            continue;
                        }
                        Vec3 sit = Vec3.atLowerCornerOf(pos).add(pose.sit());
                        double dist = sit.distanceToSqr(from);
                        if (dist < bestDist) {
                            bestDist = dist;
                            best = new Spot(sit, pose.yaw());
                        }
                    }
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private static boolean isBed(Level level, BlockPos pos) {
        return level.getBlockState(pos).getBlock() instanceof BedBlock;
    }
}
