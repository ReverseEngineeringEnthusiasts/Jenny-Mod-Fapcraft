package com.trolmastercard.sexmod.entity;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.trolmastercard.sexmod.custom.GirlDesign;
import com.trolmastercard.sexmod.registry.ModEntities;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Goblins: a queen on her throne who sends thieves after gold, her two guards, and goblins that ride
 * on a player's shoulder and can be thrown.
 * <p>
 * Goblins have no scenes (see CONTENT-EXCLUSIONS.md). A caught thief gives the item back and that is
 * all; where 1.12.2's queen handed out guards after a scene, she takes a block of gold here.
 */
public class GoblinEntity extends BaseGirlEntity {
    public static final String ANIMATION_FILE = "goblin/goblin";
    public static final String PICK_UP = "pickup", THROW = "throw", PUT_DOWN = "putdown", TRIBUTE = "tribute";

    /** 1.12.2: a theft every 32000 ticks, the first one 480 ticks after the queen appears. */
    public static final int ROB_INTERVAL = 32000, FIRST_ROB = 31520;
    public static final double ROB_RANGE = 100.0, CATCH_RANGE = 3.5;
    private static final int PICK_UP_TICKS = 45, THROW_TICKS = 15, STAND_UP_TICKS = 37, VANISH_TICKS = 20, LYING_TICKS = 30;
    private static final double THROW_SPEED = 1.5;
    private static final int GUARDS = 2, GUARD_CHECK = 100;
    /** Guard posts relative to the queen, x to her side and z in front of her. */
    private static final Vec3[] GUARD_POSTS = {new Vec3(1.0, -1.0, 3.0), new Vec3(-1.0, -1.0, 3.0)};
    public static final int LEATHER = 0x6B4A2F;

    /** 1.12.2's {@code GOLD_ITEMS}: what a thief goes for. */
    private static final Set<Item> GOLD = Set.of(Items.GOLDEN_HOE, Items.GOLDEN_HORSE_ARMOR, Items.GOLD_INGOT, Items.GOLDEN_APPLE,
            Items.GOLDEN_AXE, Items.GOLDEN_SHOVEL, Items.GOLDEN_PICKAXE, Items.GOLDEN_SWORD, Items.GOLDEN_CARROT, Items.GOLDEN_BOOTS,
            Items.GOLDEN_CHESTPLATE, Items.GOLDEN_HELMET, Items.GOLDEN_LEGGINGS, Items.GOLD_NUGGET, Items.GOLD_BLOCK, Items.GOLD_ORE,
            Items.DEEPSLATE_GOLD_ORE, Items.RAW_GOLD, Items.RAW_GOLD_BLOCK);

    /** What she is; decides what she does and what can be done with her. */
    public enum Role { FREE, QUEEN, GUARD, THIEF }

