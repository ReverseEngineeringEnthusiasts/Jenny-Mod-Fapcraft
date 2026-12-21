package com.trolmastercard.sexmod.entity;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Luna, the cat girl, ported from 1.12.2's {@code LunaEntity}. Her assets are named {@code cat}.
 * <p>
 * Scene graph (all transitions run on the server; see {@link BaseGirlEntity}):
 * <pre>
 * touchboobs  PAYMENT -> TOUCH_BOOBS_INTRO -> TOUCH_BOOBS_SLOW (variants 0-1) <-> TOUCH_BOOBS_FAST
 *             -> TOUCH_BOOBS_CUM
 * sex         PAYMENT -> walk to bed -> WAIT_CAT -> (partner close) COWGIRL_SITTING_INTRO
 *             -> COWGIRL_SITTING_SLOW <-> COWGIRL_SITTING_FAST -> COWGIRL_SITTING_CUM
 * headpat     HEAD_PAT
 * </pre>
 * The price is fish, which she eats during PAYMENT: 3 raw cod for sex and 2 raw salmon for
 * touching (1.12.2 {@code Items.FISH} metadata 0 and 1). Head pats are free.
 * <p>
 * Without a master and left alone she goes fishing now and then ({@link LunaFishingGoal}): she casts
 * her rod ({@link LunaHookEntity}), eats what is edible and throws the rest away. Her master can
 * take the rod or give her a better one in her equipment menu.
 */
public class LunaEntity extends BaseGirlEntity {
    public static final String ANIMATION_FILE = "cat/cat";
    public static final String SEX = "sex";
    public static final String TOUCH_BOOBS = "touchboobs";
    public static final String HEAD_PAT = "headpat";
    /** 1.12.2 {@code handleNearbyPlayer}: the partner must come this close ... */
    public static final double JOIN_DISTANCE = 1.25;
    /** ... and stay for this many ticks ({@code waitCatTicks == 25}). */
    public static final int JOIN_DELAY = 25;
    public static final int SLOW_VARIANTS = 2;

    private static final AnimTable ANIMS = new AnimTable("cat")
            .once(Action.BOW, "bowcharge")
            .loop(Action.RIDE, "sit")
            .loop(Action.SIT, "sit")
            .once(Action.THROW_PEARL, "throwpearl")
            .loop(Action.DOWNED, "downed")
            .once(Action.PAYMENT, "payment")
            .once(Action.HEAD_PAT, "head_pat")
            .once(Action.TOUCH_BOOBS_INTRO, "touch_boobs_intro")
            .loop(Action.TOUCH_BOOBS_FAST, "touch_boobs_fast")
            .once(Action.TOUCH_BOOBS_CUM, "touch_boobs_cum")
            .once(Action.WAIT_CAT, "wait")
            .once(Action.COWGIRL_SITTING_INTRO, "sitting_intro")
            .loop(Action.COWGIRL_SITTING_SLOW, "sitting_slow")
            .loop(Action.COWGIRL_SITTING_FAST, "sitting_fast")
            .once(Action.COWGIRL_SITTING_CUM, "sitting_cum")
            .once(Action.FISHING_START, "start_fishing")
            .loop(Action.FISHING_IDLE, "idle_fishing")
            .once(Action.FISHING_EAT, "eat_fishing")
            .once(Action.FISHING_THROW_AWAY, "throw_away");
    /** {@code touch_boobs_slow} and {@code touch_boobs_slow1}. */
    private static final AnimTable.Anim[] SLOW = {
            ANIMS.anim("touch_boobs_slow", true), ANIMS.anim("touch_boobs_slow1", true)};
    private static final AnimTable.Anim[] ATTACKS = ANIMS.variants("attack", 0, 3, false);

