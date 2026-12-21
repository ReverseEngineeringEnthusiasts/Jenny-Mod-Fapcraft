package com.trolmastercard.sexmod.entity;

import com.trolmastercard.sexmod.item.DragonStaffItem;
import com.trolmastercard.sexmod.tribe.Tribe;
import com.trolmastercard.sexmod.tribe.TribeTask;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.EnumSet;

/**
 * What a kobold does, first match wins: fight the tribe's enemies, follow her master, rest at night,
 * come to a player with a Dragon Staff (wild), work, put things away, travel (wild) or stroll.
 */
final class KoboldGoal extends Goal {
    /** 1.12.2 walked at 0.35, which took them a minute to cross 50 blocks. */
    private static final double WALK = 0.5, RUN = 0.7;
    private static final double LURE_RANGE = 10.0, TELEPORT = 15.0, WILD_TELEPORT = 24.0;
    private static final int STUCK = 100, BAG_MESSAGE = 300;

    private final KoboldEntity kobold;
    private Vec3 lastSpot = Vec3.ZERO;
    private int stuckTicks, workPause, chestPause, bagMessage, lureVoice;
    private @Nullable BlockPos target;

    KoboldGoal(KoboldEntity kobold) {
        this.kobold = kobold;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return this.kobold.getTribe() != null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        Tribe tribe = this.kobold.getTribe();
        if (tribe == null || !(this.kobold.level() instanceof ServerLevel level)) {
            return;
        }
        this.workPause--;
        this.chestPause--;
        this.bagMessage--;
        this.lureVoice--;
        Action action = this.kobold.getCurrentAction();
        if (action == Action.ATTACK) {
            this.kobold.getNavigation().stop();
            return;
        }
        LivingEntity enemy = tribe.nearestEnemy(this.kobold);
        Player master = tribe.isFollowing() ? this.kobold.getMasterPlayer() : null;
        if (enemy != null || master != null) {
            this.kobold.stopWorking();
            this.kobold.getUp();
            if (enemy != null) {
                this.fight(enemy);
            } else {
                this.follow(level, master, 3.0, TELEPORT);
            }
            return;
        }
        if (action == Action.MINE) {
            this.kobold.getNavigation().stop();
            this.workPause = 3; // a short stop, so that clients see the next swing as a new one
            if (this.target != null) {
                this.kobold.getLookControl().setLookAt(this.target.getCenter());
            }
            return;
        }
        if (tribe.isResting()) {
            this.kobold.stopWorking();
            this.rest(level, tribe);
            return;
        }
        this.kobold.getUp();
        if (tribe.master() == null && this.lured(level)) {
            return;
        }
        TribeTask task = tribe.taskOf(this.kobold);
        if (task != null) {
            this.work(level, tribe, task);
            return;
        }
        this.kobold.stopWorking();
        if (tribe.master() != null) {
            if (!this.storeThings(level, tribe)) {
                this.stroll();
            }
        } else {
            this.travel(level, tribe);
        }
    }

    // ------------------------------------------------------------------ moving

    /** Walks towards {@code spot}; true once she is stuck on the way. */
    private boolean walk(Vec3 spot, double speed) {
        if (this.kobold.tickCount % 10 == 0 || this.kobold.getNavigation().isDone()) {
            this.kobold.getNavigation().moveTo(spot.x, spot.y, spot.z, speed);
        }
        this.stuckTicks = this.kobold.position().distanceToSqr(this.lastSpot) < 0.25 ? this.stuckTicks + 1 : 0;
        if (this.stuckTicks == 0) {
            this.lastSpot = this.kobold.position();
        }
        return this.stuckTicks > STUCK;
    }

    private void halt() {
        this.kobold.getNavigation().stop();
        this.stuckTicks = 0;
    }

    private void teleport(ServerLevel level, Vec3 spot) {
        this.stuckTicks = 0;
        this.kobold.getNavigation().stop();
        this.kobold.portalParticles(level);
        this.kobold.teleportTo(spot.x, spot.y, spot.z);
        this.kobold.fallDistance = 0.0;
        this.kobold.portalParticles(level);
    }

