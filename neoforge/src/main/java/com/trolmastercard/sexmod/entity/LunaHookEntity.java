package com.trolmastercard.sexmod.entity;

import com.trolmastercard.sexmod.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * The float on Luna's line (1.12.2 {@code LunaHookEntity}). It flies to the water she picked, waits
 * as long as a player's would and hands her the catch. Unlike 1.12.2's it never hooks anything on
 * the way, so she does not drag players or animals around.
 */
public class LunaHookEntity extends Entity {
    private static final EntityDataAccessor<Integer> DATA_OWNER = SynchedEntityData.defineId(LunaHookEntity.class, EntityDataSerializers.INT);
    private static final int FLIGHT = 15, MIN_WAIT = 120, MAX_WAIT = 680, BITE = 15;
    /** 1.12.2's player loot gave treasure in 5 % of the catches, more with luck. */
    private static final double TREASURE = 0.05, TREASURE_PER_LUCK = 0.02;

    private Vec3 from = Vec3.ZERO;
    private Vec3 to = Vec3.ZERO;
    private int wait;
    private int age;

    public LunaHookEntity(EntityType<? extends LunaHookEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    static void cast(ServerLevel level, LunaEntity luna, BlockPos water) {
        LunaHookEntity hook = ModEntities.LUNA_HOOK.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        if (hook == null) {
            return;
        }
        hook.entityData.set(DATA_OWNER, luna.getId());
        hook.from = luna.getEyePosition().add(Vec3.directionFromRotation(0.0F, luna.getYRot()).scale(0.8));
        hook.to = Vec3.atLowerCornerWithOffset(water, 0.5, 0.75, 0.5);
        int faster = (int) (20.0F * EnchantmentHelper.getFishingTimeReduction(level, luna.getRod(), luna));
        hook.wait = Math.max(20, luna.getRandom().nextIntBetweenInclusive(MIN_WAIT, MAX_WAIT) - faster);
        hook.setPos(hook.from);
        level.addFreshEntity(hook);
    }

    public @Nullable LunaEntity getLuna() {
        return this.level().getEntity(this.entityData.get(DATA_OWNER)) instanceof LunaEntity luna ? luna : null;
    }

    /** SERVER: the next bite comes now. */
    public void hurry() {
        this.wait = 1;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        LunaEntity luna = this.getLuna();
        this.age++;
        if (luna == null || !luna.isAlive() || luna.getCurrentAction() != Action.FISHING_START && luna.getCurrentAction() != Action.FISHING_IDLE) {
            this.discard();
        } else if (this.age <= FLIGHT) {
            double part = this.age / (double) FLIGHT;
            this.setPos(this.from.lerp(this.to, part).add(0.0, 4.0 * part * (1.0 - part), 0.0));
            if (this.age == FLIGHT) {
                this.splash(level, 0.15F);
            }
        } else if (!LunaFishingGoal.isWater(level, BlockPos.containing(this.to))) {
            luna.setCurrentAction(Action.NULL); // the water is gone
            this.discard();
        } else {
            this.bob(level, luna);
        }
    }

    private void bob(ServerLevel level, LunaEntity luna) {
        this.wait--;
        double sway = this.wait > 0 ? 0.05 * Mth.sin(this.age * 0.15F) : -0.35;
        this.setPos(this.to.add(0.0, sway, 0.0));
        if (this.wait == 0) {
            this.splash(level, 0.25F);
        } else if (this.wait > 0 && this.wait < 40 && this.wait % 4 == 0) { // something swims up to it
            double angle = this.getId();
            double distance = this.wait * 0.1;
            level.sendParticles(ParticleTypes.FISHING, this.getX() + Math.sin(angle) * distance, this.to.y + 0.25, this.getZ() + Math.cos(angle) * distance, 2, 0.05, 0.0, 0.05, 0.0);
        }
        if (this.wait <= -BITE && luna.getCurrentAction() == Action.FISHING_IDLE) {
            luna.reelIn(this.roll(level, luna));
            this.discard();
        }
    }

    private void splash(ServerLevel level, float volume) {
        this.playSound(SoundEvents.FISHING_BOBBER_SPLASH, volume, 1.0F + (this.random.nextFloat() - this.random.nextFloat()) * 0.4F);
        level.sendParticles(ParticleTypes.BUBBLE, this.getX(), this.to.y, this.getZ(), 6, 0.2, 0.0, 0.2, 0.1);
        level.sendParticles(ParticleTypes.FISHING, this.getX(), this.to.y + 0.25, this.getZ(), 6, 0.2, 0.0, 0.2, 0.1);
    }

    private ItemStack roll(ServerLevel level, LunaEntity luna) {
        int luck = EnchantmentHelper.getFishingLuckBonus(level, luna.getRod(), luna);
        LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, this.position())
                .withParameter(LootContextParams.TOOL, luna.getRod()).withLuck(luck).create(LootContextParamSets.FISHING);
        // the treasure entry of the usual table only opens for a player's hook
        var table = this.random.nextDouble() < TREASURE + TREASURE_PER_LUCK * luck ? BuiltInLootTables.FISHING_TREASURE : BuiltInLootTables.FISHING;
        List<ItemStack> items = level.getServer().reloadableRegistries().getLootTable(table).getRandomItems(params);
        return items.isEmpty() ? ItemStack.EMPTY : items.getFirst();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_OWNER, -1);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
    }
}
