package com.trolmastercard.sexmod.entity;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.trolmastercard.sexmod.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Allie, the lamp genie, ported from 1.12.2's {@code AllieEntity}. She is not spawned in the world:
 * rubbing {@link com.trolmastercard.sexmod.item.AlliesLampItem Allie's lamp} summons her for the
 * player who rubbed it, who is her partner from the start. Each summon uses one of the lamp's three
 * wishes, and she leaves once the wish is done.
 * <p>
 * Scene graph (all transitions run on the server; see {@link BaseGirlEntity}):
 * <pre>
 * summon   SUMMON (first wish) / SUMMON_NORMAL -> SUMMON_WAIT / SUMMON_NORMAL_WAIT (her menu opens)
 *          SUMMON_SAND over sand: she panics and leaves
 * rich     RICH_FIRST_TIME / RICH_NORMAL: diamonds, gold and emeralds, then she shrinks away
 * deepthroat       ALLIE_PREPARE_* -> DEEPTHROAT_START -> DEEPTHROAT_SLOW <-> DEEPTHROAT_FAST
 *                  -> DEEPTHROAT_CUM
 * reversecowgirl   ALLIE_PREPARE_* -> REVERSE_COWGIRL_START -> REVERSE_COWGIRL_SLOW (variants 1-3)
 *                  -> REVERSE_COWGIRL_FAST_START -> REVERSE_COWGIRL_FAST_CONTINUES (variants 1-3)
 *                  -> REVERSE_COWGIRL_CUM
 * </pre>
 * The partner can leave at any point, the wait for the menu included; she then leaves too.
 */
public class AllieEntity extends BaseGirlEntity {
    public static final String ANIMATION_FILE = "allie/allie";
    public static final String RICH = "makemerichallie";
    public static final String DEEPTHROAT = "deepthroat";
    public static final String REVERSE_COWGIRL = "reversecowgirl";
    /** How long she waits for a choice before she leaves (1.12.2 waited for ever). */
    public static final int CHOICE_TICKS = 1200;
    /** 1.12.2 {@code getLampOffset}: she appears this far in front of the player. */
    public static final double SUMMON_DISTANCE = 2.0;
    public static final int VARIANTS = 3;
    /** CLIENT: how fast she shrinks once she disappears (1.12.2 shrank 0.01 per frame). */
    private static final float SHRINK_PER_TICK = 0.03F;

    /** The lamp's uses after this summon: 1 is the first wish. */
    private static final EntityDataAccessor<Integer> DATA_USES = SynchedEntityData.defineId(AllieEntity.class, EntityDataSerializers.INT);

    private static final AnimTable ANIMS = new AnimTable("allie")
            .once(Action.SUMMON, "summon")
            .loop(Action.SUMMON_WAIT, "summon_wait")
            .once(Action.SUMMON_NORMAL, "summon_normal")
            .loop(Action.SUMMON_NORMAL_WAIT, "summon_normal_wait")
            .once(Action.SUMMON_SAND, "summon_sand")
            .once(Action.RICH_FIRST_TIME, "rich")
            .once(Action.RICH_NORMAL, "rich_normal")
            .once(Action.ALLIE_PREPARE_FIRST_TIME, "deepthroat_prepare")
            .once(Action.ALLIE_PREPARE_NORMAL, "deepthroat_normal_prepare")
            .once(Action.DEEPTHROAT_START, "deepthroat_start")
            .loop(Action.DEEPTHROAT_SLOW, "deepthroat_slow")
            .loop(Action.DEEPTHROAT_FAST, "deepthroat_fast")
            .once(Action.DEEPTHROAT_CUM, "deepthroat_cum")
            .loop(Action.REVERSE_COWGIRL_START, "reverse_cowgirl_start")
            .loop(Action.REVERSE_COWGIRL_FAST_START, "reverse_cowgirl_fasts")
            .once(Action.REVERSE_COWGIRL_CUM, "reverse_cowgirl_cum");
    private static final AnimTable.Anim[] SLOW = ANIMS.variants("reverse_cowgirl_slow", 1, VARIANTS, true);
    private static final AnimTable.Anim[] FAST = ANIMS.variants("reverse_cowgirl_fastc", 1, VARIANTS, true);

    /** Loops that only end on player input. REVERSE_COWGIRL_SLOW ends each cycle to pick a variant. */
    private static final Set<Action> INPUT_LOOPS = EnumSet.of(Action.DEEPTHROAT_SLOW);

    private static final RawAnimation TAIL = ANIMS.looping("tail");
    private static final RawAnimation NONE = ANIMS.looping("null");

    /** SERVER: the partner held sneak during REVERSE_COWGIRL_FAST_START. */
    private boolean keepFast;
    /** CLIENT: the variant the action controller last started. */
    private int shownVariant = -1;
    /** CLIENT: her size while she disappears (1.12.2 {@code LAMP_SCALE}); 1 until then. */
    private float scale = 1.0F;
    private float scaleO = 1.0F;
    private boolean puffed;

    public AllieEntity(EntityType<? extends AllieEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    // ------------------------------------------------------------------ summoning (server)

    /** Where the lamp puts her: two blocks in front of {@code rubber}, at their feet. */
    public static Vec3 summonSpot(LivingEntity rubber) {
        double yaw = Math.toRadians(rubber.getYHeadRot());
        return rubber.position().add(-Math.sin(yaw) * SUMMON_DISTANCE, 0.0, Math.cos(yaw) * SUMMON_DISTANCE);
    }

    /** SERVER: the Allie summoned for {@code player}, if she is still around. */
    public static @Nullable AllieEntity summonedFor(ServerPlayer player) {
        for (AllieEntity allie : player.level().getEntities(ModEntities.ALLIE.get(),
                player.getBoundingBox().inflate(SCENE_LEASH + 4.0), allie -> allie.isAlive() && allie.isPartner(player))) {
            return allie;
        }
        return null;
    }

    /** SERVER: summon her for {@code player}; {@code uses} is the lamp's use count, this one included. */
    public static @Nullable AllieEntity summon(ServerPlayer player, int uses) {
        AllieEntity allie = ModEntities.ALLIE.get().create(player.level(), EntitySpawnReason.TRIGGERED);
        if (allie == null) {
            return null;
        }
        Vec3 at = summonSpot(player);
        allie.snapTo(at.x, at.y, at.z, player.getYHeadRot() + 180.0F, 0.0F);
        allie.setNoAi(true); // she floats where she appeared
        allie.entityData.set(DATA_USES, uses);
        player.level().addFreshEntity(allie);
        boolean sand = player.level().getBlockState(BlockPos.containing(at).below()).is(Blocks.SAND);
        allie.beginScene(player, sand ? Action.SUMMON_SAND : allie.isFirstWish() ? Action.SUMMON : Action.SUMMON_NORMAL);
        return allie;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_USES, 1);
    }

    /** 1.12.2 {@code hasLampItem()}: the lamp's first wish gets the long versions. */
    public boolean isFirstWish() {
        return this.entityData.get(DATA_USES) <= 1;
    }

    public int getLampUses() {
        return this.entityData.get(DATA_USES);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level() instanceof ServerLevel level && this.isAlive() && !this.isInScene() && this.tickCount > 1) {
            // 1.12.2 updateAITasks: she only exists for her wish
            level.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 0.75, this.getZ(), 60, 0.4, 0.75, 0.4, 0.5);
            this.discard();
        }
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    // ------------------------------------------------------------------ companion hooks

    @Override
    protected boolean isCompanionType() {
        return false;
    }

    @Override
    public boolean fightsAndRides() {
        return false;
    }

    @Override
    protected boolean hasEquipment() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    // ------------------------------------------------------------------ animation table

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
            case REVERSE_COWGIRL_SLOW -> SLOW[Math.floorMod(this.getVariant(), VARIANTS)];
            case REVERSE_COWGIRL_FAST_CONTINUES -> FAST[Math.floorMod(this.getVariant(), VARIANTS)];
            default -> ANIMS.get(action);
        };
    }

    // ------------------------------------------------------------------ menu and scenes

    private boolean isWaiting() {
        Action action = this.getCurrentAction();
        return action == Action.SUMMON_WAIT || action == Action.SUMMON_NORMAL_WAIT;
    }

    @Override
    protected List<GirlOption> sceneOptions(Player player) {
        return this.isWaiting()
                ? List.of(new GirlOption(RICH, List.of(), true), new GirlOption(DEEPTHROAT, List.of(), true),
                        new GirlOption(REVERSE_COWGIRL, List.of(), true))
                : List.of();
    }

    @Override
    protected boolean partnerMenuDuring(Action action) {
        return action == Action.SUMMON_WAIT || action == Action.SUMMON_NORMAL_WAIT;
    }

    @Override
    protected void startOption(ServerPlayer player, GirlOption option) {
        this.setSceneId(option.id());
        boolean first = this.isFirstWish();
        if (RICH.equals(option.id())) {
            this.setCurrentAction(first ? Action.RICH_FIRST_TIME : Action.RICH_NORMAL);
        } else {
            this.setCurrentAction(first ? Action.ALLIE_PREPARE_FIRST_TIME : Action.ALLIE_PREPARE_NORMAL);
        }
    }

    /** A transformed player: no lamp, so no summoning and no wish to make. */
    @Override
    public void startFormScene(ServerPlayer partner, String scene) {
        this.setNoAi(true);
        this.entityData.set(DATA_USES, 2);
        this.setSceneId(scene);
        this.beginScene(partner, Action.ALLIE_PREPARE_NORMAL);
    }

    @Override
    protected Action nextAfter(Action finished) {
        return switch (finished) {
            case SUMMON -> Action.SUMMON_WAIT;
            case SUMMON_NORMAL -> Action.SUMMON_NORMAL_WAIT;
            case ALLIE_PREPARE_FIRST_TIME, ALLIE_PREPARE_NORMAL -> this.startScene();
            case DEEPTHROAT_START -> Action.DEEPTHROAT_SLOW;
            case REVERSE_COWGIRL_FAST_START -> this.keepFast ? Action.REVERSE_COWGIRL_FAST_CONTINUES : Action.REVERSE_COWGIRL_SLOW;
            // SUMMON_WAIT timing out, RICH_*, SUMMON_SAND and the finishes end the scene: she leaves
            default -> super.nextAfter(finished);
        };
    }

    /** 1.12.2 {@code deepthroat_prepareDone}: the chosen scene starts with the partner in her rig. */
    private Action startScene() {
        if (REVERSE_COWGIRL.equals(this.getSceneId())) {
            // The rig lays the partner in front of her and turns her around in the animation, so
            // the partner faces her heading reversed, as for deepthroat. 1.12.2 left the player's
            // view as it was when she was summoned (facing her); 20 down frames her in the preview.
            this.turnPartner(180.0F, 20.0F);
            return Action.REVERSE_COWGIRL_START;
        }
        this.turnPartner(180.0F, 30.0F); // 1.12.2: facing her, pitch 30
        return Action.DEEPTHROAT_START;
    }

    @Override
    public OptionalInt actionLength(Action action) {
        if (this.partnerMenuDuring(action)) {
            return OptionalInt.of(CHOICE_TICKS);
        }
        return INPUT_LOOPS.contains(action) ? OptionalInt.empty() : super.actionLength(action);
    }

    @Override
    protected void onActionTick(Action action, int ticks) {
        switch (action) {
            case RICH_FIRST_TIME, RICH_NORMAL -> {
                if (this.isKeyframe(action, ticks, "rich_MSG1")) {
                    this.grantRiches();
                }
            }
            case REVERSE_COWGIRL_SLOW -> {
                if (this.isLastTick(action, ticks)) { // cowgirlSlowDone
                    this.rerollVariant();
                    this.restartActionTimer();
                }
            }
            case REVERSE_COWGIRL_FAST_CONTINUES -> {
                if (ticks == 0) {
                    this.rerollVariant(); // 1.12.2: a new fast variant each time
                }
            }
            default -> {
            }
        }
    }

    /** 1.12.2 picked a different variant each time ({@code stateIndex}, {@code stateCount}). */
    private void rerollVariant() {
        int next = this.getRandom().nextInt(VARIANTS - 1);
        this.setVariant(next >= this.getVariant() ? next + 1 : next);
    }

    /**
     * SERVER: the "make me rich" wish (1.12.2 {@code MakeRichWishPacket}, which spawned the items
     * wherever the client said): 1-2 diamonds, gold ingots and emeralds where she floats.
     */
    private void grantRiches() {
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        for (Item item : List.of(Items.DIAMOND, Items.GOLD_INGOT, Items.EMERALD)) {
            ItemEntity drop = new ItemEntity(level, this.getX(), this.getY(), this.getZ(),
                    new ItemStack(item, this.getRandom().nextInt(2) + 1));
            drop.setDefaultPickUpDelay();
            level.addFreshEntity(drop);
        }
    }

    @Override
    protected @Nullable Action slowFor(Action action) {
        return switch (action) {
            case DEEPTHROAT_FAST -> Action.DEEPTHROAT_SLOW;
            case REVERSE_COWGIRL_FAST_CONTINUES -> Action.REVERSE_COWGIRL_SLOW;
            default -> null;
        };
    }

    @Override
    protected void onSceneInput(ServerPlayer partner, SceneInput input) {
        Action current = this.getCurrentAction();
        switch (input) {
            case FASTER -> {
                if (current == Action.REVERSE_COWGIRL_SLOW) {
                    this.keepFast = false;
                    this.setCurrentAction(Action.REVERSE_COWGIRL_FAST_START);
                } else if (current == Action.REVERSE_COWGIRL_FAST_START) {
                    this.keepFast = true;
                } else if (!this.requestFaster(Action.DEEPTHROAT_SLOW, Action.DEEPTHROAT_FAST)) {
                    this.requestFaster(Action.REVERSE_COWGIRL_SLOW, Action.REVERSE_COWGIRL_FAST_CONTINUES);
                }
            }
            case FINISH -> {
                Action cum = switch (current) {
                    case DEEPTHROAT_SLOW, DEEPTHROAT_FAST -> Action.DEEPTHROAT_CUM;
                    case REVERSE_COWGIRL_SLOW, REVERSE_COWGIRL_FAST_START, REVERSE_COWGIRL_FAST_CONTINUES -> Action.REVERSE_COWGIRL_CUM;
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

    /** CLIENT: her render scale while she disappears. */
    @Override
    public float renderScale(float partialTick) {
        return Math.max(0.0F, this.scaleO + (this.scale - this.scaleO) * partialTick);
    }

    @Override
    public void baseTick() {
        super.baseTick();
        if (!this.level().isClientSide()) {
            return;
        }
        this.scaleO = this.scale;
        if (this.scale < 1.0F) {
            this.scale = Math.max(0.0F, this.scale - SHRINK_PER_TICK);
        }
        if (!this.puffed) {
            // 1.12.2 resetToDefaultState: a puff of portal particles as she appears
            this.puffed = true;
            for (int i = 0; i < 100; i++) {
                this.level().addParticle(ParticleTypes.PORTAL, this.getRandomX(0.75), this.getRandomY(), this.getRandomZ(0.75),
                        this.getRandom().nextGaussian() * 0.5, this.getRandom().nextGaussian() * 0.5, this.getRandom().nextGaussian() * 0.5);
            }
        }
        if (this.tickCount % 10 == 0) {
            // 1.12.2 spawnRandomParticles: from one of her tail bones; here from around her waist
            this.level().addParticle(ParticleTypes.PORTAL, this.getRandomX(0.4), this.getY() + 0.4 + this.getRandom().nextDouble() * 0.4,
                    this.getRandomZ(0.4), 0.0, 0.0, 0.0);
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<AllieEntity>("movement", 5, test -> test.setAndContinue(TAIL)));
        controllers.add(this.withKeyframes(new AnimationController<AllieEntity>("action", 2, test -> {
            Action action = this.getCurrentAction();
            if ((action == Action.REVERSE_COWGIRL_SLOW || action == Action.REVERSE_COWGIRL_FAST_CONTINUES)
                    && this.getVariant() != this.shownVariant) {
                this.shownVariant = this.getVariant();
                test.controller().reset();
            }
            AnimTable.Anim anim = this.anim(action);
            test.controller().setTransitionTicks(action.transitionTick);
            return test.setAndContinue(anim == null ? NONE : anim.raw());
        })));
        // 1.12.2 never got to play her blink: the eyes controller only ever set null
        controllers.add(new AnimationController<AllieEntity>("eyes", 0, test -> test.setAndContinue(NONE)));
    }

    // ------------------------------------------------------------------ keyframes (client)

    private static final String A = "girls.allie.";
    private boolean fastMoaned;

    /**
     * Port of the 1.12.2 sound listener: sounds, dialogue and the horny meter. The scene steps it
     * made on the client (summonDone, deepthroat_prepareDone, deepthroat_fastDone, fastSwitch, the
     * rich wish packet, ...) run on the server instead.
     */
    @Override
    protected void onKeyframe(String event) {
        switch (event) {
            case "summonMSG1" -> {
                this.say("allie.dialogue.summon1");
                this.sound(A + "scawy", 0, 0.5F);
            }
            case "summonMSG2" -> {
                this.say("allie.dialogue.summon2");
                this.sound(A + "giggle", this.getRandom().nextInt(4));
            }
            case "summonMSG3" -> this.say("allie.dialogue.summon3");
            case "summonMSG4" -> {
                this.say("allie.dialogue.summon4");
                this.sound(A + "lightbreathing", 2);
            }
            case "summonMSG5" -> {
                this.say("allie.dialogue.summon5");
                this.sound(A + "hmph", 4);
            }
            case "summonMSG6" -> {
                this.say("allie.dialogue.summon6");
                this.sound(A + "giggle", 3);
            }
            case "summonMSG7" -> this.say("allie.dialogue.summon7");
            case "summonMSG8" -> {
                this.say("allie.dialogue.summon8");
                this.randomSound(A + "huh");
            }
            case "summon_normalMSG1" -> {
                this.say("allie.dialogue.sup");
                this.sound(A + "giggle", this.getRandom().nextInt(4));
            }
            case "summon_normalMSG2" -> this.say("allie.dialogue.youhave");
            case "summon_normalMSG3" -> {
                this.say(this.getLampUses() == 2 ? "allie.dialogue.2wishes" : "allie.dialogue.1wish");
                this.sound(A + "hmph", 4);
            }
            case "summon_normalMSG4" -> this.say("allie.dialogue.so");
            case "summon_normalMSG5" -> {
                this.say("allie.dialogue.tellme");
                this.randomSound(A + "huh");
            }
            case "summon_sandMSG1" -> {
                this.say("allie.dialogue.nooo");
                this.sound(A + "scawy", 2);
            }
            case "summon_sandMSG2" -> this.say("allie.dialogue.phobia");
            case "scream" -> this.randomSound("misc.scream");
            case "disappear" -> this.scale = 0.99F;
            case "rich_MSG1" -> {
                this.say("allie.dialogue.wishgranted");
                this.randomSound("misc.plob");
            }
            case "deepthroat_prepareMSG1" -> {
                this.say("allie.dialogue.hihi");
                this.randomSound(A + "giggle");
            }
            case "deepthroat_prepareMSG2" -> {
                this.say("allie.dialogue.boys");
                this.sound(A + "sigh", 0);
            }
            case "deepthroat_normal_prepareMSG1" -> {
                this.say("allie.dialogue.alright");
                this.randomSound(A + "giggle");
            }
            case "blackscreen" -> this.fadeToBlack();
            case "deepthroat_prepareDone" -> this.meterReset();
            case "deepthroat_slowMSG1" -> {
                this.randomSound(A + (this.getRandom().nextFloat() > 0.33F ? "lipsound" : "bjmoan"));
                this.meterShow();
                this.meterAdd(0.02);
            }
            case "deepthroat_fastMSG1" -> {
                this.randomSound(A + "bjmoan");
                this.meterShow();
                this.meterAdd(0.04);
            }
            case "deepthroat_cumMSG1" -> {
                this.randomSound(A + "moan");
                this.randomSound(A + "lipsound");
                this.randomSound("misc.cuminflation", 1.5F);
            }
            case "deepthroat_cumDone", "cowgirl_cumDone" -> {
                this.meterReset();
                this.meterHide();
            }
            case "giggle" -> this.randomSound(A + "giggle");
            case "pounding" -> this.randomSound("misc.pounding");
            case "moan" -> this.randomSound(A + "moan");
            case "mmm" -> this.randomSound(A + "mmm");
            case "slide" -> this.sound("misc.slide", new int[] {0, 1, 4, 6}[this.getRandom().nextInt(4)]);
            case "openSexUi" -> {
                this.meterReset();
                this.meterShow();
            }
            case "slowMoan" -> {
                if (this.getRandom().nextBoolean()) {
                    this.randomSound(A + "ahh");
                }
                this.meterAdd(0.02);
            }
            case "fastMoan" -> {
                this.meterAdd(0.04);
                if (!this.fastMoaned) {
                    this.randomSound(A + "moan");
                }
                this.fastMoaned = !this.fastMoaned;
            }
            case "cum" -> this.randomSound("misc.inserts", 6.0F);
            case "aftermoan" -> this.randomSound(A + "aftersessionmoan");
            default -> {
            }
        }
    }
}