    private void teleportNear(ServerLevel level, LivingEntity entity) {
        for (int i = 0; i < 10; i++) {
            BlockPos pos = entity.blockPosition().offset(this.kobold.getRandom().nextInt(5) - 2, this.kobold.getRandom().nextInt(3) - 1,
                    this.kobold.getRandom().nextInt(5) - 2);
            Vec3 spot = Vec3.atBottomCenterOf(pos);
            if (level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)
                    && level.noCollision(this.kobold, this.kobold.getBoundingBox().move(spot.subtract(this.kobold.position())))) {
                this.teleport(level, spot);
                return;
            }
        }
    }

    private void follow(ServerLevel level, LivingEntity leader, double distance, double teleport) {
        double away = this.kobold.distanceTo(leader);
        this.kobold.getLookControl().setLookAt(leader);
        if (away > teleport) {
            this.teleportNear(level, leader);
        } else if (away > distance) {
            this.walk(leader.position(), away > 8.0 || leader.isSprinting() ? RUN : WALK);
        } else {
            this.halt();
        }
    }

    private void stroll() {
        if (this.kobold.getNavigation().isDone() && this.kobold.getRandom().nextInt(120) == 0) {
            Vec3 spot = DefaultRandomPos.getPos(this.kobold, 8, 4);
            if (spot != null) {
                this.kobold.getNavigation().moveTo(spot.x, spot.y, spot.z, WALK);
            }
        }
    }

    // ------------------------------------------------------------------ fighting

    private void fight(LivingEntity enemy) {
        this.kobold.getLookControl().setLookAt(enemy);
        if (this.kobold.distanceTo(enemy) <= KoboldEntity.ATTACK_RANGE) {
            this.halt();
            this.kobold.attack(enemy);
        } else {
            this.walk(enemy.position(), RUN);
        }
    }

    // ------------------------------------------------------------------ resting

    private void rest(ServerLevel level, Tribe tribe) {
        BlockPos bed = this.kobold.getBedFoot();
        if (bed != null && !tribe.beds().contains(bed)) {
            this.kobold.getUp();
            bed = null;
        }
        if (this.kobold.getCurrentAction() == Action.SLEEP && bed != null) {
            this.lieIn(level, bed);
            return;
        }
        if (tribe.master() == null) {
            this.sitAround(tribe.camp());
            return;
        }
        if (bed == null && this.kobold.tickCount % 20 == 0) {
            bed = tribe.freeBed(level, this.kobold);
            this.kobold.setBedFoot(bed);
        }
        if (bed == null) {
            this.sitAround(null);
            return;
        }
        if (this.kobold.getCurrentAction() == Action.SIT) {
            this.kobold.setCurrentAction(Action.NULL);
        }
        Vec3 spot = Vec3.atBottomCenterOf(bed);
        boolean stuck = this.walk(spot, WALK);
        if (this.kobold.position().distanceToSqr(spot) < 3.0 || stuck) {
            this.halt();
            this.lieIn(level, bed);
            this.kobold.setCurrentAction(Action.SLEEP);
        }
    }

    /** On her back in the middle of the bed, head on the pillow. */
    private void lieIn(ServerLevel level, BlockPos bed) {
        BlockState state = level.getBlockState(bed);
        if (!(state.getBlock() instanceof BedBlock)) {
            return;
        }
        this.kobold.getNavigation().stop();
        this.kobold.setDeltaMovement(Vec3.ZERO);
        Vec3 spot = Vec3.atBottomCenterOf(bed).add(state.getValue(BedBlock.FACING).getUnitVec3().scale(0.5)).add(0.0, 0.5625, 0.0);
        if (this.kobold.position().distanceToSqr(spot) > 1.0E-3) {
            this.kobold.setPos(spot);
        }
        this.face(state.getValue(BedBlock.FACING).getOpposite().toYRot());
    }

    private void face(float yaw) {
        this.kobold.setYRot(yaw);
        this.kobold.setYBodyRot(yaw);
        this.kobold.setYHeadRot(yaw);
    }

    private void sitAround(@Nullable BlockPos fire) {
        if (this.kobold.getCurrentAction() == Action.SIT) {
            this.kobold.getNavigation().stop();
            return;
        }
        if (fire != null) {
            Vec3 center = fire.getCenter();
            if (this.kobold.position().distanceToSqr(center) > 2.2 * 2.2 && !this.walk(center, WALK)) {
                return;
            }
            Vec3 to = center.subtract(this.kobold.position());
            if (to.horizontalDistanceSqr() < 1.2 * 1.2) { // not in the flames
                this.kobold.getMoveControl().setWantedPosition(this.kobold.getX() - to.x * 2.0 - 0.1, this.kobold.getY(), this.kobold.getZ() - to.z * 2.0, WALK);
                return;
            }
            this.face((float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90.0F);
        }
        if (this.kobold.onGround()) {
            this.halt();
            this.kobold.setCurrentAction(Action.SIT);
        }
    }

    // ------------------------------------------------------------------ wild

    /** 1.12.2: a wild kobold comes to have a look at a Dragon Staff. */
    private boolean lured(ServerLevel level) {
        Player holder = level.getNearestPlayer(this.kobold.getX(), this.kobold.getY(), this.kobold.getZ(), LURE_RANGE,
                entity -> entity instanceof Player player && !player.isSpectator() && DragonStaffItem.isHeldBy(player));
        if (holder == null) {
            return false;
        }
        if (this.lureVoice < 0) {
            this.lureVoice = 200 + this.kobold.getRandom().nextInt(200);
            this.kobold.voice("interested");
        }
        this.kobold.getLookControl().setLookAt(holder);
        if (this.kobold.distanceTo(holder) > 2.5) {
            this.walk(holder.position(), WALK);
        } else {
            this.halt();
        }
        return true;
    }

    private void travel(ServerLevel level, Tribe tribe) {
        KoboldEntity leader = tribe.leader(level);
        if (leader == null) {
            this.stroll();
        } else if (leader != this.kobold) {
            if (this.kobold.distanceTo(leader) > 6.0) {
                this.follow(level, leader, 4.0, WILD_TELEPORT);
            } else {
                this.stroll();
            }
        } else if (tribe.destination() == null) {
            this.stroll();
        } else if (this.walk(Vec3.atBottomCenterOf(tribe.destination()), WALK)) {
            this.halt();
            tribe.giveUpDestination();
        }
    }

    // ------------------------------------------------------------------ work

    private void work(ServerLevel level, Tribe tribe, TribeTask task) {
        if (!this.kobold.hasRoom()) {
            tribe.release(this.kobold);
            this.kobold.stopWorking();
            return;
        }
        if (this.workPause > 0) {
            return;
        }
        if (this.target == null || this.kobold.tickCount % 10 == 0) {
            this.target = task.next(level, this.kobold);
        }
        BlockPos block = this.target;
        if (block == null) {
            this.kobold.getNavigation().stop();
            return;
        }
        Vec3 stand = task.standFor(level, this.kobold, block).map(Vec3::atBottomCenterOf).orElse(null);
        if (stand == null) {
            tribe.cancel(level, task);
            tribe.tellMaster(level, Component.translatable("message.sexmod.tribe_no_foot"));
            return;
        }
        Vec3 way = stand.subtract(this.kobold.position());
        if (way.horizontalDistanceSqr() < 1.0 && Math.abs(way.y) < 1.5) {
            this.halt();
            if (!block.equals(task.next(level, this.kobold))) {
                this.target = null; // gone since she last looked
                return;
            }
            Vec3 to = block.getCenter().subtract(this.kobold.position());
            if (to.horizontalDistanceSqr() > 0.01) {
                this.face((float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90.0F);
            }
            this.kobold.work(task, block);
        } else if (this.walk(stand, WALK)) {
            if (tribe.master() != null) {
                this.teleport(level, stand);
            } else {
                this.halt();
                tribe.cancel(level, task);
            }
        }
    }

    /** Takes what she carries to the nearest chest of the tribe with room; false if there is nothing to do. */
    private boolean storeThings(ServerLevel level, Tribe tribe) {
        if (this.kobold.getBag().isEmpty()) {
            return false;
        }
        BlockPos chest = this.chestPause > 0 ? null : tribe.chests().stream().filter(level::isLoaded)
                .min(Comparator.comparingDouble(pos -> pos.distToCenterSqr(this.kobold.position()))).orElse(null);
        if (chest == null) {
            if (!this.kobold.hasRoom() && !tribe.tasks().isEmpty() && this.bagMessage <= 0) {
                this.bagMessage = BAG_MESSAGE;
                tribe.tellMaster(level, Component.translatable("message.sexmod.kobold_bag_full", this.kobold.getDisplayName()));
            }
            return false;
        }
        boolean stuck = this.walk(Vec3.atBottomCenterOf(chest), WALK);
        if (this.kobold.position().distanceToSqr(chest.getCenter()) > 2.5 * 2.5 && !stuck) {
            return true;
        }
        this.halt();
        this.chestPause = 200;
        Container container = HopperBlockEntity.getContainerAt(level, chest);
        if (container != null) {
            for (int slot = 0; slot < this.kobold.getBag().getContainerSize(); slot++) {
                ItemStack stack = this.kobold.getBag().getItem(slot);
                if (!stack.isEmpty()) {
                    this.kobold.getBag().setItem(slot, HopperBlockEntity.addItem(null, container, stack, null));
                }
            }
        }
        if (this.kobold.getBag().isEmpty()) {
            this.chestPause = 0;
        }
        return true;
    }
}