    private static final EntityDataAccessor<Integer> DATA_ROLE = SynchedEntityData.defineId(GoblinEntity.class, EntityDataSerializers.INT);
    /** Entity id of the player carrying or throwing her, or -1. */
    private static final EntityDataAccessor<Integer> DATA_CARRIER = SynchedEntityData.defineId(GoblinEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<ItemStack> DATA_STOLEN = SynchedEntityData.defineId(GoblinEntity.class, EntityDataSerializers.ITEM_STACK);

    private static final AnimTable ANIMS = new AnimTable("goblin")
            .loop(Action.SIT, "sit")
            .loop(Action.DOWNED, "sit")
            .once(Action.PICK_UP, "pick_up_3person")
            .loop(Action.SHOULDER_IDLE, "shoulder_idle")
            .once(Action.START_THROWING, "throw_3person")
            .once(Action.THROWN, "thrown")
            .once(Action.STAND_UP, "stand_up")
            .once(Action.CATCH, "catch_3person");
    private static final RawAnimation IDLE = ANIMS.looping("idle"), WALK = ANIMS.looping("walk"), RUN = ANIMS.looping("running"),
            AIRBORNE = ANIMS.looping("fly"), BLINK = ANIMS.looping("blink"), NONE = ANIMS.looping("null");

    /** SERVER, queen: her seat. */
    private @Nullable Vec3 throne;
    private float throneYaw;
    private int robTicks = FIRST_ROB;
    /** SERVER, guard: where she stands. */
    private @Nullable Vec3 post;
    private int groundTicks;
    /** BOTH sides: ticks into {@link Action#VANISH}. */
    private int vanishTicks;

    public GoblinEntity(EntityType<? extends GoblinEntity> type, Level level) {
        super(type, level);
        if (!level.isClientSide()) {
            this.setVariant(GoblinLook.random(this.getRandom()).pack());
            this.dress();
        }
    }

    static final List<EquipmentSlot> CLOTHES = List.of(EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    /** What goblins and kobolds wear in {@code slot}, one of {@link #CLOTHES}; empty elsewhere. */
    public static ItemStack leather(EquipmentSlot slot) {
        ItemStack stack = switch (slot) {
            case CHEST -> new ItemStack(Items.LEATHER_CHESTPLATE);
            case LEGS -> new ItemStack(Items.LEATHER_LEGGINGS);
            case FEET -> new ItemStack(Items.LEATHER_BOOTS);
            default -> ItemStack.EMPTY;
        };
        if (!stack.isEmpty()) {
            stack.set(DataComponents.DYED_COLOR, new DyedItemColor(LEATHER));
        }
        return stack;
    }

    /** 1.12.2's goblins wore nothing by default; here they always wear leather. */
    private void dress() {
        for (EquipmentSlot slot : CLOTHES) {
            this.setItemSlot(slot, leather(slot));
            this.setDropChance(slot, 0.0F);
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ROLE, Role.FREE.ordinal());
        builder.define(DATA_CARRIER, -1);
        builder.define(DATA_STOLEN, ItemStack.EMPTY);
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

    // ------------------------------------------------------------------ state

    public Role getRole() {
        return Role.values()[Mth.clamp(this.entityData.get(DATA_ROLE), 0, Role.values().length - 1)];
    }

    private void setRole(Role role) {
        this.entityData.set(DATA_ROLE, role.ordinal());
    }

    @Override
    public boolean wearsParts() {
        return false;
    }

    @Override
    public GirlDesign getDesign() {
        return new GirlDesign(this.getLook().pack(), List.of());
    }

    @Override
    public void applyDesign(GirlDesign design) {
        this.entityData.set(DATA_VARIANT, GoblinLook.unpack(design.look()).pack());
    }

    public GoblinLook getLook() {
        return GoblinLook.unpack(this.getVariant());
    }

    public ItemStack getStolen() {
        return this.entityData.get(DATA_STOLEN);
    }

    public @Nullable Player getCarrier() {
        int id = this.entityData.get(DATA_CARRIER);
        return id != -1 && this.level().getEntity(id) instanceof Player player ? player : null;
    }

    private void setCarrier(@Nullable Player player) {
        this.entityData.set(DATA_CARRIER, player == null ? -1 : player.getId());
    }

    /** She is on someone's shoulder, or on her way there or off it. */
    public boolean isCarried() {
        return this.entityData.get(DATA_CARRIER) != -1;
    }

    @Override
    public @Nullable Player attachedTo() {
        return this.getCarrier();
    }

    /** The goblin {@code player} carries, on either side. */
    public static @Nullable GoblinEntity carriedBy(Player player) {
        for (GoblinEntity goblin : player.level().getEntitiesOfClass(GoblinEntity.class, player.getBoundingBox().inflate(8.0))) {
            if (goblin.getCarrier() == player) {
                return goblin;
            }
        }
        return null;
    }

    /** The player is part of her rig while she climbs up. */
    @Override
    public @Nullable Player riggedPlayer() {
        return switch (this.getCurrentAction()) {
            case PICK_UP -> this.getCarrier();
            case CATCH -> this.getPartner();
            default -> null;
        };
    }

    /** She shows what she stole. */
    @Override
    public ItemStack shownItem() {
        return this.getStolen();
    }

    @Override
    public float renderScale(float partialTick) {
        return this.getCurrentAction() == Action.VANISH ? Mth.clamp(1.0F - (this.vanishTicks + partialTick) / VANISH_TICKS, 0.0F, 1.0F) : 1.0F;
    }

    // ------------------------------------------------------------------ the queen and her clan

    /** SERVER: makes her the queen sitting at {@code seat}. */
    public void enthrone(Vec3 seat, float yaw) {
        this.setRole(Role.QUEEN);
        this.throne = seat;
        this.throneYaw = yaw;
        this.sitOnThrone();
    }

    public @Nullable Vec3 getThrone() {
        return this.throne;
    }

    public void setRobTicks(int ticks) {
        this.robTicks = ticks;
    }

    private void sitOnThrone() {
        if (this.throne == null) {
            return;
        }
        this.setNoGravity(true);
        this.setDeltaMovement(Vec3.ZERO);
        if (this.distanceToSqr(this.throne) > 1.0E-4) {
            this.setPos(this.throne);
        }
        this.setYRot(this.throneYaw);
        this.setYBodyRot(this.throneYaw);
        if (this.getCurrentAction() != Action.SIT) {
            this.setCurrentAction(Action.SIT);
        }
    }

    private void tickQueen(ServerLevel level) {
        this.sitOnThrone();
        if (this.throne != null && this.tickCount % GUARD_CHECK == 1) {
            this.postGuards(level);
        }
        if (++this.robTicks >= ROB_INTERVAL && this.tickCount % 20 == 0 && this.rob(level)) {
            this.robTicks = 0;
        }
    }

    public List<GoblinEntity> guards() {
        return this.level().getEntitiesOfClass(GoblinEntity.class, this.getBoundingBox().inflate(12.0),
                goblin -> goblin.getRole() == Role.GUARD && goblin.isAlive());
    }

    private void postGuards(ServerLevel level) {
        AABB area = this.getBoundingBox().inflate(12.0);
        if (!level.hasChunksAt(Mth.floor(area.minX), Mth.floor(area.minZ), Mth.floor(area.maxX), Mth.floor(area.maxZ))) {
            return; // a guard could be in a chunk that is not loaded
        }
        List<GoblinEntity> guards = this.guards();
        for (int i = 0; i < GUARDS; i++) {
            Vec3 spot = this.throne.add(GUARD_POSTS[i].yRot(-this.throneYaw * Mth.DEG_TO_RAD));
            if (guards.stream().noneMatch(guard -> guard.post != null && guard.post.distanceToSqr(spot) < 0.25)) {
                GoblinEntity guard = this.clanMember(level, spot, this.throneYaw);
                if (guard != null) {
                    guard.setRole(Role.GUARD);
                    guard.post = spot;
                    level.addFreshEntity(guard);
                }
            }
        }
    }

    private @Nullable GoblinEntity clanMember(ServerLevel level, Vec3 spot, float yaw) {
        GoblinEntity goblin = ModEntities.GOBLIN.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        if (goblin != null) {
            goblin.setVariant(goblin.getLook().withSkin(this.getLook().skinColor()).pack());
            goblin.snapTo(spot.x, spot.y, spot.z, yaw, 0.0F);
            goblin.setYHeadRot(yaw);
            goblin.setYBodyRot(yaw);
        }
        return goblin;
    }

    /** One of her goblins takes a random gold item from the nearest player and runs. */
    private boolean rob(ServerLevel level) {
        Player player = level.getNearestPlayer(this.getX(), this.getY(), this.getZ(), ROB_RANGE * 2.0, false);
        if (player == null || player.isSpectator() || !player.onGround() || player.isPassenger()) {
            return false;
        }
        double dx = player.getX() - this.getX(), dz = player.getZ() - this.getZ();
        if (dx * dx + dz * dz > ROB_RANGE * ROB_RANGE) {
            return false;
        }
        Inventory inventory = player.getInventory();
        List<Integer> slots = new ArrayList<>();
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            if (GOLD.contains(inventory.getItem(slot).getItem())) {
                slots.add(slot);
            }
        }
        if (slots.isEmpty()) {
            return false;
        }
        int slot = slots.get(this.getRandom().nextInt(slots.size()));
        GoblinEntity thief = this.clanMember(level, player.position(), player.getYRot());
        if (thief == null) {
            return false;
        }
        ItemStack loot = inventory.removeItemNoUpdate(slot);
        thief.runWith(loot);
        level.addFreshEntity(thief);
        player.sendSystemMessage(thief.chatLine(Component.translatable("goblin.dialogue.stole", loot.getHoverName())));
        return true;
    }

    /** SERVER: makes her a thief running off with {@code loot}. */
    public void runWith(ItemStack loot) {
        this.setRole(Role.THIEF);
        this.entityData.set(DATA_STOLEN, loot);
        this.setCurrentAction(Action.RUN);
    }

    private void dropStolen(ServerLevel level) {
        ItemStack stolen = this.getStolen();
        if (!stolen.isEmpty()) {
            this.entityData.set(DATA_STOLEN, ItemStack.EMPTY);
            this.spawnAtLocation(level, stolen);
        }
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
        if (this.getRole() == Role.GUARD) {
            return Component.translatable("message.sexmod.goblin_guard");
        }
        if (this.getCurrentAction() == Action.SHOULDER_IDLE) {
            return this.getCarrier() == player ? null : Component.translatable("message.sexmod.busy", this.getDisplayName());
        }
        return super.refusalFor(player);
    }

    @Override
    protected List<GirlOption> sceneOptions(Player player) {
        if (this.isInScene()) {
            return List.of();
        }
        if (this.getRole() == Role.QUEEN) {
            return List.of(new GirlOption(TRIBUTE, List.of(stack(Items.GOLD_BLOCK, 1)), false));
        }
        if (this.getCurrentAction() == Action.SHOULDER_IDLE) {
            return this.getCarrier() == player
                    ? List.of(new GirlOption(THROW, List.of(), false), new GirlOption(PUT_DOWN, List.of(), false)) : List.of();
        }
        return this.getRole() == Role.FREE && !this.isCarried() ? List.of(new GirlOption(PICK_UP, List.of(), false)) : List.of();
    }

    @Override
    protected void startOption(ServerPlayer player, GirlOption option) {
        switch (option.id()) {
            case PICK_UP -> {
                if (carriedBy(player) != null) {
                    player.sendOverlayMessage(Component.translatable("message.sexmod.goblin_already"));
                } else if (!player.isPassenger()) {
                    this.setMaster(player.getUUID()); // picking her up tames her, as in 1.12.2
                    this.setCarrier(player);
                    this.setCurrentAction(Action.PICK_UP);
                }
            }
            case THROW -> this.setCurrentAction(Action.START_THROWING);
            case PUT_DOWN -> this.putDown();
            case TRIBUTE -> this.takeTribute(player);
            default -> {
            }
        }
    }

    /** Gold keeps her thieves at home for a while, and one of her guards goes with the giver. */
    private void takeTribute(ServerPlayer player) {
        this.robTicks = 0;
        this.sitOnThrone();
        GoblinEntity guard = this.guards().stream().findFirst().orElse(null);
        if (guard == null) {
            this.speak("goblin.dialogue.tribute");
            return;
        }
        this.speak("goblin.dialogue.tribute_guard");
        guard.setRole(Role.FREE);
        guard.post = null;
        guard.setMaster(player.getUUID());
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (this.getRole() != Role.THIEF) {
            return super.mobInteract(player, hand);
        }
        if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer serverPlayer) {
            this.tryCatch(serverPlayer);
        }
        return hand == InteractionHand.MAIN_HAND ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    /** SERVER: grab the thief, if she is close enough. */
    public void tryCatch(ServerPlayer player) {
        if (this.getCurrentAction() != Action.RUN || this.isInScene() || player.isPassenger()) {
            return;
        }
        if (this.distanceToSqr(player) > CATCH_RANGE * CATCH_RANGE) {
            player.sendOverlayMessage(Component.translatable("message.sexmod.goblin_closer"));
            return;
        }
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        // The rig holds the goblin in front of a player who looks the way she is turned, so both take
        // the player's place and direction. beginScene turns her from her position to the partner.
        Vec3 spot = player.position();
        float yaw = player.getYRot();
        this.setPos(spot.subtract(Vec3.directionFromRotation(0.0F, yaw).scale(0.5)));
        this.beginScene(player, Action.CATCH);
        this.setPos(spot);
        this.turnPartner(0.0F, 0.0F);
        player.sendOverlayMessage(Component.translatable("message.sexmod.goblin_caught"));
    }

    /** SERVER: the catcher gets the item back and throws her away; she does not come back. */
    private void giveBack() {
        if (this.getPartner() instanceof ServerPlayer player) {
            ItemStack stolen = this.getStolen();
            this.entityData.set(DATA_STOLEN, ItemStack.EMPTY);
            if (!stolen.isEmpty() && !player.getInventory().add(stolen)) {
                player.drop(stolen, false);
            }
            this.setPartner(null);
            this.setCarrier(player);
            this.setCurrentAction(Action.START_THROWING);
        }
    }

    // ------------------------------------------------------------------ carrying and throwing

    private void putDown() {
        Player carrier = this.getCarrier();
        this.release();
        if (carrier != null) {
            this.setPos(carrier.position());
        }
        this.setCurrentAction(Action.NULL);
    }

    private void release() {
        this.setCarrier(null);
        this.noPhysics = false;
        this.setNoGravity(false);
        this.fallDistance = 0.0;
    }

    private void launch() {
        Player carrier = this.getCarrier();
        this.release();
        if (carrier != null) {
            this.setPos(carrier.getX(), carrier.getEyeY() - this.getBbHeight() * 0.5, carrier.getZ());
            this.setDeltaMovement(carrier.getLookAngle().scale(THROW_SPEED));
            this.setYRot(carrier.getYRot());
            this.setYBodyRot(carrier.getYRot());
            this.setYHeadRot(carrier.getYRot());
            this.needsSync = true;
        }
        this.groundTicks = 0;
    }

    @Override
    public OptionalInt actionLength(Action action) {
        return switch (action) {
            case PICK_UP -> OptionalInt.of(PICK_UP_TICKS);
            case START_THROWING -> OptionalInt.of(THROW_TICKS);
            case STAND_UP -> OptionalInt.of(STAND_UP_TICKS);
            case VANISH -> OptionalInt.of(VANISH_TICKS);
            case SIT, DOWNED, SHOULDER_IDLE, THROWN, RUN -> OptionalInt.empty();
            default -> super.actionLength(action);
        };
    }

    @Override
    protected Action nextAfter(Action finished) {
        return switch (finished) {
            case PICK_UP -> Action.SHOULDER_IDLE;
            case STAND_UP -> this.getRole() == Role.THIEF ? Action.VANISH : Action.NULL;
            default -> super.nextAfter(finished);
        };
    }

    @Override
    protected void onActionTick(Action action, int ticks) {
        switch (action) {
            case START_THROWING -> {
                if (this.isLastTick(action, ticks)) {
                    this.launch();
                    this.setCurrentAction(Action.THROWN);
                }
            }
            case THROWN -> {
                if ((this.onGround() || this.isInWater()) && ++this.groundTicks >= LYING_TICKS) {
                    this.setCurrentAction(Action.STAND_UP);
                }
            }
            case CATCH -> {
                if (this.isLastTick(action, ticks)) {
                    this.giveBack();
                }
            }
            case VANISH -> {
                if (this.isLastTick(action, ticks) && this.level() instanceof ServerLevel level) {
                    level.sendParticles(ParticleTypes.POOF, this.getX(), this.getY() + 0.5, this.getZ(), 8, 0.2, 0.3, 0.2, 0.02);
                    this.discard();
                }
            }
            default -> {
            }
        }
    }

    /** If the catcher lets go she runs on, with the item. */
    @Override
    public void endScene() {
        super.endScene();
        if (this.getRole() == Role.THIEF && !this.isRemoved()) {
            this.setCurrentAction(this.getStolen().isEmpty() ? Action.VANISH : Action.RUN);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.isRemoved()) {
            return;
        }
        this.vanishTicks = this.getCurrentAction() == Action.VANISH ? this.vanishTicks + 1 : 0;
        if (this.isCarried()) {
            this.followCarrier();
        }
        if (this.level() instanceof ServerLevel level) {
            if (this.getRole() == Role.QUEEN) {
                this.tickQueen(level);
            } else if (this.getRole() == Role.GUARD && this.getCurrentAction() == Action.NULL) {
                this.keepPost();
            }
        }
    }

    private void followCarrier() {
        Player carrier = this.getCarrier();
        if (carrier == null || !carrier.isAlive() || carrier.isSpectator()) {
            if (!this.level().isClientSide()) {
                this.release(); // gone: she stays where they left her
                this.setCurrentAction(this.getRole() == Role.THIEF ? Action.VANISH : Action.NULL);
            }
            return;
        }
        this.noPhysics = true;
        this.setNoGravity(true);
        this.fallDistance = 0.0;
        this.setDeltaMovement(Vec3.ZERO);
        this.setPos(carrier.position());
        this.setYRot(carrier.yBodyRot);
        this.yBodyRotO = carrier.yBodyRotO;
        this.yBodyRot = carrier.yBodyRot;
        this.yHeadRotO = carrier.yBodyRotO;
        this.yHeadRot = carrier.yBodyRot;
    }

    private void keepPost() {
        if (this.post == null) {
            return;
        }
        if (this.distanceToSqr(this.post) > 1.0) {
            if (this.tickCount % 20 == 0) {
                this.getNavigation().moveTo(this.post.x, this.post.y, this.post.z, 0.8);
            }
        }
    }

    // ------------------------------------------------------------------ damage

    private boolean isHandled() {
        return this.isCarried() || this.getCurrentAction() == Action.THROWN || this.getCurrentAction() == Action.STAND_UP;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (this.isHandled() && (source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_FIRE))) {
            return false;
        }
        return super.hurtServer(level, source, damage);
    }

    @Override
    public void die(DamageSource source) {
        if (this.level() instanceof ServerLevel level) {
            this.dropStolen(level);
        }
        super.die(source);
    }

    /** The one who carries her must be able to click past her. */
    @Override
    public boolean isPickable() {
        return !this.isCarried() && super.isPickable();
    }

    @Override
    public boolean isPushable() {
        return !this.isCarried() && this.getRole() != Role.QUEEN && super.isPushable();
    }

    // ------------------------------------------------------------------ AI, animations, saving

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this) {
            @Override
            public boolean canUse() {
                return !GoblinEntity.this.isCarried() && GoblinEntity.this.getRole() != Role.QUEEN && super.canUse();
            }
        });
        this.goalSelector.addGoal(1, new FleeGoal(this));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.6) {
            @Override
            public boolean canUse() {
                return GoblinEntity.this.isAtEase() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return GoblinEntity.this.isAtEase() && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 15.0F) {
            @Override
            public boolean canUse() {
                Action action = GoblinEntity.this.getCurrentAction();
                return (action == Action.NULL || action == Action.SIT) && super.canUse();
            }
        });
    }

    private boolean isAtEase() {
        return this.getRole() == Role.FREE && this.getCurrentAction() == Action.NULL;
    }

    /** A thief keeps away from every player near her: faster than walking, slower than sprinting. */
    private static final class FleeGoal extends Goal {
        private static final double RANGE = 24.0, SPEED = 1.1;
        private final GoblinEntity goblin;

        FleeGoal(GoblinEntity goblin) {
            this.goblin = goblin;
            this.setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return this.goblin.getCurrentAction() == Action.RUN && !this.goblin.isInScene();
        }

        @Override
        public void tick() {
            Player player = this.goblin.level().getNearestPlayer(this.goblin, RANGE);
            if (player == null || !this.goblin.getNavigation().isDone()) {
                return;
            }
            Vec3 away = DefaultRandomPos.getPosAway(this.goblin, 16, 7, player.position());
            if (away != null) {
                this.goblin.getNavigation().moveTo(away.x, away.y, away.z, SPEED);
            }
        }

        @Override
        public void stop() {
            this.goblin.getNavigation().stop();
        }
    }

    @Override
    protected void onKeyframe(String event) {
        String line = switch (event) {
            case "catchEh" -> "eh";
            case "catchAkward" -> "awkward";
            case "catchWell" -> "well";
            case "catchRather" -> "giveback";
            default -> null;
        };
        if (line != null) {
            this.say("goblin.dialogue." + line);
            this.randomSound("misc.plob");
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<GoblinEntity>("eyes", 5, test ->
                test.setAndContinue(this.getCurrentAction().autoBlink ? BLINK : NONE)));
        controllers.add(new AnimationController<GoblinEntity>("movement", 5, test -> {
            Action action = this.getCurrentAction();
            if (action != Action.NULL && action != Action.RUN) {
                return test.setAndContinue(NONE);
            }
            if (!this.onGround()) {
                return test.setAndContinue(AIRBORNE);
            }
            double dx = this.getX() - this.xo, dz = this.getZ() - this.zo;
            return test.setAndContinue(dx * dx + dz * dz < 1.0E-4 ? IDLE : action == Action.RUN ? RUN : WALK);
        }));
        controllers.add(this.withKeyframes(new AnimationController<GoblinEntity>("action", 2, test -> {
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
        output.putString("Role", this.getRole().name());
        if (!this.getStolen().isEmpty()) {
            output.store("Stolen", ItemStack.CODEC, this.getStolen());
        }
        if (this.throne != null) {
            output.store("Throne", Vec3.CODEC, this.throne);
            output.putFloat("ThroneYaw", this.throneYaw);
            output.putInt("RobTicks", this.robTicks);
        }
        if (this.post != null) {
            output.store("Post", Vec3.CODEC, this.post);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        input.getInt("Look").ifPresent(this::setVariant);
        String role = input.getStringOr("Role", Role.FREE.name());
        for (Role candidate : Role.values()) {
            if (candidate.name().equals(role)) {
                this.setRole(candidate);
            }
        }
        this.entityData.set(DATA_STOLEN, input.read("Stolen", ItemStack.CODEC).orElse(ItemStack.EMPTY));
        this.throne = input.read("Throne", Vec3.CODEC).orElse(null);
        this.throneYaw = input.getFloatOr("ThroneYaw", 0.0F);
        this.robTicks = input.getIntOr("RobTicks", FIRST_ROB);
        this.post = input.read("Post", Vec3.CODEC).orElse(null);
        this.setNoGravity(false); // saved while carried: she stands where she was
        if (this.getRole() == Role.THIEF) {
            this.setCurrentAction(this.getStolen().isEmpty() ? Action.VANISH : Action.RUN);
        }
    }
}
