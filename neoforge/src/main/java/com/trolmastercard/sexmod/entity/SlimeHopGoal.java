package com.trolmastercard.sexmod.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** The slime girl's way of wandering (1.12.2 {@code SlimeEntity.handleJumpState}): a hop every five seconds. */
public class SlimeHopGoal extends Goal {
    /** 1.12.2: crouches at tick 90 on the ground, jumps at 100. */
    private static final int REST = 90, CROUCH = 10, LANDING = 44, MAX_AIR = 60;
    private static final double LEAP = 0.7;

    private final SlimeGirlEntity slime;
    private int ticks;
    private float yaw;

    public SlimeHopGoal(SlimeGirlEntity slime) {
        this.slime = slime;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    private boolean isFree() {
        return this.slime.getCurrentAction() == Action.NULL && !this.slime.isInScene();
    }

    @Override
    public boolean canUse() {
        if (!this.isFree() || !(this.slime.onGround() || this.slime.isInWater()) || this.slime.getRandom().nextInt(reducedTickDelay(REST)) != 0) {
            return false;
        }
        for (int i = 0; i < 4; i++) {
            this.yaw = this.slime.getRandom().nextFloat() * 360.0F;
            if (this.slime.isInWater() || this.isSafe(Vec3.directionFromRotation(0.0F, this.yaw))) {
                return true;
            }
        }
        return false;
    }

    /** Whether there is dry ground where the hop ends. */
    private boolean isSafe(Vec3 direction) {
        for (double distance : new double[] {2.0, 4.0}) {
            BlockPos pos = BlockPos.containing(this.slime.position().add(direction.scale(distance)));
            int drop = 0;
            while (drop < 4 && this.slime.level().getBlockState(pos.below(drop + 1)).getCollisionShape(this.slime.level(), pos.below(drop + 1)).isEmpty()) {
                if (!this.slime.level().getFluidState(pos.below(drop + 1)).isEmpty()) {
                    return false;
                }
                drop++;
            }
            if (drop == 4) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void start() {
        this.ticks = 0;
        this.slime.getNavigation().stop();
        this.slime.setVariant(SlimeGirlEntity.HOP_START);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return this.isFree() && this.slime.getVariant() != SlimeGirlEntity.HOP_NONE;
    }

    @Override
    public void tick() {
        if (!this.isFree()) {
            return; // goals are only stopped every other tick
        }
        this.slime.setYRot(Mth.approachDegrees(this.slime.getYRot(), this.yaw, 36.0F));
        this.slime.setYBodyRot(this.slime.getYRot());
        this.slime.setYHeadRot(this.slime.getYRot());
        this.ticks++;
        switch (this.slime.getVariant()) {
            case SlimeGirlEntity.HOP_START -> {
                if (this.ticks >= CROUCH) {
                    Vec3 leap = Vec3.directionFromRotation(0.0F, this.yaw).scale(LEAP);
                    this.slime.setDeltaMovement(leap.x, this.slime.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH), leap.z);
                    this.slime.needsSync = true;
                    this.next(SlimeGirlEntity.HOP_AIR);
                }
            }
            case SlimeGirlEntity.HOP_AIR -> {
                if (this.ticks > 2 && this.slime.onGround() || this.ticks > MAX_AIR) {
                    this.next(SlimeGirlEntity.HOP_END);
                }
            }
            default -> {
                if (this.ticks >= LANDING) {
                    this.next(SlimeGirlEntity.HOP_NONE);
                }
            }
        }
    }

    private void next(int state) {
        this.ticks = 0;
        this.slime.setVariant(state);
    }

    @Override
    public void stop() {
        this.slime.setVariant(SlimeGirlEntity.HOP_NONE);
    }
}
