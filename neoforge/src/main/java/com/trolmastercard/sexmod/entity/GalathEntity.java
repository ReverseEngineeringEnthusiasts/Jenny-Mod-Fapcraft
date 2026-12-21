package com.trolmastercard.sexmod.entity;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.trolmastercard.sexmod.item.GalathCoinItem;
import com.trolmastercard.sexmod.registry.ModEntities;
import com.trolmastercard.sexmod.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.skeleton.WitherSkeleton;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;

/**
 * Galath, the succubus boss, ported from 1.12.2's {@code GalathEntity} and {@code GalathFlightData}
 * without any of her sexual content (see {@code CONTENT-EXCLUSIONS.md}).
 * <p>
 * <b>Wild</b> she fights players: she keeps changing position in the air, throws two energy balls
 * that call wither skeletons (or explode away from her target), and dashes in with a sword. A
 * player can hit the balls in her hands to put them out, and hit one in flight to send it back: it
 * knocks her out of the air.
 * <p>
 * <b>Beaten</b> she is not killed but gives in. She gets up, stops fighting and waits a few minutes;
 * a player who then makes peace with a gift gets the coin she can be called with. This replaces the
 * 1.12.2 taming. Hurting her after she gave in kills her for her loot.
 * <p>
 * <b>Tamed</b> she is called and sent away with the coin, follows her master, fights monsters near
 * them and carries them through the air. She is never saved: she lives in the coin.
 */
public class GalathEntity extends BaseGirlEntity {
    public static final String ANIMATION_FILE = "galath/galath";
    public static final String BEFRIEND = "befriend", RIDE = "ride", DISMISS = "dismiss";

    /** 1.12.2 search ranges: wild for players, tamed for monsters; and how far she keeps after them. */
    public static final double WILD_RANGE = 20.0, TAMED_RANGE = 7.0, WILD_LEASH = 30.0, TAMED_LEASH = 16.0;
    /** A tame Galath farther than this from her master goes back to the coin. */
    public static final double OWNER_RANGE = 60.0;
    /** She leaves this long after giving in, unless someone makes peace. */
    public static final int YIELD_TICKS = 6000;
    /** 1.12.2: 50 ticks on the ground, up in the air at 39, done at 58. */
    private static final int GROUND_TICKS = 50, STAND_UP_LIFT = 39, STAND_UP_DONE = 58;
    /** 1.12.2 energy ball timing: hittable from 9, thrown at 30, over at 45. */
    public static final int BALL_START = 9, BALL_THROW = 30, BALL_DONE = 45;
    public static final Vec3 LEFT_BALL = new Vec3(-1.049342, 2.0547214, -0.050482392);
    public static final Vec3 RIGHT_BALL = new Vec3(1.2522261, 1.4357733, 0.23570988);
    public static final int MAX_BOOSTS = 3;
    private static final int BOOST_COOLDOWN = 60, BOOST_REGEN = 100, BOOST_KICK = 13, COIN_TICKS = 140, LEAVE_TICKS = 40;

