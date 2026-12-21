package com.trolmastercard.sexmod.entity;

import com.trolmastercard.sexmod.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Galath's energy ball (1.12.2 {@code DragonChargeEntity}). It flies straight. Where it meets a
 * block it calls a guard, or explodes if her target is far away. A player who hits it sends it where
 * they look; sent back into her it knocks her out of the air. A projectile puts it out.
 */
public class EnergyBallEntity extends Entity {
    public static final double SPEED = 0.4;
    private static final int LIFETIME = 200;
    private @Nullable GalathEntity owner;
    private boolean returned;

    public EnergyBallEntity(EntityType<? extends EnergyBallEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    static void launch(ServerLevel level, GalathEntity owner, Vec3 from, Vec3 velocity) {
        EnergyBallEntity ball = ModEntities.ENERGY_BALL.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        if (ball != null) {
            ball.owner = owner;
            ball.setPos(from);
            ball.setDeltaMovement(velocity);
            level.addFreshEntity(ball);
        }
    }

    public @Nullable GalathEntity getOwner() {
        return this.owner;
    }

    public boolean isReturned() {
        return this.returned;
    }

    @Override
    public void tick() {
        super.tick();
        this.setPos(this.position().add(this.getDeltaMovement()));
        if (!(this.level() instanceof ServerLevel level)) {
            for (int i = 0; i < 2; i++) {
                this.level().addParticle(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F),
                        this.getX() + this.random.nextDouble() * 0.3, this.getY() + 0.25 + this.random.nextDouble() * 0.3,
                        this.getZ() + this.random.nextDouble() * 0.3, 0.0, 0.0, 0.0);
            }
            return;
        }
        if (this.tickCount > LIFETIME) {
            this.discard();
            return;
        }
        if (this.returned) {
            for (GalathEntity galath : level.getEntitiesOfClass(GalathEntity.class, new AABB(this.position(), this.position()).inflate(0.75))) {
                level.explode(this, this.getX(), this.getY(), this.getZ(), 1.0F, Level.ExplosionInteraction.NONE);
                galath.knockOut(this.position());
                this.discard();
                return;
            }
        }
        if (!level.getBlockState(this.blockPosition()).isAir()) {
            this.land(level);
            this.discard();
        }
    }

    private void land(ServerLevel level) {
        Vec3 at = new Vec3(this.getX(), this.blockPosition().getY() + 1, this.getZ());
        LivingEntity target = this.owner == null || !this.owner.isAlive() ? null : this.owner.getFightTarget();
        if (this.returned || target == null || target.position().distanceTo(at) >= 15.0) {
            level.explode(this, this.getX(), this.getY(), this.getZ(), 2.0F, Level.ExplosionInteraction.MOB); // mobGriefing decides
            return;
        }
        GalathEntity.breath(level, at.add(0.0, 1.0, 0.0), 60, 0.4);
        this.owner.callGuard(level, at);
    }

    @Override
    public boolean isPickable() {
        return !this.isRemoved();
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (source.getDirectEntity() instanceof Projectile projectile) {
            GalathEntity.breath(level, this.position(), 60, 0.1);
            projectile.discard();
            this.discard();
            return true;
        }
        if (source.getEntity() instanceof Player player) {
            this.returned = true;
            this.setDeltaMovement(player.getLookAngle());
            this.hurtMarked = true;
            return true;
        }
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
    }
}
