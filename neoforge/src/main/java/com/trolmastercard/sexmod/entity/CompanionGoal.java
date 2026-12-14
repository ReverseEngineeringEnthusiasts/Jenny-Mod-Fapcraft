package com.trolmastercard.sexmod.entity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;

/**
 * A girl's companion behaviour while her master is near (1.12.2's {@code GirlFollowGoal}).
 * Each tick it picks one state, in this order:
 * <ol>
 *   <li>{@code DOWNED}: she lies still until healed;</li>
 *   <li>{@code RIDE}: the master rides something; she gets on too, or sits behind them;</li>
 *   <li>{@code ATTACK}: her current target, whoever hurt her, what the master hit in the last
 *       7 s, whoever hurt the master, or the nearest monster within 5 blocks (not creepers):
 *       melee with her weapon, or bow shots from more than 6 blocks away;</li>
 *   <li>{@code FOLLOW}: more than 5 blocks from the master; teleports next to them from beyond
 *       her follow range;</li>
 *   <li>{@code IDLE}: wanders around the master now and then.</li>
 * </ol>
 * Runs on the server only, never during a scene.
 */
public class CompanionGoal extends Goal {
    enum State { IDLE, FOLLOW, ATTACK, RIDE, DOWNED }

    private final BaseGirlEntity girl;
    private @Nullable Player master;
    private @Nullable LivingEntity target;
    private State state = State.IDLE;
    private int targetCooldown;
    private int attackTimer;
    private int bowTimer;
    private int wanderTimer;
    private int followCheck;

    public CompanionGoal(BaseGirlEntity girl) {
        this.girl = girl;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        return this.girl.isCompanionFree() && this.girl.getMasterPlayer() != null;
    }

    @Override
    public boolean canContinueToUse() {
        return this.canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        this.master = this.girl.getMasterPlayer();
        this.state = State.IDLE;
    }

    @Override
    public void stop() {
        this.girl.getNavigation().stop();
        this.girl.setAttackMode(0);
        if (this.state == State.RIDE) {
            this.leaveMount();
        }
        Action action = this.girl.getCurrentAction();
        if (action == Action.BOW || action == Action.SIT || action == Action.RIDE) {
            this.girl.setCurrentAction(Action.NULL);
        }
        this.master = null;
        this.target = null;
    }

    @Override
    public void tick() {
        Player master = this.master = this.girl.getMasterPlayer();
        if (master == null) {
            return;
        }
        State next = this.pickState(master);
        if (this.state == State.ATTACK && next != State.ATTACK && this.girl.getCurrentAction() == Action.BOW) {
            this.girl.setCurrentAction(Action.NULL);
        }
        if (this.state == State.RIDE && next != State.RIDE) {
            this.leaveMount();
        }
        this.state = next;
        switch (next) {
            case DOWNED -> this.girl.getNavigation().stop();
            case RIDE -> this.ride(master);
            case ATTACK -> this.attack(master);
            case FOLLOW -> this.follow(master);
            case IDLE -> this.idle(master);
        }
    }

    // ------------------------------------------------------------------ choosing

