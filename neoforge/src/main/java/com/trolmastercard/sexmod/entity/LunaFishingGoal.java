package com.trolmastercard.sexmod.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;

/**
 * Luna goes fishing (1.12.2 {@code LunaEntity.handleFishingIdle}): after a minute on her own she
 * walks to water, casts three times and leaves it for another minute. 1.12.2 fished in a few biomes
 * only; here any water two blocks deep will do.
 */
public class LunaFishingGoal extends Goal {
    /** 1.12.2: ticks on her own before she goes, and catches in a row. */
    public static final int IDLE_TICKS = 1200, CASTS = 3;
    private static final int MIN_DISTANCE = 3, MAX_DISTANCE = 7, SEARCH_RANGE = 24, SEARCH_TRIES = 60, WALK_TIMEOUT = 400;

    private final LunaEntity luna;
    private int nextTry = -1;
    private int casts;
    private int walked;
    private boolean finished;
    private @Nullable BlockPos goal;
    private @Nullable BlockPos water;

    public LunaFishingGoal(LunaEntity luna) {
        this.luna = luna;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private boolean isAlone() {
        return this.luna.getMaster() == null && !this.luna.isInScene() && !this.luna.getRod().isEmpty()
                && (this.luna.getCurrentAction() == Action.NULL || this.luna.isFishing());
    }

    /** She goes at the next opportunity instead of waiting. */
    public void hurry() {
        this.nextTry = this.luna.tickCount;
    }

    @Override
    public boolean canUse() {
        if (this.nextTry < 0 || !this.isAlone()) {
            this.nextTry = this.luna.tickCount + IDLE_TICKS;
            return false;
        }
        if (this.luna.tickCount < this.nextTry || !this.luna.onGround() || this.luna.isInWater()) {
            return false;
        }
        this.water = this.castable();
        this.goal = this.water != null ? null : this.findWater();
        if (this.water == null && this.goal == null) {
            this.nextTry = this.luna.tickCount + IDLE_TICKS / 4;
            return false;
        }
        return true;
    }

    @Override
    public void start() {
        this.casts = 0;
        this.walked = 0;
        this.finished = false;
    }

    @Override
    public boolean canContinueToUse() {
        return !this.finished && this.isAlone();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (!this.isAlone()) {
            return; // goals are only stopped every other tick
        }
        if (this.water == null) {
            this.walk();
            return;
        }
        this.luna.getNavigation().stop();
        this.luna.faceTowards(Vec3.atCenterOf(this.water));
        if (this.luna.isFishing()) {
            return;
        }
        if (this.casts++ < CASTS && isWater(this.luna.level(), this.water)) {
            this.luna.startFishing(this.water);
        } else {
            this.finished = true;
        }
    }

    private void walk() {
        if (this.walked % 20 == 0) {
            this.luna.getNavigation().moveTo(this.goal.getX() + 0.5, this.goal.getY() + 1.0, this.goal.getZ() + 0.5, 0.6);
        }
        if (++this.walked % 10 == 0 && this.luna.onGround() && !this.luna.isInWater()) {
            this.water = this.castable();
        }
        this.finished = this.walked > WALK_TIMEOUT;
    }

    @Override
    public void stop() {
        this.luna.getNavigation().stop();
        if (this.luna.isFishing()) {
            this.luna.setCurrentAction(Action.NULL);
        }
        this.water = null;
        this.nextTry = this.luna.tickCount + IDLE_TICKS;
    }

    // ------------------------------------------------------------------ water

    static boolean isWater(Level level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER) && level.getFluidState(pos).isSource();
    }

    private static int depth(Level level, BlockPos surface) {
        int depth = 0;
        while (depth < 6 && isWater(level, surface.below(depth))) {
            depth++;
        }
        return depth;
    }

    /** The deepest water surface she can reach from where she stands. */
    private @Nullable BlockPos castable() {
        Level level = this.luna.level();
        BlockPos feet = this.luna.blockPosition();
        BlockPos best = null;
        int bestDepth = 1;
        for (BlockPos pos : BlockPos.withinManhattan(feet.below(2), MAX_DISTANCE, 2, MAX_DISTANCE)) {
            double distance = Math.sqrt(pos.distToCenterSqr(this.luna.getX(), pos.getY() + 0.5, this.luna.getZ()));
            if (distance < MIN_DISTANCE || distance > MAX_DISTANCE || !isWater(level, pos) || !level.getBlockState(pos.above()).isAir()) {
                continue;
            }
            int depth = depth(level, pos);
            if (depth > bestDepth && level.clip(new ClipContext(this.luna.getEyePosition(), Vec3.atCenterOf(pos).add(0.0, 0.5, 0.0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this.luna)).getType() == HitResult.Type.MISS) {
                best = pos.immutable();
                bestDepth = depth;
            }
        }
        return best;
    }

    private @Nullable BlockPos findWater() {
        Level level = this.luna.level();
        BlockPos best = null;
        for (int i = 0; i < SEARCH_TRIES; i++) {
            int x = this.luna.blockPosition().getX() + this.luna.getRandom().nextIntBetweenInclusive(-SEARCH_RANGE, SEARCH_RANGE);
            int z = this.luna.blockPosition().getZ() + this.luna.getRandom().nextIntBetweenInclusive(-SEARCH_RANGE, SEARCH_RANGE);
            if (!level.hasChunk(x >> 4, z >> 4)) {
                continue;
            }
            BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z);
            if (Math.abs(pos.getY() - this.luna.getY()) < 10 && depth(level, pos) >= 2
                    && (best == null || pos.distSqr(this.luna.blockPosition()) < best.distSqr(this.luna.blockPosition()))) {
                best = pos;
            }
        }
        return best;
    }
}