    private static final EntityDataAccessor<Integer> DATA_TARGET = SynchedEntityData.defineId(GalathEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_LEFT_BALL = SynchedEntityData.defineId(GalathEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_RIGHT_BALL = SynchedEntityData.defineId(GalathEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_MIRROR = SynchedEntityData.defineId(GalathEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_YIELDED = SynchedEntityData.defineId(GalathEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_BOOSTS = SynchedEntityData.defineId(GalathEntity.class, EntityDataSerializers.INT);

    private static final AnimTable ANIMS = new AnimTable("galath")
            .loop(Action.FLY, "idle_flying")
            .once(Action.SUMMON_SKELETON, "summon_skeleton")
            .once(Action.ATTACK_SWORD, "attack")
            .loop(Action.KNOCK_OUT_FLY, "knockout_air")
            .loop(Action.KNOCK_OUT_GROUND, "knocked_out")
            .once(Action.KNOCK_OUT_STAND_UP, "knocked_out_stand_up")
            .loop(Action.CONTROLLED_FLIGHT, "controlled_flight")
            .once(Action.BOOST, "boost")
            .once(Action.GALATH_SUMMON, "summon")
            .once(Action.GALATH_DE_SUMMON, "desummon")
            .once(Action.GIVE_COIN, "give_coin");
    private static final AnimTable.Anim SUMMON_MIRRORED = ANIMS.anim("summon_skeletonMirrored", false);
    private static final AnimTable.Anim LEAVE_STANDING = ANIMS.anim("desummon_standing", false);
    private static final RawAnimation IDLE = ANIMS.looping("idle"), WALK = ANIMS.looping("walk"), RUN = ANIMS.looping("run"),
            AIRBORNE = ANIMS.looping("controlled_flight"), BLINK = ANIMS.looping("blink"), NONE = ANIMS.looping("null");

    /** What she is doing in the fight; 1.12.2's {@code GalathFlightData} without its last entry. */
    public enum Flight { CHANGE_POSITION, ENERGY_BALLS, SWORD }

    private final BallPart leftBall = new BallPart(this);
    private final BallPart rightBall = new BallPart(this);
    private final PartEntity<?>[] parts = {this.leftBall, this.rightBall};
    private final ServerBossEvent bossBar = new ServerBossEvent(UUID.randomUUID(), Component.translatable("entity.sexmod.galath"),
            BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
    private final List<WitherSkeleton> guards = new ArrayList<>();
    private @Nullable Flight flight;
    private int flightTicks;
    private Vec3 dashFrom = Vec3.ZERO;
    private int yieldTicks;
    /** SERVER: who gets the coin when {@link Action#GIVE_COIN} ends. */
    private @Nullable UUID befriender;
    private int boostCooldown;
    private int boostRegen;
    private double boostSpeed;
    private boolean jumpHeld;

    /** BOTH sides: ticks into the current action (the client counts for the balls in her hands). */
    private int stageTicks;
    private Action stageAction = Action.NULL;

    public GalathEntity(EntityType<? extends GalathEntity> type, Level level) {
        super(type, level);
        // Part ids must follow the parent's id, as for the ender dragon.
        this.setId(ENTITY_COUNTER.getAndAdd(this.parts.length + 1) + 1);
        this.xpReward = 50;
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
    }

    public static AttributeSupplier.Builder createGalathAttributes() {
        return createAttributes()
                .add(Attributes.MAX_HEALTH, 110.0)
                .add(Attributes.MOVEMENT_SPEED, 0.6)
                .add(Attributes.FOLLOW_RANGE, 50.0);
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        if (this.parts != null) { // the super constructor may get here first
            for (int i = 0; i < this.parts.length; i++) {
                this.parts[i].setId(id + i + 1);
            }
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_TARGET, -1);
        builder.define(DATA_LEFT_BALL, false);
        builder.define(DATA_RIGHT_BALL, false);
        builder.define(DATA_MIRROR, false);
        builder.define(DATA_YIELDED, false);
        builder.define(DATA_BOOSTS, MAX_BOOSTS);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this) {
            @Override
            public boolean canUse() {
                return GalathEntity.this.getMaster() != null && super.canUse();
            }
        });
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.35) {
            @Override
            public boolean canUse() {
                return GalathEntity.this.isAtEase() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return GalathEntity.this.isAtEase() && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F) {
            @Override
            public boolean canUse() {
                return GalathEntity.this.isAtEase() && super.canUse();
            }
        });
    }

    private boolean isAtEase() {
        return this.getCurrentAction() == Action.NULL && this.getFightTarget() == null && !this.isVehicle();
    }

    @Override
    public String animationFile() {
        return ANIMATION_FILE;
    }

    @Override
    public @Nullable String animationFor(Action action) {
        AnimTable.Anim anim = this.anim(action);
        return anim == null ? null : anim.name();
    }

    private AnimTable.@Nullable Anim anim(Action action) {
        if (action == Action.SUMMON_SKELETON && this.isMirrored()) {
            return SUMMON_MIRRORED;
        }
        return action == Action.GALATH_DE_SUMMON && this.onGround() ? LEAVE_STANDING : ANIMS.get(action);
    }

    // ------------------------------------------------------------------ state

    public boolean isYielded() {
        return this.entityData.get(DATA_YIELDED);
    }

    public boolean isMirrored() {
        return this.entityData.get(DATA_MIRROR);
    }

    public boolean hasBall(boolean left) {
        return this.entityData.get(left ? DATA_LEFT_BALL : DATA_RIGHT_BALL);
    }

    public int getBoosts() {
        return this.entityData.get(DATA_BOOSTS);
    }

    public int getStageTicks() {
        return this.stageTicks;
    }

    public boolean isKnockedOut() {
        Action action = this.getCurrentAction();
        return action == Action.KNOCK_OUT_FLY || action == Action.KNOCK_OUT_GROUND || action == Action.KNOCK_OUT_STAND_UP;
    }

    public @Nullable Flight getFlight() {
        return this.flight;
    }

    public List<WitherSkeleton> getGuards() {
        return this.guards;
    }

    public @Nullable LivingEntity getFightTarget() {
        return this.level().getEntity(this.entityData.get(DATA_TARGET)) instanceof LivingEntity target ? target : null;
    }

    /** SERVER: go after {@code target}, or stop fighting. */
    public void setFightTarget(@Nullable LivingEntity target) {
        this.entityData.set(DATA_TARGET, target == null ? -1 : target.getId());
        this.setAttackMode(0);
        if (target == null) {
            this.flight = null;
            this.setNoGravity(false);
            this.noPhysics = false;
            if (!this.isKnockedOut()) {
                this.setCurrentAction(Action.NULL);
            }
        } else {
            this.getNavigation().stop();
            this.serverSound("girls.galath.dialog", 1, 1.0F);
            this.startFlight(Flight.CHANGE_POSITION);
        }
    }

    public @Nullable Player getRider() {
        return this.getFirstPassenger() instanceof Player player ? player : null;
    }

    /** Her rider is drawn in her rig, like a scene partner. */
    @Override
    public @Nullable Player riggedPlayer() {
        Action action = this.getCurrentAction();
        return action == Action.CONTROLLED_FLIGHT || action == Action.BOOST ? this.getRider() : null;
    }

    /** SERVER: the Galath bound to {@code player} that is in the world right now. */
    public static @Nullable GalathEntity ownedBy(ServerPlayer player) {
        for (ServerLevel level : player.level().getServer().getAllLevels()) {
            for (GalathEntity galath : level.getEntities(ModEntities.GALATH.get(), g -> player.getUUID().equals(g.getMaster()))) {
                return galath;
            }
        }
        return null;
    }

    /** SERVER: call her out of the coin at {@code spot}. */
    public static @Nullable GalathEntity summon(ServerPlayer player, Vec3 spot) {
        GalathEntity galath = ModEntities.GALATH.get().create(player.level(), net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
        if (galath == null) {
            return null;
        }
        galath.snapTo(spot.x, spot.y, spot.z, player.getYRot() + 180.0F, 0.0F);
        galath.setYHeadRot(galath.getYRot());
        galath.setYBodyRot(galath.getYRot());
        galath.setMaster(player.getUUID());
        galath.setCurrentAction(Action.GALATH_SUMMON);
        player.level().addFreshEntity(galath);
        galath.breath(100, 0.6);
        return galath;
    }

    /** SERVER: send her back into the coin. */
    public void dismiss() {
        if (this.getCurrentAction() == Action.GALATH_DE_SUMMON) {
            return;
        }
        this.ejectPassengers();
        this.setFightTarget(null);
        this.getNavigation().stop();
        this.serverSound("misc.weoweo", 0, 1.0F);
        this.setCurrentAction(Action.GALATH_DE_SUMMON);
    }

    // ------------------------------------------------------------------ menu

    @Override
    protected boolean isCompanionType() {
        return false;
    }

    @Override
    public boolean fightsAndRides() {
        return false;
    }

    @Override
    public @Nullable Component refusalFor(Player player) {
        if (this.getMaster() == null && !this.isYielded()) {
            return Component.translatable("message.sexmod.galath_hostile");
        }
        if (this.isVehicle()) {
            return Component.translatable("message.sexmod.busy", this.getDisplayName());
        }
        return super.refusalFor(player);
    }

    @Override
    protected List<GirlOption> sceneOptions(Player player) {
        if (this.getMaster() == null) {
            return this.isYielded() ? List.of(new GirlOption(BEFRIEND, List.of(stack(Items.DIAMOND, 3)), false)) : List.of();
        }
        return player.getUUID().equals(this.getMaster())
                ? List.of(new GirlOption(RIDE, List.of(), false), new GirlOption(DISMISS, List.of(), false)) : List.of();
    }

    @Override
    protected void startOption(ServerPlayer player, GirlOption option) {
        switch (option.id()) {
            case BEFRIEND -> {
                this.befriender = player.getUUID();
                this.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
                this.setYBodyRot(this.getYRot());
                this.setCurrentAction(Action.GIVE_COIN);
            }
            case RIDE -> {
                this.setFightTarget(null);
                if (player.startRiding(this, true, true)) {
                    this.setCurrentAction(Action.CONTROLLED_FLIGHT);
                    this.setNoGravity(true);
                    this.setDeltaMovement(0.0, 0.25, 0.0);
                    player.sendOverlayMessage(Component.translatable("message.sexmod.galath_ride"));
                }
            }
            case DISMISS -> this.dismiss();
            default -> {
            }
        }
    }

    /** Her master sends her away by using the coin on her. */
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player.getItemInHand(hand).getItem() instanceof GalathCoinItem && player.getUUID().equals(this.getMaster())) {
            if (!this.level().isClientSide()) {
                this.dismiss();
            }
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void tick() {
        super.tick();
        Action action = this.getCurrentAction();
        if (action != this.stageAction) {
            this.stageAction = action;
            this.stageTicks = 0;
        } else {
            this.stageTicks++;
        }
        this.faceTarget();
        this.placeBalls();
        if (this.level().isClientSide()) {
            Player rider = this.getRider();
            if (rider != null) {
                this.setYRot(rider.getYHeadRot());
                this.setYBodyRot(rider.getYHeadRot());
                this.setYHeadRot(rider.getYHeadRot());
            }
            this.tilt();
        }
    }

    /** BOTH sides (1.12.2 {@code getAimYaw}): she faces her target while flying and charging. */
    private void faceTarget() {
        Action action = this.getCurrentAction();
        LivingEntity target = this.getFightTarget();
        if (target == null || action != Action.FLY && action != Action.SUMMON_SKELETON && action != Action.ATTACK_SWORD) {
            return;
        }
        float yaw = yawTo(this.position(), target.position());
        this.setYRot(yaw);
        this.setYBodyRot(yaw);
        this.setYHeadRot(yaw);
    }

    private static float yawTo(Vec3 from, Vec3 to) {
        return (float) (Mth.atan2(to.z - from.z, to.x - from.x) * (180.0 / Math.PI)) - 90.0F;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (this.isNoAi()) {
            return;
        }
        boolean fights = this.getMaster() == null && !this.isYielded();
        this.bossBar.setVisible(fights);
        this.bossBar.setProgress(this.getHealth() / this.getMaxHealth());
        this.tickGuards();
        Action action = this.getCurrentAction();
        if (action == Action.GALATH_DE_SUMMON || action == Action.GALATH_SUMMON || action == Action.GIVE_COIN) {
            this.getNavigation().stop();
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }
        if (this.isKnockedOut()) {
            this.tickKnockOut(level, action);
            return;
        }
        if (this.isYielded()) {
            if (++this.yieldTicks > YIELD_TICKS) {
                this.breath(100, 0.6);
                this.discard();
            }
            return;
        }
        if (this.getMaster() != null && this.tickMaster(level)) {
            return;
        }
        this.tickFight(level);
    }

    /** SERVER: carrying, following or losing her master. True when there is nothing else to do. */
    private boolean tickMaster(ServerLevel level) {
        Player rider = this.getRider();
        if (rider instanceof ServerPlayer player) {
            this.tickFlown(player);
            return true;
        }
        if (this.getCurrentAction() == Action.CONTROLLED_FLIGHT || this.getCurrentAction() == Action.BOOST) {
            this.setCurrentAction(Action.NULL); // they got off
            this.setNoGravity(false);
        }
        this.regainBoosts();
        Player owner = this.getMasterPlayer();
        if (owner == null || !owner.isAlive() || this.distanceTo(owner) > OWNER_RANGE) {
            this.dismiss();
            return true;
        }
        if (this.getFightTarget() == null && !this.onGround() && this.getDeltaMovement().y < 0.0) {
            this.setDeltaMovement(this.getDeltaMovement().multiply(1.0, 0.7, 1.0)); // she glides down
        }
        double distance = this.distanceTo(owner);
        if (distance > TAMED_LEASH) {
            this.setFightTarget(null);
            this.teleportNear(level, owner);
            return true;
        }
        if (this.getFightTarget() == null) {
            if (distance > 4.0) {
                if (this.tickCount % 10 == 0 || this.getNavigation().isDone()) {
                    double speed = (owner.isSprinting() || distance > 7.0 ? 0.55 : 0.5) + Math.floor(distance / 5.0) * 0.2;
                    this.getNavigation().moveTo(owner, speed);
                }
            } else if (distance < 2.0) {
                this.getNavigation().stop();
            }
        }
        return false;
    }

    private void teleportNear(ServerLevel level, Player owner) {
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        for (int i = 0; i < 20; i++) {
            BlockPos pos = owner.blockPosition().offset(this.getRandom().nextInt(7) - 3, 0, this.getRandom().nextInt(7) - 3);
            AABB box = this.getType().getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(pos));
            if (level.noCollision(this, box) && !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()) {
                this.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                return;
            }
        }
        this.teleportTo(owner.getX(), owner.getY(), owner.getZ());
    }

    // ------------------------------------------------------------------ riding

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return passenger instanceof Player && passenger.getUUID().equals(this.getMaster()) && !this.isVehicle();
    }

    /** The rider's own body is hidden; it stays where her rig is. */
    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
        return new Vec3(0.0, 0.2, 0.0);
    }

    /**
     * SERVER: fly where the rider looks. The server reads the keys vanilla already sends and moves her
     * itself; 1.12.2 let the client send her velocity.
     */
    private void tickFlown(ServerPlayer rider) {
        this.setYRot(rider.getYRot());
        this.setYBodyRot(rider.getYRot());
        this.setYHeadRot(rider.getYRot());
        this.setNoGravity(true);
        this.regainBoosts();
        Action action = this.getCurrentAction();
        if (action != Action.CONTROLLED_FLIGHT && action != Action.BOOST) {
            this.setCurrentAction(Action.CONTROLLED_FLIGHT);
        }
        Input input = rider.getLastClientInput();
        if (input.jump() && !this.jumpHeld && action == Action.CONTROLLED_FLIGHT) {
            this.boost();
        }
        this.jumpHeld = input.jump();
        Vec3 look = rider.getLookAngle();
        if (action == Action.BOOST) {
            if (this.stageTicks == BOOST_KICK) {
                this.boostSpeed = 6.0;
            }
            if (this.stageTicks >= BOOST_KICK && this.boostSpeed > 0.0) {
                this.setDeltaMovement(look.scale(this.boostSpeed));
                this.boostSpeed *= 0.94;
            }
            return;
        }
        int ahead = (input.forward() ? 1 : 0) - (input.backward() ? 1 : 0);
        int side = (input.left() ? 1 : 0) - (input.right() ? 1 : 0);
        double yaw = Math.toRadians(rider.getYRot());
        Vec3 wanted = look.scale(ahead).add(new Vec3(Math.cos(yaw), 0.0, Math.sin(yaw)).scale(side));
        if (wanted.lengthSqr() > 1.0) {
            wanted = wanted.normalize();
        }
        this.setDeltaMovement(this.getDeltaMovement().lerp(wanted.scale(0.8), 0.12));
    }

    /** SERVER: spend a boost charge; false if she has none or used one just now. */
    public boolean boost() {
        if (this.getBoosts() <= 0 || this.boostCooldown > 0) {
            return false;
        }
        this.entityData.set(DATA_BOOSTS, this.getBoosts() - 1);
        this.boostCooldown = BOOST_COOLDOWN;
        this.boostRegen = 0;
        this.boostSpeed = 0.0;
        this.setCurrentAction(Action.BOOST);
        return true;
    }

    private void regainBoosts() {
        if (this.boostCooldown > 0) {
            this.boostCooldown--;
        }
        if (this.getBoosts() < MAX_BOOSTS && ++this.boostRegen >= BOOST_REGEN) {
            this.boostRegen = 0;
            this.entityData.set(DATA_BOOSTS, this.getBoosts() + 1);
        }
    }

    // ------------------------------------------------------------------ fighting

    private void tickFight(ServerLevel level) {
        LivingEntity target = this.getFightTarget();
        if (!this.keepsTarget(target)) {
            if (target != null || this.flight != null) {
                this.setFightTarget(null);
            }
            target = this.findTarget(level);
            if (target == null) {
                return;
            }
            this.setFightTarget(target);
        }
        this.setNoGravity(true);
        int ticks = this.flightTicks++;
        boolean done = switch (this.flight == null ? Flight.CHANGE_POSITION : this.flight) {
            case CHANGE_POSITION -> {
                this.noPhysics = ticks == 0 || !level.getBlockState(this.blockPosition()).isAir();
                yield ticks > 23;
            }
            case ENERGY_BALLS -> {
                this.setDeltaMovement(Vec3.ZERO);
                if (ticks == BALL_THROW) {
                    this.throwBall(level, target, true);
                    this.throwBall(level, target, false);
                }
                yield ticks >= BALL_DONE;
            }
            case SWORD -> this.tickSword(level, target, ticks);
        };
        if (done) {
            this.nextFlight();
        }
    }

    private boolean keepsTarget(@Nullable LivingEntity target) {
        if (target == null || !target.isAlive() || this.distanceTo(target) > (this.getMaster() == null ? WILD_LEASH : TAMED_LEASH)) {
            return false;
        }
        return !(target instanceof Player player) || !player.isCreative() && !player.isSpectator() && !inAnyScene(player);
    }

    /** She leaves players alone while they are with another girl. */
    private static boolean inAnyScene(Player player) {
        return !player.level().getEntitiesOfClass(BaseGirlEntity.class, player.getBoundingBox().inflate(SCENE_LEASH), g -> g.isPartner(player)).isEmpty();
    }

    private @Nullable LivingEntity findTarget(ServerLevel level) {
        if (this.getMaster() == null) {
            return level.getNearestPlayer(this.getX(), this.getY(), this.getZ(), WILD_RANGE, entity -> entity instanceof Player player && this.keepsTarget(player));
        }
        return level.getEntitiesOfClass(Monster.class, this.getBoundingBox().inflate(TAMED_RANGE),
                        monster -> monster.isAlive() && !(monster instanceof Creeper) && this.hasLineOfSight(monster))
                .stream().min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
    }

    /** After an attack she always moves first; otherwise the next step is random. */
    private void nextFlight() {
        Flight last = this.flight;
        if (last == Flight.ENERGY_BALLS || last == Flight.SWORD) {
            this.startFlight(Flight.CHANGE_POSITION);
            return;
        }
        Flight[] all = Flight.values();
        Flight next;
        do {
            next = all[this.getRandom().nextInt(all.length)];
        } while (next == Flight.ENERGY_BALLS && (this.guards.size() >= 2 || !(this.getFightTarget() instanceof Player)));
        this.startFlight(next);
    }

    /** SERVER: begin a step of the fight. */
    public void startFlight(Flight next) {
        LivingEntity target = this.getFightTarget();
        if (target == null) {
            return;
        }
        this.flight = next;
        this.flightTicks = 0;
        this.noPhysics = false;
        this.setAttackMode(0);
        switch (next) {
            case CHANGE_POSITION -> {
                Vec3 way = this.pickPosition(target).subtract(this.position());
                Vec3 direction = way.normalize();
                this.setDeltaMovement(direction.x * 0.6, Mth.clamp(way.y * 0.6, -0.6, 0.6) * 0.35, direction.z * 0.6);
                this.setCurrentAction(Action.FLY);
            }
            case ENERGY_BALLS -> {
                this.setDeltaMovement(Vec3.ZERO);
                this.entityData.set(DATA_LEFT_BALL, true);
                this.entityData.set(DATA_RIGHT_BALL, true);
                this.entityData.set(DATA_MIRROR, this.getRandom().nextBoolean());
                this.charge();
                this.setCurrentAction(Action.SUMMON_SKELETON);
            }
            case SWORD -> {
                this.setDeltaMovement(Vec3.ZERO);
                this.dashFrom = this.position();
                this.setAttackMode(1);
                this.charge();
                this.setCurrentAction(Action.ATTACK_SWORD);
            }
        }
    }

    private void charge() {
        this.serverSound("girls.galath.strongcharge", this.getRandom().nextInt(4), 1.0F);
    }

    /**
     * 1.12.2 {@code CHANGE_POSITION}: an open spot in the air around the target with room for her
     * wings. 1.12.2 scanned all 8000 blocks around it; this samples.
     */
    private Vec3 pickPosition(LivingEntity target) {
        Level level = this.level();
        BlockPos around = target.blockPosition();
        Vec3 fallback = null;
        for (int i = 0; i < 60; i++) {
            BlockPos pos = around.offset(this.getRandom().nextInt(20) - 10, this.getRandom().nextInt(12) - 1, this.getRandom().nextInt(20) - 10);
            Vec3 spot = Vec3.atBottomCenterOf(pos);
            if (!level.noCollision(this, this.getType().getDimensions().makeBoundingBox(spot).inflate(1.0, 1.0, 1.0))
                    || level.containsAnyLiquid(new AABB(pos).expandTowards(0.0, -3.0, 0.0))) {
                continue;
            }
            fallback = spot;
            if (spot.distanceTo(target.position()) >= 5.0 && spot.distanceTo(this.position()) >= 3.0
                    && level.clip(new net.minecraft.world.level.ClipContext(this.position().add(0.0, 1.0, 0.0), spot.add(0.0, 1.0, 0.0),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, this))
                    .getType() == net.minecraft.world.phys.HitResult.Type.MISS) {
                return spot;
            }
        }
        return fallback != null ? fallback : target.position().add(0.0, 5.0, 0.0);
    }

    /**
     * SERVER: 24 ticks winding up, an eight-tick dash to the target, then two cuts while she stays on
     * them, and a leap back.
     */
    private boolean tickSword(ServerLevel level, LivingEntity target, int ticks) {
        if (ticks < 24) {
            this.setDeltaMovement(Vec3.ZERO);
            return false;
        }
        if (ticks < 54) {
            Vec3 away = this.dashFrom.subtract(target.position()).multiply(1.0, 0.0, 1.0);
            Vec3 beside = target.position().add((away.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : away.normalize()).scale(1.5));
            this.setDeltaMovement(Vec3.ZERO);
            this.noPhysics = true;
            this.setPos(ticks <= 32 ? this.dashFrom.lerp(beside, (ticks - 24) / 8.0) : beside);
            if (ticks == 36 || ticks == 40) {
                target.invulnerableTime = 0;
                target.hurtServer(level, this.damageSources().mobAttack(this), 5.0F);
            }
            return false;
        }
        if (ticks == 54) {
            this.noPhysics = false;
            this.setAttackMode(0);
            this.setDeltaMovement(this.dashFrom.subtract(this.position()).normalize().scale(0.6));
            this.setCurrentAction(Action.FLY);
        }
        return ticks > 77;
    }

    private Vec3 ballPosition(boolean left) {
        Vec3 offset = left ? LEFT_BALL : RIGHT_BALL;
        double x = this.isMirrored() ? -offset.x : offset.x;
        double yaw = Math.toRadians(180.0F + this.yBodyRot);
        return this.position().add(x * Math.cos(yaw) - offset.z * Math.sin(yaw), offset.y, x * Math.sin(yaw) + offset.z * Math.cos(yaw));
    }

    private void throwBall(ServerLevel level, LivingEntity target, boolean left) {
        if (!this.hasBall(left)) {
            return;
        }
        this.entityData.set(left ? DATA_LEFT_BALL : DATA_RIGHT_BALL, false);
        Vec3 from = this.ballPosition(left);
        Vec3 aim = target.position().subtract(from).normalize()
                .add(this.getRandom().nextDouble() * 0.3, this.getRandom().nextDouble() * 0.3 - 0.2, this.getRandom().nextDouble() * 0.3).normalize();
        EnergyBallEntity.launch(level, this, from, aim.scale(EnergyBallEntity.SPEED));
    }

    /** SERVER: a ball hit the ground near her target: a guard with a stone sword rises there. */
    void callGuard(ServerLevel level, Vec3 at) {
        WitherSkeleton guard = EntityType.WITHER_SKELETON.create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
        if (guard == null) {
            return;
        }
        guard.snapTo(at.x, at.y, at.z, this.getYRot(), 0.0F);
        guard.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_SWORD));
        guard.setTarget(this.getFightTarget());
        level.addFreshEntity(guard);
        this.guards.add(guard);
    }

    /** SERVER: her guards vanish when she is knocked out, stops fighting or they stray from her target. */
    private void tickGuards() {
        this.guards.removeIf(guard -> !guard.isAlive());
        LivingEntity target = this.getFightTarget();
        for (WitherSkeleton guard : this.guards) {
            if (this.isKnockedOut() || target == null || target.distanceTo(guard) > 15.0F) {
                breath((ServerLevel) this.level(), guard.position().add(0.0, 1.0, 0.0), 40, 0.4);
                guard.discard();
            } else if (guard.tickCount % 10 == 0) {
                breath((ServerLevel) this.level(), guard.position().add(0.0, 1.0, 0.0), 5, 0.2);
            }
        }
    }

    // ------------------------------------------------------------------ knocked out

    /** SERVER: out of the air she goes, away from {@code from} (1.12.2 {@code setFlightVelocity}). */
    public void knockOut(@Nullable Vec3 from) {
        if (this.isKnockedOut() || this.getMaster() != null) {
            return;
        }
        this.setFightTarget(null);
        Vec3 way = from == null ? Vec3.ZERO : this.position().subtract(from).normalize();
        this.setDeltaMovement(way.x, 0.6, way.z);
        this.setCurrentAction(Action.KNOCK_OUT_FLY);
        this.serverSound("girls.galath.aaa", this.getRandom().nextInt(2), 1.0F);
        this.tickGuards();
    }

    private void tickKnockOut(ServerLevel level, Action action) {
        this.getNavigation().stop();
        switch (action) {
            case KNOCK_OUT_FLY -> {
                if (this.isInLiquid()) {
                    this.setDeltaMovement(0.0, 0.3, 0.0); // 1.12.2 built an obsidian raft; she floats up instead
                } else if (this.onGround() && this.stageTicks > 2 || this.stageTicks > 200) {
                    this.setCurrentAction(Action.KNOCK_OUT_GROUND);
                }
            }
            case KNOCK_OUT_GROUND -> {
                this.setDeltaMovement(this.getDeltaMovement().multiply(0.0, 1.0, 0.0));
                if (this.stageTicks >= GROUND_TICKS) {
                    this.setCurrentAction(Action.KNOCK_OUT_STAND_UP);
                }
            }
            default -> {
                this.setDeltaMovement(this.getDeltaMovement().multiply(0.0, 1.0, 0.0));
                if (this.stageTicks == STAND_UP_LIFT && !this.isYielded()) {
                    this.shockwave(level);
                }
                if (this.stageTicks >= STAND_UP_DONE) {
                    this.setNoGravity(false);
                    this.setCurrentAction(Action.NULL);
                    if (this.isYielded()) {
                        this.speak("galath.dialogue.yield");
                    }
                }
            }
        }
    }

    private void shockwave(ServerLevel level) {
        this.setNoGravity(true);
        this.setDeltaMovement(0.0, 0.4, 0.0);
        for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(2.0), e -> e != this)) {
            if (near instanceof Player player && (player.isCreative() || player.isSpectator())) {
                continue;
            }
            Vec3 way = near.position().subtract(this.position()).normalize();
            near.hurtServer(level, this.damageSources().mobAttack(this), 0.5F);
            near.setDeltaMovement(way.x, 1.0, way.z);
            near.hurtMarked = true;
        }
    }

    // ------------------------------------------------------------------ damage and leaving

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurtServer(level, source, damage);
        }
        if (source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_DROWNING)
                || source.is(DamageTypes.CACTUS) || source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.FLY_INTO_WALL)) {
            return false;
        }
        if (this.isYielded() && this.isKnockedOut() || this.getCurrentAction() == Action.GALATH_DE_SUMMON) {
            return false; // the blows still coming in as she gives up do not kill her
        }
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && this.isAlive() && this.tickCount % 20 != 0) {
            this.serverSound("girls.galath.uuh", this.getRandom().nextInt(7), 1.0F);
        }
        return hurt;
    }

    /**
     * SERVER: beaten, a wild Galath gives in and a tame one returns to the coin. Killing her takes
     * another blow after she gave in, or {@code /kill} and the void.
     */
    @Override
    public void die(DamageSource source) {
        if (!this.level().isClientSide() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (this.getMaster() != null) {
                this.setHealth(1.0F);
                this.dismiss();
                return;
            }
            if (!this.isYielded()) {
                this.setHealth(1.0F);
                this.entityData.set(DATA_YIELDED, true);
                this.yieldTicks = 0;
                this.knockOut(source.getSourcePosition());
                return;
            }
        }
        super.die(source);
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public void onRemoval(RemovalReason reason) {
        super.onRemoval(reason);
        this.bossBar.removeAllPlayers();
        if (reason.shouldDestroy()) {
            this.guards.forEach(Entity::discard);
        }
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        this.bossBar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossBar.removePlayer(player);
    }

    // ------------------------------------------------------------------ actions

    @Override
    public OptionalInt actionLength(Action action) {
        return switch (action) {
            case GALATH_DE_SUMMON -> OptionalInt.of(LEAVE_TICKS);
            case GIVE_COIN -> OptionalInt.of(COIN_TICKS);
            case FLY, SUMMON_SKELETON, ATTACK_SWORD, KNOCK_OUT_FLY, KNOCK_OUT_GROUND, KNOCK_OUT_STAND_UP, CONTROLLED_FLIGHT -> OptionalInt.empty();
            default -> super.actionLength(action);
        };
    }

    @Override
    protected void onActionTick(Action action, int ticks) {
        if (action == Action.GALATH_DE_SUMMON && this.isLastTick(action, ticks)) {
            this.breath(100, 0.6);
            this.discard();
        } else if (action == Action.GIVE_COIN && this.isLastTick(action, ticks)) {
            this.giveCoin();
        }
    }

    /** SERVER: she hands the coin over, is bound to that player and leaves until called. */
    private void giveCoin() {
        Player player = this.befriender == null ? null : this.level().getPlayerByUUID(this.befriender);
        this.befriender = null;
        if (player == null || this.distanceTo(player) > CHAT_RANGE) {
            return; // they left: she keeps waiting
        }
        ItemStack coin = GalathCoinItem.boundTo(new ItemStack(ModItems.GALATH_COIN.get()), player.getUUID());
        if (!player.getInventory().add(coin)) {
            player.drop(coin, false);
        }
        player.sendSystemMessage(Component.translatable("galath.dialogue.coin").withStyle(net.minecraft.ChatFormatting.GRAY));
        this.breath(100, 0.6);
        this.discard();
    }

    private void breath(int count, double spread) {
        if (this.level() instanceof ServerLevel level) {
            breath(level, this.position().add(0.0, 1.0, 0.0), count, spread);
        }
    }

    static void breath(ServerLevel level, Vec3 at, int count, double spread) {
        level.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0F), at.x, at.y, at.z, count, spread, spread, spread, 0.05);
    }

    // ------------------------------------------------------------------ the balls in her hands

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return this.parts;
    }

    private void placeBalls() {
        this.moveBall(this.leftBall, true);
        this.moveBall(this.rightBall, false);
    }

    private void moveBall(BallPart part, boolean left) {
        Vec3 at = this.ballPosition(left);
        part.xo = part.xOld = part.getX();
        part.yo = part.yOld = part.getY();
        part.zo = part.zOld = part.getZ();
        part.setPos(at.x, at.y, at.z);
    }

    private boolean ballIsUp(BallPart part) {
        return this.getCurrentAction() == Action.SUMMON_SKELETON && this.stageTicks >= BALL_START && this.stageTicks <= BALL_THROW
                && this.hasBall(part == this.leftBall);
    }

    /** SERVER: a player put a ball out before she threw it. */
    boolean popBall(ServerLevel level, BallPart part, DamageSource source) {
        if (!this.ballIsUp(part) || !(source.getEntity() instanceof Player)) {
            return false;
        }
        this.entityData.set(part == this.leftBall ? DATA_LEFT_BALL : DATA_RIGHT_BALL, false);
        breath(level, part.position(), 40, 0.1);
        this.serverSound("misc.shatter", 0, 0.7F);
        return true;
    }

    /** SERVER, for tests: hit one of the balls in her hands. */
    public boolean hitBall(ServerLevel level, boolean left, DamageSource source) {
        return this.popBall(level, left ? this.leftBall : this.rightBall, source);
    }

    /** One ball while she charges it: a small target of its own (1.12.2 {@code GalathEnergyBallPart}). */
    public static final class BallPart extends PartEntity<GalathEntity> {
        private BallPart(GalathEntity galath) {
            super(galath);
            this.refreshDimensions();
        }

        @Override
        public EntityDimensions getDimensions(net.minecraft.world.entity.Pose pose) {
            return EntityDimensions.scalable(0.75F, 0.75F);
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

        @Override
        public boolean isPickable() {
            return this.getParent().ballIsUp(this);
        }

        @Override
        public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
            return this.getParent().popBall(level, this, source);
        }

        @Override
        public boolean is(Entity other) {
            return this == other || this.getParent() == other;
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }
    }

    // ------------------------------------------------------------------ saving

    /** A tame Galath lives in the coin: she is not left behind in the world. */
    @Override
    public boolean shouldBeSaved() {
        return this.getMaster() == null && super.shouldBeSaved();
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Yielded", this.isYielded());
        output.putInt("YieldTicks", this.yieldTicks);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.entityData.set(DATA_YIELDED, input.getBooleanOr("Yielded", false));
        this.yieldTicks = input.getIntOr("YieldTicks", 0);
        this.setNoGravity(false);
    }

    // ------------------------------------------------------------------ animation (client)

    private float pitch, pitchO, roll, rollO;

    /** CLIENT: she leans into her movement, up to 50 degrees (1.12.2 {@code getFlightData}). */
    private void tilt() {
        Action action = this.getCurrentAction();
        float wantedPitch = 0.0F, wantedRoll = 0.0F;
        if (action == Action.FLY || action == Action.CONTROLLED_FLIGHT || action == Action.BOOST) {
            double yaw = Math.toRadians(this.yBodyRot);
            double dx = this.getX() - this.xo, dz = this.getZ() - this.zo;
            double ahead = -Math.sin(yaw) * dx + Math.cos(yaw) * dz, side = Math.cos(yaw) * dx + Math.sin(yaw) * dz;
            wantedPitch = -Mth.clamp((float) ahead * 40.0F, -50.0F, 50.0F);
            wantedRoll = Mth.clamp((float) side * 40.0F, -50.0F, 50.0F);
        }
        this.pitchO = this.pitch;
        this.rollO = this.roll;
        this.pitch += (wantedPitch - this.pitch) * 0.25F;
        this.roll += (wantedRoll - this.roll) * 0.25F;
    }

    public float getFlightPitch(float partialTick) {
        return Mth.lerp(partialTick, this.pitchO, this.pitch);
    }

    public float getFlightRoll(float partialTick) {
        return Mth.lerp(partialTick, this.rollO, this.roll);
    }

    /** CLIENT: 1.12.2 hid these: the futa parts (off without its command), what her clothes cover, the coin. */
    @Override
    public List<String> hiddenBones() {
        return this.getCurrentAction() == Action.GIVE_COIN ? COVERED : COVERED_AND_COIN;
    }

    private static final List<String> COVERED = List.of("futaCock", "futaBallLL", "futaBallLR", "nippleR", "nippleL");
    private static final List<String> COVERED_AND_COIN = List.of("futaCock", "futaBallLL", "futaBallLR", "nippleR", "nippleL", "coin");

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<GalathEntity>("eyes", 5, test ->
                test.setAndContinue(this.getCurrentAction().autoBlink && this.getCurrentAction() != Action.GALATH_DE_SUMMON ? BLINK : NONE)));
        controllers.add(new AnimationController<GalathEntity>("movement", 5, test -> {
            if (this.getCurrentAction() != Action.NULL) {
                return test.setAndContinue(NONE);
            }
            if (!this.onGround()) {
                return test.setAndContinue(AIRBORNE);
            }
            double dx = this.getX() - this.xo, dz = this.getZ() - this.zo;
            double speed = Math.sqrt(dx * dx + dz * dz);
            return test.setAndContinue(speed < 0.01 ? IDLE : speed > 0.2 ? RUN : WALK);
        }));
        controllers.add(this.withKeyframes(new AnimationController<GalathEntity>("action", 2, test -> {
            Action action = this.getCurrentAction();
            AnimTable.Anim anim = this.anim(action);
            test.controller().setTransitionTicks(action.transitionTick);
            test.controller().setAnimationSpeed(action == Action.KNOCK_OUT_FLY ? 1.5F : 1.0F);
            return test.setAndContinue(anim == null ? NONE : anim.raw());
        })));
    }

    @Override
    protected void onKeyframe(String event) {
        switch (event) {
            case "lightcharge", "boostSound" -> {
                this.randomSound("girls.galath.lightcharge");
                if ("boostSound".equals(event)) {
                    this.randomSound("misc.flap");
                }
            }
            case "strongcharge" -> this.randomSound("girls.galath.strongcharge");
            case "hmph" -> this.randomSound("girls.galath.hmph");
            case "flap", "flapControlled" -> this.randomSound("misc.flap");
            case "clap" -> this.randomSound("misc.clap");
            case "energysound" -> this.sound("misc.beew", 1);
            case "energy2" -> this.sound("misc.beew", 2);
            case "tpSound" -> this.sound("misc.weoweo", 2);
            case "dialog5" -> this.sound("girls.galath.dialog", 5);
            default -> {
            }
        }
    }
}
