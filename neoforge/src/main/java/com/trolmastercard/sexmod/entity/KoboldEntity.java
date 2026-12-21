package com.trolmastercard.sexmod.entity;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.trolmastercard.sexmod.custom.GirlDesign;
import com.trolmastercard.sexmod.item.DragonStaffItem;
import com.trolmastercard.sexmod.registry.ModSounds;
import com.trolmastercard.sexmod.tribe.Tribe;
import com.trolmastercard.sexmod.tribe.TribeTask;
import com.trolmastercard.sexmod.tribe.Tribes;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Kobolds: small dragon folk that live in tribes ({@link Tribe}). Wild tribes roam, fell trees and
 * camp at night; one that a player claimed with a Dragon Staff follows them and works for them.
 * <p>
 * Kobolds have no scenes, always wear leather and lay no eggs for players (see
 * CONTENT-EXCLUSIONS.md).
 */
public class KoboldEntity extends BaseGirlEntity {
    public static final String ANIMATION_FILE = "kobold/kobold";
    public static final String FOLLOW_ME = "tribe_follow", STAY = "tribe_stay", BAG = "tribe_bag";

    public static final int WORK_TICKS = 100, WORK_HIT = 24, ATTACK_TICKS = 85, ATTACK_HIT = 32;
    public static final float ATTACK_DAMAGE = 5.0F;
    public static final double ATTACK_RANGE = 2.0;
    private static final int REST_TICKS = 100;
    private static final String[] NAMES = {"Vags", "Snis", "Suk", "Snok", "Orpu", "Dovni", "Ahza", "Zarbu", "Rupli", "Kagri", "Nud", "Gox",
            "Vum", "Snek", "Aglo", "Givlu", "Gukle", "Vutu", "Evni", "Kakla", "Tuks", "Nev", "Kugs", "Sneks", "Vihli", "Snuppu", "Sogi", "Guldo",
            "Durbi", "Hikbu", "Guv", "San", "Ken", "Nern", "Zogni", "Ahze", "Snoblo", "Snoggi", "Nutro", "Vekda", "Morn", "Snogs", "Teg", "Tigs",
            "Rokko", "Oblu", "Tihzi", "Mohru", "Sahsu", "Mahlu"};