    /** Loops that only end on player input. TOUCH_BOOBS_SLOW ends each cycle to pick a variant. */
    private static final Set<Action> INPUT_LOOPS = EnumSet.of(
            Action.WAIT_CAT, Action.COWGIRL_SITTING_SLOW, Action.SIT, Action.RIDE, Action.DOWNED, Action.FISHING_IDLE);
    private static final Set<Action> FISHING = EnumSet.of(
            Action.FISHING_START, Action.FISHING_IDLE, Action.FISHING_EAT, Action.FISHING_THROW_AWAY);
    private static final EntityDataAccessor<ItemStack> DATA_ROD = SynchedEntityData.defineId(LunaEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<ItemStack> DATA_CATCH = SynchedEntityData.defineId(LunaEntity.class, EntityDataSerializers.ITEM_STACK);
    /** The rod without its float, while that is in the water. */
    private static final Identifier CAST_ROD_MODEL = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "luna_rod_cast");

    private static final RawAnimation IDLE = ANIMS.looping("idle");
    private static final RawAnimation IDLE2 = ANIMS.looping("idle2");
    private static final RawAnimation WALK = ANIMS.looping("walk");
    private static final RawAnimation RUN = ANIMS.looping("run");
    private static final RawAnimation FLY = ANIMS.looping("fly");
    private static final RawAnimation NONE = ANIMS.looping("null");
    private static final RawAnimation BLINK = ANIMS.looping("blink");
    private static final double RUN_SPEED = 0.17;

    /** CLIENT: the attack count the action controller last started a swing for. */
    private int shownAttack = -1;
    /** CLIENT: the slow variant the action controller last started. */
    private int shownVariant = -1;
    /** CLIENT: 1.12.2 {@code idleVariant}, rolled at the end of each idle cycle. */
    private boolean idleVariant;