    private State pickState(Player master) {
        this.targetCooldown--;
        if (this.girl.isDowned()) {
            return State.DOWNED;
        }
        if (master.isPassenger() && this.girl.fightsAndRides()) {
            return State.RIDE;
        }
        if (this.canFight(this.target, master)) {
            return State.ATTACK;
        }
        if (this.canFight(this.girl.getLastHurtByMob(), master)) {
            this.target = this.girl.getLastHurtByMob();
            return State.ATTACK;
        }
        LivingEntity masterHit = master.getLastHurtMob();
        if (master.tickCount - master.getLastHurtMobTimestamp() < 140 && this.canFight(masterHit, master)) {
            this.target = masterHit;
            return State.ATTACK;
        }
        if (this.state != State.FOLLOW) {
            if (this.canFight(master.getLastHurtByMob(), master)) {
                this.target = master.getLastHurtByMob();
                return State.ATTACK;
            }
            LivingEntity nearest = null;
            double nearestDist = Double.MAX_VALUE;
            for (Monster monster : this.girl.level().getEntitiesOfClass(Monster.class, this.girl.getBoundingBox().inflate(5.0, 2.0, 5.0))) {
                double dist = monster.distanceToSqr(this.girl);
                if (!(monster instanceof Creeper) && dist < nearestDist && this.canFight(monster, master)) {
                    nearest = monster;
                    nearestDist = dist;
                }
            }
            if (nearest != null) {
                this.target = nearest;
                return State.ATTACK;
            }
        }

        boolean tooFar = this.girl.distanceTo(master) > 5.0F;
        if (!tooFar && this.state == State.FOLLOW) {
            // keep following a little longer so she does not stop right at the edge
            if (++this.followCheck > 60) {
                this.followCheck = 0;
            } else {
                tooFar = true;
            }
        }
        if (tooFar && this.state == State.ATTACK) {
            this.targetCooldown = 60; // drop the fight to catch up with the master
        }
        return tooFar ? State.FOLLOW : State.IDLE;
    }

    private boolean canFight(@Nullable LivingEntity target, Player master) {
        return target != null
                && this.girl.fightsAndRides()
                && this.targetCooldown <= 0
                && target.isAlive()
                && target != this.girl
                && target != master
                && !(target instanceof BaseGirlEntity)
                && target.level() == this.girl.level()
                && this.girl.distanceTo(master) < 15.0F
                && this.girl.distanceTo(target) < 20.0F;
    }

    // ------------------------------------------------------------------ states

    private void attack(Player master) {
        LivingEntity target = this.target;
        if (target == null) {
            return;
        }
        this.girl.getLookControl().setLookAt(target, 30.0F, 30.0F);
        double dist = this.girl.distanceTo(target);
        if (dist < 1.9 && --this.attackTimer <= 0) {
            this.girl.getNavigation().stop();
            this.swing(target);
            return;
        }
        ItemStack bow = this.girl.getItemBySlot(GirlEquipment.BOW.slot);
        if (bow.getItem() instanceof BowItem && dist > 6.0 && this.girl.getSensing().hasLineOfSight(target) && ++this.bowTimer > 0) {
            this.girl.getNavigation().stop();
            this.girl.setAttackMode(2);
            if (this.girl.getCurrentAction() != Action.BOW) {
                this.girl.setCurrentAction(Action.BOW);
            }
            if (this.bowTimer >= 32) {
                this.bowTimer = -20;
                this.shoot(target, bow);
                this.girl.setCurrentAction(Action.NULL);
            }
            return;
        }
        if (this.girl.getCurrentAction() == Action.BOW) {
            this.girl.setCurrentAction(Action.NULL);
        }
        this.girl.setAttackMode(1);
        this.girl.getNavigation().moveTo(target, dist < 2.0 ? 0.83 : 1.17);
    }

    /** Melee hit: vanilla mob damage, so weapon damage, enchantments and knockback all apply. */
    private void swing(LivingEntity target) {
        this.girl.setAttackMode(1);
        this.girl.startAttackAnimation();
        if (this.girl.level() instanceof ServerLevel level) {
            this.girl.doHurtTarget(level, target);
        }
        double speed = Math.max(this.girl.getAttributeValue(Attributes.ATTACK_SPEED), 0.5);
        this.attackTimer = (int) Math.round(20.0 / speed);
    }

    private void shoot(LivingEntity target, ItemStack bow) {
        if (!(this.girl.level() instanceof ServerLevel level)) {
            return;
        }
        ItemStack ammo = new ItemStack(Items.ARROW);
        AbstractArrow arrow = ProjectileUtil.getMobArrow(this.girl, ammo, 1.0F, bow);
        if (bow.getItem() instanceof BowItem bowItem) {
            arrow = bowItem.customArrow(arrow, ammo, bow);
        }
        arrow.setBaseDamage(4.5);
        double dx = target.getX() - this.girl.getX();
        double dy = target.getY(1.0 / 3.0) - arrow.getY();
        double dz = target.getZ() - this.girl.getZ();
        double flat = Math.sqrt(dx * dx + dz * dz);
        Projectile.spawnProjectileUsingShoot(arrow, level, ammo, dx, dy + flat * 0.2, dz, 1.6F, 2.0F);
        this.girl.playSound(SoundEvents.SKELETON_SHOOT, 1.0F, 1.0F / (this.girl.getRandom().nextFloat() * 0.4F + 0.8F));
    }