    private static final int LEADER = 1, FOLLOWING = 2, ARMED = 4;
    private static final EntityDataAccessor<Integer> DATA_FLAGS = SynchedEntityData.defineId(KoboldEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> DATA_TRIBE_NAME = SynchedEntityData.defineId(KoboldEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<ItemStack> DATA_TOOL = SynchedEntityData.defineId(KoboldEntity.class, EntityDataSerializers.ITEM_STACK);

    /** Set by the client entry point; opens the naming screen. Never called on a dedicated server. */
    public static Consumer<KoboldEntity> openClaimScreen = kobold -> {};

    private static final AnimTable ANIMS = new AnimTable("kobold")
            .once(Action.ATTACK, "attack")
            .once(Action.MINE, "fall_tree")
            .loop(Action.SIT, "sit")
            .loop(Action.SLEEP, "sleep");
    private static final RawAnimation IDLE = ANIMS.looping("idle"), IDLE_ARMED = ANIMS.looping("idle_armed"), WALK = ANIMS.looping("walk"),
            RUN = ANIMS.looping("run"), RUN_ARMED = ANIMS.looping("run_armed"), CROUCH = ANIMS.looping("crouch_idle"),
            CROUCH_WALK = ANIMS.looping("crouch_walk"), AIRBORNE = ANIMS.looping("fly"), BLINK = ANIMS.looping("blink"), NONE = ANIMS.looping("null");

    /** SERVER. Null until she first ticks, unless she was spawned with her tribe. */
    private @Nullable UUID tribeId;
    private boolean joined;
    /** SERVER: what she digs up; 1.12.2's 27 slots. */
    private final SimpleContainer bag = new SimpleContainer(27) {
        @Override
        public boolean stillValid(Player player) {
            return KoboldEntity.this.isAlive() && player.getUUID().equals(KoboldEntity.this.getMaster())
                    && KoboldEntity.this.distanceToSqr(player) <= INTERACT_RANGE * INTERACT_RANGE;
        }
    };
    /** SERVER: the bed she sleeps in or walks to. */
    private @Nullable BlockPos bedFoot;
    private @Nullable BlockPos workTarget;
    private @Nullable LivingEntity attackTarget;

    public KoboldEntity(EntityType<? extends KoboldEntity> type, Level level) {
        super(type, level);
        if (!level.isClientSide()) {
            this.setVariant(KoboldLook.random(this.getRandom()).pack32());
            this.dress();
        }
    }

    public static AttributeSupplier.Builder createKoboldAttributes() {
        return createAttributes().add(Attributes.MAX_HEALTH, 10.0).add(Attributes.MOVEMENT_SPEED, 0.5);
    }

    private void dress() {
        for (EquipmentSlot slot : GoblinEntity.CLOTHES) {
            this.setItemSlot(slot, GoblinEntity.leather(slot));
            this.setDropChance(slot, 0.0F);
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_FLAGS, 0);
        builder.define(DATA_TRIBE_NAME, "");
        builder.define(DATA_TOOL, ItemStack.EMPTY);
    }

    @Override
    public String animationFile() {
        return ANIMATION_FILE;
    }

    @Override
    public @Nullable String animationFor(Action action) {
        AnimTable.Anim anim = ANIMS.get(action);
        return anim == null ? null : anim.name();
    }

    // ------------------------------------------------------------------ the tribe

    /** SERVER: spawn her as a member of tribe {@code id}; call before she joins the level. */
    public void founding(UUID id, int color, boolean leader) {
        this.tribeId = id;
        KoboldLook look = this.getLook().withBody(color);
        this.setVariant((leader ? look.withSize(KoboldLook.MAX_SIZE) : look).pack32());
        this.setFlag(LEADER, leader);
    }

    /** SERVER. */
    public UUID getTribeId() {
        if (this.tribeId == null) {
            this.tribeId = UUID.randomUUID();
        }
        return this.tribeId;
    }

    /** SERVER: her tribe, or null on the client, before her first tick and once she is dead. */
    public @Nullable Tribe getTribe() {
        return this.joined && this.level() instanceof ServerLevel level ? Tribes.of(level).get(this.getTribeId()) : null;
    }

    public String getTribeName() {
        return this.entityData.get(DATA_TRIBE_NAME);
    }

    /** Copies what clients and saves need from her tribe. */
    public void syncTribe(Tribe tribe) {
        this.setMaster(tribe.master());
        this.entityData.set(DATA_TRIBE_NAME, tribe.name());
        this.setFlag(LEADER, tribe.isLeader(this));
        this.setFlag(FOLLOWING, tribe.isFollowing());
        this.setFlag(ARMED, !tribe.enemies().isEmpty());
        if (this.getLook().body() != tribe.color()) {
            this.setVariant(this.getLook().withBody(tribe.color()).pack32());
        }
    }

    private void joinTribe(ServerLevel level) {
        this.joined = true;
        Tribe tribe = Tribes.of(level).join(this);
        if (!this.hasCustomName()) {
            this.setCustomName(Component.literal(NAMES[this.getRandom().nextInt(NAMES.length)]).withStyle(KoboldLook.chatColor(tribe.color())));
        }
        this.syncTribe(tribe);
    }

    private boolean flag(int flag) {
        return (this.entityData.get(DATA_FLAGS) & flag) != 0;
    }

    private void setFlag(int flag, boolean on) {
        int flags = this.entityData.get(DATA_FLAGS);
        this.entityData.set(DATA_FLAGS, on ? flags | flag : flags & ~flag);
    }

    public boolean isLeader() {
        return this.flag(LEADER);
    }

    /** SERVER: whether her saved data says she led her tribe. */
    public boolean wantsToLead() {
        return this.flag(LEADER);
    }

    public boolean isFollowing() {
        return this.flag(FOLLOWING);
    }

    @Override
    public boolean wearsParts() {
        return false;
    }

    @Override
    public GirlDesign getDesign() {
        return new GirlDesign(this.getLook().pack32(), List.of());
    }

    /** Her colour is her tribe's and her size shows her rank, so both stay. */
    @Override
    public void applyDesign(GirlDesign design) {
        KoboldLook look = this.getLook();
        this.entityData.set(DATA_VARIANT, KoboldLook.unpack(design.look()).withBody(look.body()).withSize(look.size()).pack32());
    }

    public KoboldLook getLook() {
        return KoboldLook.unpack(this.getVariant());
    }

    @Override
    public float renderScale(float partialTick) {
        return this.getLook().scale();
    }

    @Override
    protected float voicePitch() {
        return this.getLook().pitch();
    }

    @Override
    public ItemStack shownItem() {
        return this.flag(ARMED) && this.getCurrentAction() != Action.MINE ? new ItemStack(Items.IRON_SWORD) : this.entityData.get(DATA_TOOL);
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
    protected boolean canBeDowned() {
        return false;
    }

    /** Her master can always talk to her, whatever she is doing; nobody else can. */
    @Override
    public @Nullable Component refusalFor(Player player) {
        if (this.getMaster() == null) {
            return Component.translatable("message.sexmod.kobold_wild");
        }
        if (!player.getUUID().equals(this.getMaster())) {
            return Component.translatable("message.sexmod.not_your_girl", this.getDisplayName());
        }
        return this.distanceToSqr(player) > INTERACT_RANGE * INTERACT_RANGE ? Component.translatable("message.sexmod.too_far") : null;
    }

    @Override
    protected List<GirlOption> sceneOptions(Player player) {
        return player.getUUID().equals(this.getMaster())
                ? List.of(new GirlOption(this.isFollowing() ? STAY : FOLLOW_ME, List.of(), false), new GirlOption(BAG, List.of(), false)) : List.of();
    }

    @Override
    protected void startOption(ServerPlayer player, GirlOption option) {
        Tribe tribe = this.getTribe();
        if (tribe == null) {
            return;
        }
        switch (option.id()) {
            case FOLLOW_ME -> {
                tribe.setFollowing(player.level(), true);
                this.voice("yep");
            }
            case STAY -> {
                tribe.setFollowing(player.level(), false);
                this.voice("yep");
            }
            case BAG -> this.openBag(player);
            default -> {
            }
        }
    }

    private void openBag(ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> ChestMenu.threeRows(id, inventory, this.bag), this.getDisplayName()));
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (DragonStaffItem.isHeldBy(player)) {
            if (this.getMaster() == null) {
                if (this.level().isClientSide()) {
                    openClaimScreen.accept(this);
                }
                return InteractionResult.SUCCESS;
            }
            if (this.refusalFor(player) == null) {
                if (player instanceof ServerPlayer serverPlayer) {
                    this.openBag(serverPlayer);
                }
                return InteractionResult.SUCCESS;
            }
        }
        if (!this.level().isClientSide()) {
            this.voice(player.getUUID().equals(this.getMaster()) ? "master" : "giggle");
        }
        return super.mobInteract(player, hand);
    }

    /** SERVER: a random line of {@code girls.kobold.<line>}. */
    public void voice(String line) {
        SoundEvent sound = ModSounds.random("girls.kobold." + line, this.getRandom());
        if (sound != null) {
            this.level().playSound(null, this.getX(), this.getY(), this.getZ(), sound, SoundSource.NEUTRAL, 1.0F, this.voicePitch());
        }
    }

    /** SERVER: a line in the chat of everyone near her. */
    public void announce(String key) {
        this.speak(key);
        this.voice("giggle");
    }

    // ------------------------------------------------------------------ work

    public SimpleContainer getBag() {
        return this.bag;
    }

    public boolean hasRoom() {
        for (int slot = 0; slot < this.bag.getContainerSize(); slot++) {
            if (this.bag.getItem(slot).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** SERVER: into her bag; what does not fit falls to the ground. */
    public void store(ItemStack stack) {
        ItemStack rest = this.bag.addItem(stack);
        if (!rest.isEmpty() && this.level() instanceof ServerLevel level) {
            this.spawnAtLocation(level, rest);
        }
    }

    public boolean canWork() {
        return this.isAlive() && this.hasRoom() && (this.getCurrentAction() == Action.NULL || this.isResting());
    }

    public boolean isWorking() {
        return this.getCurrentAction() == Action.MINE;
    }

    /** SERVER: one swing at {@code target}. */
    void work(TribeTask task, BlockPos target) {
        this.workTarget = target;
        this.entityData.set(DATA_TOOL, new ItemStack(task.type == TribeTask.Type.FELL ? Items.IRON_AXE : Items.IRON_PICKAXE));
        this.setCurrentAction(Action.MINE);
    }

    public void stopWorking() {
        this.workTarget = null;
        this.entityData.set(DATA_TOOL, ItemStack.EMPTY);
        if (this.isWorking()) {
            this.setCurrentAction(Action.NULL);
        }
    }

    void attack(LivingEntity target) {
        this.attackTarget = target;
        this.setCurrentAction(Action.ATTACK);
    }

    @Override
    public OptionalInt actionLength(Action action) {
        return switch (action) {
            case MINE -> OptionalInt.of(WORK_TICKS);
            case ATTACK -> OptionalInt.of(ATTACK_TICKS);
            case SIT, SLEEP -> OptionalInt.empty();
            default -> super.actionLength(action);
        };
    }

    @Override
    protected void onActionTick(Action action, int ticks) {
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        if (action == Action.MINE && ticks == WORK_HIT) {
            Tribe tribe = this.getTribe();
            TribeTask task = tribe == null ? null : tribe.taskOf(this);
            if (task != null && this.workTarget != null) {
                task.strike(level, this, this.workTarget);
            }
        } else if (action == Action.ATTACK && ticks == ATTACK_HIT) {
            LivingEntity target = this.attackTarget;
            if (target != null && target.isAlive() && this.distanceTo(target) <= ATTACK_RANGE + 1.0) {
                target.hurtServer(level, this.damageSources().mobAttack(this), ATTACK_DAMAGE);
            }
        }
    }

    // ------------------------------------------------------------------ rest

    public boolean isResting() {
        return this.getCurrentAction() == Action.SLEEP || this.getCurrentAction() == Action.SIT;
    }

    public @Nullable BlockPos getBedFoot() {
        return this.bedFoot;
    }

    public @Nullable BlockPos getBedHead() {
        if (this.bedFoot == null) {
            return null;
        }
        BlockState state = this.level().getBlockState(this.bedFoot);
        return state.getBlock() instanceof BedBlock ? this.bedFoot.relative(state.getValue(BedBlock.FACING)) : null;
    }

    void setBedFoot(@Nullable BlockPos bed) {
        this.bedFoot = bed;
    }

    /** SERVER. */
    void getUp() {
        this.bedFoot = null;
        if (this.isResting()) {
            this.setCurrentAction(Action.NULL);
        }
    }

    // ------------------------------------------------------------------ ticking and damage

    @Override
    public void tick() {
        if (this.level() instanceof ServerLevel level && this.isAlive() && !this.joined) {
            this.joinTribe(level);
        }
        super.tick();
    }

    /** 1.12.2: 2 health every five seconds outside of a fight. */
    @Override
    protected void regenerate(ServerLevel level) {
        if (this.tickCount % REST_TICKS == 0 && !this.flag(ARMED) && this.getHealth() < this.getMaxHealth()) {
            this.heal(2.0F);
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (source.is(DamageTypes.IN_WALL)) { // sand came down on her while she was digging
            this.setPos(this.getX(), this.getY() + 1.0, this.getZ());
            return false;
        }
        boolean hurt = super.hurtServer(level, source, damage);
        Tribe tribe = this.getTribe();
        if (hurt && tribe != null && source.getEntity() instanceof LivingEntity attacker) {
            tribe.attackedBy(level, attacker);
        }
        if (hurt) {
            this.getUp();
        }
        return hurt;
    }

    @Override
    public void die(DamageSource source) {
        if (this.level() instanceof ServerLevel level && !this.isRemoved() && !this.dead) {
            this.bag.removeAllItems().forEach(stack -> this.spawnAtLocation(level, stack));
            Tribe tribe = this.getTribe();
            if (tribe != null) {
                tribe.tellMaster(level, Component.translatable("message.sexmod.kobold_perished", this.getDisplayName()).withStyle(ChatFormatting.RED));
                tribe.lose(level, this);
            }
        }
        super.die(source);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (this.level() instanceof ServerLevel level && (reason.shouldDestroy() || reason == RemovalReason.CHANGED_DIMENSION)) {
            Tribe tribe = this.getTribe();
            if (tribe != null) {
                tribe.lose(level, this);
            }
        }
        super.remove(reason);
    }

    /** A tribe belongs to one dimension. */
    @Override
    public boolean canUsePortal(boolean ignorePassenger) {
        return false;
    }

    // ------------------------------------------------------------------ AI, animations, saving

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new KoboldGoal(this));
        if (this.getNavigation() instanceof GroundPathNavigation ground) {
            ground.setCanOpenDoors(true);
            this.goalSelector.addGoal(2, new OpenDoorGoal(this, true));
        }
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F) {
            @Override
            public boolean canUse() {
                return (KoboldEntity.this.getCurrentAction() == Action.NULL || KoboldEntity.this.getCurrentAction() == Action.SIT) && super.canUse();
            }
        });
    }

    @Override
    protected void onKeyframe(String event) {
        if ("haa".equals(event)) {
            this.randomSound("girls.kobold.haa");
        }
    }

    /** A block right above her head makes her duck. */
    private boolean isUnderLowCeiling() {
        BlockPos above = BlockPos.containing(this.getX(), this.getY() + 1.1, this.getZ());
        return !this.level().getBlockState(above).getCollisionShape(this.level(), above).isEmpty();
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<KoboldEntity>("eyes", 5, test ->
                test.setAndContinue(this.getCurrentAction() != Action.SLEEP ? BLINK : NONE)));
        controllers.add(new AnimationController<KoboldEntity>("movement", 5, test -> {
            if (this.getCurrentAction() != Action.NULL) {
                return test.setAndContinue(NONE);
            }
            double dx = this.getX() - this.xo, dz = this.getZ() - this.zo, speed = Mth.sqrt((float) (dx * dx + dz * dz));
            boolean still = speed < 0.01, armed = this.flag(ARMED);
            if (this.isUnderLowCeiling()) {
                return test.setAndContinue(still ? CROUCH : CROUCH_WALK);
            }
            if (!this.onGround() && !this.isInWater()) {
                return test.setAndContinue(AIRBORNE);
            }
            if (still) {
                return test.setAndContinue(armed ? IDLE_ARMED : IDLE);
            }
            return test.setAndContinue(speed < 0.13 ? WALK : armed ? RUN_ARMED : RUN);
        }));
        controllers.add(this.withKeyframes(new AnimationController<KoboldEntity>("action", 2, test -> {
            Action action = this.getCurrentAction();
            AnimTable.Anim anim = ANIMS.get(action);
            test.controller().setTransitionTicks(action.transitionTick);
            return test.setAndContinue(anim == null ? NONE : anim.raw());
        })));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Look", this.getVariant());
        output.store("Tribe", UUIDUtil.CODEC, this.getTribeId());
        output.putString("TribeName", this.getTribeName());
        output.putBoolean("Leader", this.isLeader());
        this.bag.storeAsItemList(output.list("Bag", ItemStack.CODEC));
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        input.getInt("Look").ifPresent(look -> this.setVariant(KoboldLook.unpack(look).pack32()));
        this.tribeId = input.read("Tribe", UUIDUtil.CODEC).orElse(this.tribeId);
        this.entityData.set(DATA_TRIBE_NAME, input.getStringOr("TribeName", ""));
        this.setFlag(LEADER, input.getBooleanOr("Leader", false));
        this.bag.fromItemList(input.listOrEmpty("Bag", ItemStack.CODEC));
    }
}