    public LunaEntity(EntityType<? extends LunaEntity> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ROD, new ItemStack(Items.FISHING_ROD)); // 1.12.2 gave her one too
        builder.define(DATA_CATCH, ItemStack.EMPTY);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        this.fishingGoal = new LunaFishingGoal(this);
        this.goalSelector.addGoal(4, this.fishingGoal);
    }

    // ------------------------------------------------------------------ fishing

    /** Assigned by {@link #registerGoals}, which runs inside the super constructor: no initializer. */
    private LunaFishingGoal fishingGoal;
    /** SERVER: where the float goes. Set by {@link LunaFishingGoal}. */
    private @Nullable BlockPos castAt;
    /** CLIENT: whether the catch is in her hand yet, and what is left of it. */
    private boolean catchVisible;
    private float catchScale = 1.0F;

    /** SERVER: she goes fishing now if she can. */
    public void hurryFishing() {
        this.fishingGoal.hurry();
    }

    public static boolean isRod(ItemStack stack) {
        return stack.getItem() instanceof FishingRodItem;
    }

    @Override
    protected ItemStack startingWeapon() {
        return new ItemStack(Items.IRON_AXE);
    }

    public ItemStack getRod() {
        return this.entityData.get(DATA_ROD);
    }

    /** SERVER only. */
    public void setRod(ItemStack rod) {
        this.entityData.set(DATA_ROD, rod.copy());
    }

    public ItemStack getCatch() {
        return this.entityData.get(DATA_CATCH);
    }

    public boolean isFishing() {
        return FISHING.contains(this.getCurrentAction());
    }

    /** Whoever comes along may interrupt her fishing. */
    @Override
    public boolean isCompanionFree() {
        return super.isCompanionFree() || !this.isInScene() && this.isFishing();
    }

    /** SERVER: cast the rod; the float flies at the animation's {@code rod_shoot}. */
    void startFishing(BlockPos water) {
        this.castAt = water;
        this.entityData.set(DATA_CATCH, ItemStack.EMPTY);
        this.setCurrentAction(Action.FISHING_START);
    }

    /** SERVER: something bit. She eats it if she can. */
    void reelIn(ItemStack caught) {
        this.playSound(SoundEvents.FISHING_BOBBER_RETRIEVE, 1.0F, 0.4F / (this.getRandom().nextFloat() * 0.4F + 0.8F));
        this.entityData.set(DATA_CATCH, caught);
        this.setCurrentAction(caught.has(DataComponents.FOOD) ? Action.FISHING_EAT : Action.FISHING_THROW_AWAY);
    }

    private void tickFishing(Action action, int ticks) {
        if (action == Action.FISHING_START && this.isKeyframe(action, ticks, "rod_shoot") && this.castAt != null) {
            this.playSound(SoundEvents.FISHING_BOBBER_THROW, 0.5F, 0.4F / (this.getRandom().nextFloat() * 0.4F + 0.8F));
            LunaHookEntity.cast((ServerLevel) this.level(), this, this.castAt);
        } else if (action == Action.FISHING_THROW_AWAY && this.isKeyframe(action, ticks, "throw_away")) {
            Vec3 back = Vec3.directionFromRotation(0.0F, this.getYRot()).scale(-0.2 - 0.1 * this.getRandom().nextDouble());
            this.level().addFreshEntity(new ItemEntity(this.level(), this.getX(), this.getEyeY() - 0.3, this.getZ(), this.getCatch().copy(),
                    back.x, 0.2 + 0.1 * this.getRandom().nextDouble(), back.z));
            this.entityData.set(DATA_CATCH, ItemStack.EMPTY);
        } else if (action == Action.FISHING_EAT && this.isLastTick(action, ticks)) {
            this.entityData.set(DATA_CATCH, ItemStack.EMPTY);
        }
    }

    @Override
    public ItemStack shownItem() {
        Action action = this.getCurrentAction();
        if (action != Action.FISHING_START && action != Action.FISHING_IDLE) {
            return super.shownItem();
        }
        ItemStack rod = this.getRod().copy();
        if (action == Action.FISHING_IDLE && !rod.isEmpty()) {
            rod.set(DataComponents.ITEM_MODEL, CAST_ROD_MODEL);
        }
        return rod;
    }

    @Override
    public ItemStack shownOffhandItem() {
        return this.catchVisible && this.isFishing() ? this.getCatch() : ItemStack.EMPTY;
    }

    @Override
    public float offhandItemScale() {
        return this.catchScale;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        if (this.getMaster() != null && !this.getRod().isEmpty()) {
            this.spawnAtLocation(level, this.getRod().copy()); // her master may have given it to her
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store("Rod", ItemStack.OPTIONAL_CODEC, this.getRod());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        input.read("Rod", ItemStack.OPTIONAL_CODEC).ifPresent(this::setRod);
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
        return switch (action) {
            case ATTACK -> ATTACKS[Math.floorMod(this.getAttackCount(), ATTACKS.length)];
            case TOUCH_BOOBS_SLOW -> SLOW[Math.floorMod(this.getVariant(), SLOW_VARIANTS)];
            default -> ANIMS.get(action);
        };
    }

    // ------------------------------------------------------------------ companion and sounds

    /** 1.12.2 had no companion lines of her own; the shared menu used Jenny's. */
    @Override
    protected String companionDialogue(String line) {
        return "jenny.dialogue." + switch (line) {
            case STOP_FOLLOW -> "bye";
            case GO_HOME -> "bye2";
            default -> line;
        };
    }

    @Override
    protected void onArriveHome() {
        this.speak("luna.dialogue.loveithere");
        this.serverSound("girls.luna.owo", this.getRandom().nextInt(8), 1.0F);
    }

    @Override
    protected @Nullable SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.random("girls.luna.ouu", this.getRandom());
    }

    @Override
    protected @Nullable SoundEvent getDeathSound() {
        return this.getRandom().nextFloat() < 0.05F ? ModSounds.get("girls.allie.scawy", 2) : ModSounds.get("girls.luna.ouu", 12);
    }

    /** 1.12.2 {@code CreeperAvoidanceHandler}: creepers keep away from her, as from cats. */
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof Creeper creeper) {
            creeper.goalSelector.addGoal(3, new CreeperAvoidsLuna(creeper));
        }
    }

    /** The goal {@link #onEntityJoinLevel} gives every creeper (vanilla's own goals avoid cats). */
    public static final class CreeperAvoidsLuna extends AvoidEntityGoal<LunaEntity> {
        CreeperAvoidsLuna(Creeper creeper) {
            super(creeper, LunaEntity.class, 6.0F, 1.0, 1.2);
        }
    }

    // ------------------------------------------------------------------ menu and scenes

    @Override
    protected List<GirlOption> sceneOptions(Player player) {
        return List.of(
                new GirlOption(SEX, List.of(stack(Items.COD, 3)), true),
                new GirlOption(TOUCH_BOOBS, List.of(stack(Items.SALMON, 2)), true),
                new GirlOption(HEAD_PAT, List.of(), true));
    }

    @Override
    protected void startOption(ServerPlayer player, GirlOption option) {
        this.setSceneId(option.id());
        this.beginScene(player, HEAD_PAT.equals(option.id()) ? Action.HEAD_PAT : Action.PAYMENT);
    }

    /** After she ate the fish: walk to the bed (1.12.2 {@code goToSexBed}). */
    private void goToBed() {
        if (!(this.getPartner() instanceof ServerPlayer partner)
                || !this.leadToBed(partner, BedSearch.BED_EDGE, Action.WAIT_CAT)) {
            this.noBed();
            this.endScene();
        }
    }

    private void noBed() {
        this.speak("luna.dialogue.nobed");
        this.serverSound("girls.luna.giggle", this.getRandom().nextInt(15), 1.0F);
    }

    @Override
    protected void onBedUnreachable() {
        this.noBed();
    }

    @Override
    protected Action nextAfter(Action finished) {
        return switch (finished) {
            case PAYMENT -> TOUCH_BOOBS.equals(this.getSceneId()) ? Action.TOUCH_BOOBS_INTRO : Action.NULL;
            case TOUCH_BOOBS_INTRO -> Action.TOUCH_BOOBS_SLOW;
            case COWGIRL_SITTING_INTRO -> Action.COWGIRL_SITTING_SLOW;
            case FISHING_START -> Action.FISHING_IDLE;
            default -> super.nextAfter(finished);
        };
    }

    @Override
    public OptionalInt actionLength(Action action) {
        return INPUT_LOOPS.contains(action) ? OptionalInt.empty() : super.actionLength(action);
    }

    @Override
    protected void onActionTick(Action action, int ticks) {
        switch (action) {
            case FISHING_START, FISHING_EAT, FISHING_THROW_AWAY -> this.tickFishing(action, ticks);
            case PAYMENT -> {
                if (this.isLastTick(action, ticks)) { // paymentDone
                    if (SEX.equals(this.getSceneId())) {
                        this.goToBed();
                    } else if (TOUCH_BOOBS.equals(this.getSceneId())) {
                        this.setDressed(false); // 1.12.2: OUTFIT_INDEX 0 for the intro
                    }
                }
            }
            case TOUCH_BOOBS_SLOW -> {
                if (this.isLastTick(action, ticks)) { // touch_boobs_slowDone
                    // 1.12.2: after the variant, always the plain loop; else a coin flip
                    this.setVariant(this.getVariant() == 1 ? 0 : this.getRandom().nextInt(SLOW_VARIANTS));
                    this.restartActionTimer();
                }
            }
            case WAIT_CAT -> {
                if (this.partnerJoined(JOIN_DISTANCE, JOIN_DELAY)) {
                    this.setDressed(false);
                    this.turnPartner(180.0F, 0.0F); // 1.12.2: the partner faces away from her
                    this.setCurrentAction(Action.COWGIRL_SITTING_INTRO);
                }
            }
            default -> {
            }
        }
    }

    @Override
    protected @Nullable Action slowFor(Action action) {
        return switch (action) {
            case TOUCH_BOOBS_FAST -> Action.TOUCH_BOOBS_SLOW;
            case COWGIRL_SITTING_FAST -> Action.COWGIRL_SITTING_SLOW;
            default -> null;
        };
    }

    @Override
    protected void onSceneInput(ServerPlayer partner, SceneInput input) {
        Action current = this.getCurrentAction();
        switch (input) {
            case FASTER -> {
                if (!this.requestFaster(Action.TOUCH_BOOBS_SLOW, Action.TOUCH_BOOBS_FAST)) {
                    this.requestFaster(Action.COWGIRL_SITTING_SLOW, Action.COWGIRL_SITTING_FAST);
                }
            }
            case FINISH -> {
                Action cum = switch (current) {
                    case TOUCH_BOOBS_SLOW, TOUCH_BOOBS_FAST -> Action.TOUCH_BOOBS_CUM;
                    case COWGIRL_SITTING_SLOW, COWGIRL_SITTING_FAST -> Action.COWGIRL_SITTING_CUM;
                    default -> null;
                };
                if (cum != null) {
                    this.setCurrentAction(cum);
                }
            }
            case LEAVE -> {
            }
        }
    }

    // ------------------------------------------------------------------ animation (client)

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // 1.12.2 set the movement transition to 10 ticks for both her forms
        controllers.add(this.withKeyframes(new AnimationController<LunaEntity>("movement", 10, test -> {
            if (this.getCurrentAction() != Action.NULL) {
                return test.setAndContinue(NONE);
            }
            if (!this.onGround() && !this.isPassenger() && !this.isInWater()) {
                return test.setAndContinue(FLY);
            }
            if (test.isMoving()) {
                double dx = this.getX() - this.xo;
                double dz = this.getZ() - this.zo;
                return test.setAndContinue(Math.sqrt(dx * dx + dz * dz) > RUN_SPEED ? RUN : WALK);
            }
            return test.setAndContinue(this.idleVariant ? IDLE2 : IDLE);
        })));
        controllers.add(this.withKeyframes(new AnimationController<LunaEntity>("action", 2, test -> {
            Action action = this.getCurrentAction();
            if (action == Action.ATTACK && this.getAttackCount() != this.shownAttack) {
                this.shownAttack = this.getAttackCount();
                test.controller().reset();
            }
            if (action == Action.TOUCH_BOOBS_SLOW && this.getVariant() != this.shownVariant) {
                this.shownVariant = this.getVariant();
                test.controller().reset();
            }
            AnimTable.Anim anim = this.anim(action);
            test.controller().setTransitionTicks(action.transitionTick);
            return test.setAndContinue(anim == null ? NONE : anim.raw());
        })));
        controllers.add(new AnimationController<LunaEntity>("eyes", 0, test -> {
            Action action = this.getCurrentAction();
            return test.setAndContinue(action == Action.NULL && action.autoBlink ? BLINK : NONE);
        }));
    }

    // ------------------------------------------------------------------ keyframes (client)

    private static final String L = "girls.luna.";
    private static final int[] PAYMENT_NYA = {1, 7, 10, 11};

    /**
     * Port of the 1.12.2 sound listener: sounds, dialogue and the horny meter. The scene steps it
     * made on the client (paymentDone, touch_boobs_introDone, sitting_introDone, fastDone, ...) run
     * on the server instead.
     */
    @Override
    protected void onKeyframe(String event) {
        switch (event) {
            case "attackSound" -> this.play(SoundEvents.PLAYER_ATTACK_STRONG, 1.0F);
            case "idleDone" -> this.idleVariant = this.getRandom().nextInt(10) == 0;
            case "idle2Done" -> this.idleVariant = false;
            case "paymentMSG1" -> {
                this.say("luna.dialogue.fish");
                this.sound("misc.plob", 0);
            }
            case "paymentMSG2" -> {
                this.say("luna.dialogue.huh");
                this.randomSound(L + "huh");
            }
            case "paymentMSG3" -> {
                this.say("luna.dialogue.nyaa");
                this.sound(L + "cutenya", PAYMENT_NYA[this.getRandom().nextInt(PAYMENT_NYA.length)]);
            }
            case "paymentMSG4" -> {
                this.say("luna.dialogue.thankyou");
                this.randomSound(L + "owo");
            }
            case "start_fishingDone", "eatingDone", "throw_away" -> {
                this.catchVisible = false;
                this.catchScale = 1.0F;
            }
            case "renderItem" -> this.catchVisible = true;
            case "eat" -> {
                this.randomSound("misc.eat", 0.5F + 0.5F * this.getRandom().nextInt(2));
                this.catchScale = Math.max(0.0F, this.catchScale - 1.0F / 3.0F);
            }
            case "rod_breath" -> this.randomSound(L + "lightbreathing");
            case "happyOh" -> this.randomSound(L + "happyoh");
            case "cutenya3" -> this.sound(L + "cutenya", 3);
            case "huh" -> this.randomSound(L + "huh");
            case "hmph" -> this.randomSound(L + "hmph");
            case "eatPay" -> this.randomSound("misc.eat", 0.5F + 0.5F * this.getRandom().nextInt(2));
            case "burp" -> this.play(SoundEvents.PLAYER_BURP, 0.5F);
            case "breath" -> this.randomSound(L + "lightbreathing");
            case "hehe", "giggle" -> this.randomSound(L + "giggle");
            case "singing" -> this.randomSound(L + "singing");
            case "touch_boobsMSG1" -> {
                this.say("luna.dialogue.touchme");
                this.randomSound(L + "giggle");
            }
            case "touch" -> this.randomSound("misc.touch");
            case "jump" -> this.sound("misc.jump", 0, 0.2F);
            case "horninya" -> this.randomSound(L + "horninya");
            case "horninya2", "touch_boobs_cumMSG3", "sitting_cumMSG1" -> {
                this.sound(L + "horninya", 1);
                this.sound("misc.cuminflation", 0, 5.0F);
            }
            case "moan" -> this.randomSound(L + "moan");
            case "touch_boobs_introDone", "sitting_introDone" -> {
                this.meterReset();
                this.meterShow();
            }
            case "addCumSlow" -> this.meterAdd(0.02);
            case "addCumFast" -> this.meterAdd(0.04);
            case "moanOrNya" -> this.randomSound(L + (this.getRandom().nextBoolean() ? "moan" : "horninya"));
            case "blackScreen" -> this.fadeToBlack();
            case "touch_boobs_cumDone" -> {
                this.meterReset();
                this.meterHide();
            }
            case "touch_boobs_cumMSG1" -> this.sound(L + "horninya", 3);
            case "touch_boobs_cumMSG2" -> this.sound(L + "horninya", 9);
            case "call_playerMSG1" -> {
                this.say("luna.dialogue.comehere");
                this.randomSound(L + "giggle");
            }
            case "pounding" -> this.randomSound("misc.pounding");
            case "sitting_introMSG1" -> {
                this.say("luna.dialogue.hehe");
                this.randomSound(L + "giggle");
            }
            case "sitting_slowMSG1" -> {
                this.randomSound(L + (this.getRandom().nextBoolean()
                        ? (this.getRandom().nextBoolean() ? "horninya" : "moan") : "lightbreathing"));
                this.meterAdd(0.02);
            }
            case "sitting_fastMSG1" -> {
                this.randomSound(L + (this.getRandom().nextBoolean() ? "horninya" : "moan"));
                this.meterAdd(0.04);
            }
            case "headpatMSG1" -> {
                this.say("luna.dialogue.huh2");
                this.randomSound(L + "huh");
            }
            case "headpatMSG2" -> this.randomSound(L + "mmm");
            case "headpatMSG3" -> {
                this.say("luna.dialogue.nya");
                this.sound(L + "horninya", 0);
            }
            default -> {
            }
        }
    }
}