    private void follow(Player master) {
        this.girl.setAttackMode(0);
        this.wanderTimer = 300;
        if (this.girl.distanceTo(master) > this.girl.getAttributeValue(Attributes.FOLLOW_RANGE)) {
            this.teleportNear(master);
            return;
        }
        this.girl.getNavigation().moveTo(master, this.followSpeed(master));
    }

    private void idle(Player master) {
        this.girl.setAttackMode(0);
        // This goal holds the LOOK flag, which keeps LookAtPlayerGoal out: face the master here.
        this.girl.getLookControl().setLookAt(master);
        if (++this.wanderTimer > 200 + this.girl.getRandom().nextInt(100)) {
            this.wanderTimer = 0;
            Vec3 spot = master.position().add(1.0 + this.girl.getRandom().nextFloat() * 3.0, 0.0, 1.0 + this.girl.getRandom().nextFloat() * 3.0);
            this.girl.getNavigation().moveTo(spot.x, spot.y, spot.z, 0.83);
        }
    }

    /** 1.12.2 speeds (0.5 walking, 0.7 sprinting, +0.2 per 5 blocks) scaled to this port's base speed. */
    private double followSpeed(Player master) {
        double speed = master.isSprinting() ? 1.17 : 0.83;
        speed += Math.floor(this.girl.distanceTo(master) / 5.0F) * 0.33;
        return speed;
    }

    private void teleportNear(Player master) {
        for (int attempt = 0; attempt < 20; attempt++) {
            double x = master.getX() + this.girl.getRandom().nextInt(10) - 5;
            double z = master.getZ() + this.girl.getRandom().nextInt(10) - 5;
            if (this.girl.randomTeleport(x, master.getY(), z, false)) {
                this.girl.getNavigation().stop();
                return;
            }
        }
        this.girl.teleportTo(master.getX(), master.getY(), master.getZ());
        this.girl.getNavigation().stop();
    }

    private void ride(Player master) {
        this.girl.setAttackMode(0);
        this.girl.getNavigation().stop();
        Entity mount = master.getVehicle();
        if (mount == null) {
            return;
        }
        if (this.girl.getVehicle() == mount || (!this.girl.isPassenger() && this.girl.startRiding(mount))) {
            if (this.girl.getCurrentAction() != Action.SIT) {
                this.girl.setCurrentAction(Action.SIT);
            }
            return;
        }
        // No seat left: sit behind the master, carried along by hand (1.12.2 did the same).
        this.girl.noPhysics = true;
        this.girl.setNoGravity(true);
        Vec3 look = mount.getLookAngle();
        Vec3 spot = master.position().subtract(look.x * 0.5, 0.0, look.z * 0.5);
        this.girl.setPos(spot.x, spot.y, spot.z);
        this.girl.setYRot(mount.getYRot());
        this.girl.setYBodyRot(mount.getYRot());
        this.girl.setDeltaMovement(Vec3.ZERO);
        if (this.girl.getCurrentAction() != Action.RIDE) {
            this.girl.setCurrentAction(Action.RIDE);
        }
    }

    private void leaveMount() {
        if (this.girl.isPassenger()) {
            this.girl.stopRiding();
        }
        this.girl.noPhysics = false;
        this.girl.setNoGravity(false);
        Action action = this.girl.getCurrentAction();
        if (action == Action.SIT || action == Action.RIDE) {
            this.girl.setCurrentAction(Action.NULL);
        }
    }
}
