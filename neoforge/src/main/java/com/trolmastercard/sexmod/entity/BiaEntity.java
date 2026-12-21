package com.trolmastercard.sexmod.entity;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Bia, ported from 1.12.2's {@code BiaEntity}.
 * <p>
 * Scene graph (all transitions run on the server; see {@link BaseGirlEntity}):
 * <pre>
 * talk     TALK_HORNY -> TALK_IDLE (her menu opens for the partner: anal or doggy)
 *          -> TALK_RESPONSE -> walk to bed -> ...
 *   anal   ANAL_PREPARE -> ANAL_WAIT -> (partner close) ANAL_START -> ANAL_SLOW <-> ANAL_FAST -> ANAL_CUM
 *   doggy  SITDOWN -> SITDOWNIDLE -> (partner close) PRONE_DOGGY_INTRO -(sneak)-> PRONE_DOGGY_INSERT
 *          -> PRONE_DOGGY_SOFT <-> PRONE_DOGGY_HARD (variants 1-3) -> PRONE_DOGGY_CUM
 * headpat  HEAD_PAT
 * strip    STRIP (no partner; dress up when nude)
 * </pre>
 * As in 1.12.2, she asks first and answers ("Huh?!... I... uhm... yes~") before she goes to the
 * bed; the partner joins her there by coming within {@link #JOIN_DISTANCE} for
 * {@link #JOIN_DELAY} ticks. All her options are free.
 */
public class BiaEntity extends BaseGirlEntity {
    public static final String ANIMATION_FILE = "bia/bia";
    public static final String TALK = "talk";
    public static final String HEAD_PAT = "headpat";
    public static final String STRIP = "strip";
    public static final String DRESS_UP = "dressup";
    public static final String ANAL = "anal";
    public static final String DOGGY = "doggy";
    /** 1.12.2 {@code handleAnalState}: the partner must come this close ... */
    public static final double JOIN_DISTANCE = 1.0;
    /** ... and stay for this many ticks ({@code contactCountdown = 22}). */
    public static final int JOIN_DELAY = 22;
    /** How long the partner has to pick from her menu after the talk. */
    public static final int CHOICE_TICKS = 600;
    public static final int HARD_VARIANTS = 3;

    private static final AnimTable ANIMS = new AnimTable("bia")
            .once(Action.STRIP, "strip")
            .once(Action.BOW, "bowcharge")
            .loop(Action.RIDE, "ride")
            .loop(Action.SIT, "sit")
            .once(Action.THROW_PEARL, "throwpearl")
            .loop(Action.DOWNED, "downed")
            // the NPC plays talk_horny2 and talk_idle2; the player form had the long versions
            .once(Action.TALK_HORNY, "talk_horny2")
            .loop(Action.TALK_IDLE, "talk_idle2")
            .once(Action.TALK_RESPONSE, "talk_response")
            .once(Action.HEAD_PAT, "headpat")
            .once(Action.ANAL_PREPARE, "anal_prepare")
            .loop(Action.ANAL_WAIT, "anal_wait")
            .once(Action.ANAL_START, "anal_start")
            .loop(Action.ANAL_SLOW, "anal_slow")
            .loop(Action.ANAL_FAST, "anal_fast")
            .once(Action.ANAL_CUM, "anal_cum")
            .once(Action.SITDOWN, "sitdown")
            .loop(Action.SITDOWNIDLE, "sitdownidle")
            .loop(Action.PRONE_DOGGY_INTRO, "prone_doggy_intro")
            .loop(Action.PRONE_DOGGY_INSERT, "prone_doggy_insert")
            .loop(Action.PRONE_DOGGY_SOFT, "prone_doggy_soft")
            .once(Action.PRONE_DOGGY_CUM, "prone_doggy_cum");
    private static final AnimTable.Anim[] HARD = ANIMS.variants("prone_doggy_hard", 1, HARD_VARIANTS, false);
    private static final AnimTable.Anim[] ATTACKS = ANIMS.variants("attack", 0, 3, false);

    /** Loops that only end on player input (or, for TALK_IDLE, a timeout). */
    private static final Set<Action> INPUT_LOOPS = EnumSet.of(
            Action.ANAL_WAIT, Action.ANAL_SLOW, Action.SITDOWNIDLE, Action.PRONE_DOGGY_INTRO,
            Action.PRONE_DOGGY_SOFT, Action.SIT, Action.RIDE, Action.DOWNED);

    private static final RawAnimation IDLE = ANIMS.looping("idle");
    private static final RawAnimation WALK = ANIMS.looping("walk");
    private static final RawAnimation FAST_WALK = ANIMS.looping("fastwalk");
    private static final RawAnimation RUN = ANIMS.looping("run");
    private static final RawAnimation NONE = ANIMS.looping("null");
    private static final RawAnimation EYES = ANIMS.looping("fhappy");
    private static final double RUN_SPEED = 0.17;
    private static final double FAST_WALK_SPEED = 0.09;

    /** CLIENT: the attack count the action controller last started a swing for. */
    private int shownAttack = -1;
    /** CLIENT: the hard variant the action controller last started. */
    private int shownVariant = -1;

    public BiaEntity(EntityType<? extends BiaEntity> type, Level level) {
        super(type, level);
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
            case PRONE_DOGGY_HARD -> HARD[Math.floorMod(this.getVariant(), HARD_VARIANTS)];
            default -> ANIMS.get(action);
        };
    }

    // ------------------------------------------------------------------ companion lines

    /** Bia's own lines; 1.12.2 had them in the lang file but never used them. */
    @Override
    protected String companionDialogue(String line) {
        return "bia.dialogue." + ("followme".equals(line) ? "letsgo" : line);
    }

    @Override
    protected void onArriveHome() {
        this.speak("bia.dialogue.livinghere");
        this.serverSound("girls.bia.breath", this.getRandom().nextInt(4), 1.0F);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        // 1.12.2: 0-3 brown wool
        if (this.level() instanceof ServerLevel level) {
            int count = this.getRandom().nextInt(4);
            if (count > 0) {
                this.spawnAtLocation(level, new ItemStack(Items.BROWN_WOOL, count));
            }
        }
    }

    // ------------------------------------------------------------------ menu and scenes

    @Override
    protected List<GirlOption> sceneOptions(Player player) {
        if (this.isInScene()) {
            return this.getCurrentAction() == Action.TALK_IDLE
                    ? List.of(new GirlOption(ANAL, List.of(), true), new GirlOption(DOGGY, List.of(), true))
                    : List.of();
        }
        return List.of(
                this.isDressed() ? new GirlOption(STRIP, List.of(), false) : new GirlOption(DRESS_UP, List.of(), false),
                new GirlOption(TALK, List.of(), true),
                new GirlOption(HEAD_PAT, List.of(), true));
    }

    @Override
    protected boolean partnerMenuDuring(Action action) {
        return action == Action.TALK_IDLE;
    }

    @Override
    protected void startOption(ServerPlayer player, GirlOption option) {
        switch (option.id()) {
            case TALK -> {
                this.setSceneId(TALK);
                this.beginScene(player, Action.TALK_HORNY);
            }
            case HEAD_PAT -> {
                this.setSceneId(HEAD_PAT);
                this.beginScene(player, Action.HEAD_PAT);
            }
            case ANAL, DOGGY -> {
                this.setSceneId(option.id());
                this.setCurrentAction(Action.TALK_RESPONSE);
            }
            case STRIP, DRESS_UP -> this.setCurrentAction(Action.STRIP);
            default -> {
            }
        }
    }

    /** A transformed player and their partner already chose, so the talk is skipped. */
    @Override
    public void startFormScene(ServerPlayer partner, String scene) {
        if (HEAD_PAT.equals(scene)) {
            super.startFormScene(partner, scene);
        } else {
            this.setSceneId(scene);
            this.beginScene(partner, Action.TALK_RESPONSE);
        }
    }

    /** After her answer: walk to the bed for the chosen scene (1.12.2 {@code goToSexBed}). */
    private void goToBed() {
        boolean anal = ANAL.equals(this.getSceneId());
        if (!(this.getPartner() instanceof ServerPlayer partner)
                || !this.leadToBed(partner, anal ? BedSearch.BED_EDGE : BedSearch.BED_EDGE_ALONG,
                        anal ? Action.ANAL_PREPARE : Action.SITDOWN)) {
            this.noBed();
            this.endScene();
        }
    }

    private void noBed() {
        this.speak("jenny.dialogue.nobedinsight");
        this.serverSound("girls.bia.breath", 2, 1.0F);
    }

    @Override
    protected void onBedUnreachable() {
        this.noBed();
    }

    @Override
    protected Action nextAfter(Action finished) {
        return switch (finished) {
            case TALK_HORNY -> Action.TALK_IDLE;
            case ANAL_PREPARE -> Action.ANAL_WAIT;
            case ANAL_START -> Action.ANAL_SLOW;
            case SITDOWN -> Action.SITDOWNIDLE;
            default -> super.nextAfter(finished);
        };
    }

    @Override
    public OptionalInt actionLength(Action action) {
        if (action == Action.TALK_IDLE) {
            return OptionalInt.of(CHOICE_TICKS);
        }
        return INPUT_LOOPS.contains(action) ? OptionalInt.empty() : super.actionLength(action);
    }

    @Override
    protected void onActionTick(Action action, int ticks) {
        switch (action) {
            case STRIP -> {
                if (this.isKeyframe(action, ticks, "becomeNude")) {
                    this.setDressed(!this.isDressed());
                }
            }
            case TALK_RESPONSE -> {
                if (this.isLastTick(action, ticks)) { // talk_responseDone
                    this.goToBed();
                }
            }
            case ANAL_PREPARE -> {
                if (ticks == 0) {
                    this.setDressed(false); // 1.12.2: setOutfitIndex(0) on arrival
                }
            }
            case ANAL_WAIT -> {
                if (this.partnerJoined(JOIN_DISTANCE, JOIN_DELAY)) {
                    this.turnPartner(0.0F, 40.0F); // behind her, looking down at her
                    this.setCurrentAction(Action.ANAL_START);
                }
            }
            case SITDOWNIDLE -> {
                if (this.partnerJoined(JOIN_DISTANCE, JOIN_DELAY)) {
                    this.setDressed(false);
                    this.stepForward(1.0); // onto the bed (1.12.2 moved her target 1 block on)
                    this.turnPartner(0.0F, 60.0F);
                    this.setCurrentAction(Action.PRONE_DOGGY_INTRO);
                }
            }
            case PRONE_DOGGY_HARD -> {
                if (ticks == 0) {
                    // every hard cycle picks another variant (1.12.2 hardLoopVariant)
                    int next = this.getRandom().nextInt(HARD_VARIANTS - 1);
                    this.setVariant(next >= this.getVariant() ? next + 1 : next);
                }
            }
            default -> {
            }
        }
    }

    @Override
    protected @Nullable Action slowFor(Action action) {
        return switch (action) {
            case ANAL_FAST -> Action.ANAL_SLOW;
            case PRONE_DOGGY_HARD -> Action.PRONE_DOGGY_SOFT;
            default -> null;
        };
    }

    @Override
    protected void onSceneInput(ServerPlayer partner, SceneInput input) {
        Action current = this.getCurrentAction();
        switch (input) {
            case FASTER -> {
                if (current == Action.PRONE_DOGGY_INTRO) {
                    this.setCurrentAction(Action.PRONE_DOGGY_INSERT);
                } else if (!this.requestFaster(Action.ANAL_SLOW, Action.ANAL_FAST)) {
                    this.requestFaster(Action.PRONE_DOGGY_SOFT, Action.PRONE_DOGGY_HARD);
                }
            }
            case FINISH -> {
                Action cum = switch (current) {
                    case ANAL_SLOW, ANAL_FAST -> Action.ANAL_CUM;
                    case PRONE_DOGGY_SOFT, PRONE_DOGGY_HARD -> Action.PRONE_DOGGY_CUM;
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
        controllers.add(new AnimationController<BiaEntity>("movement", 5, test -> {
            if (this.getCurrentAction() != Action.NULL) {
                return test.setAndContinue(NONE);
            }
            if (test.isMoving()) {
                double dx = this.getX() - this.xo;
                double dz = this.getZ() - this.zo;
                double speed = Math.sqrt(dx * dx + dz * dz);
                return test.setAndContinue(speed > RUN_SPEED ? RUN : speed > FAST_WALK_SPEED ? FAST_WALK : WALK);
            }
            return test.setAndContinue(IDLE);
        }));
        controllers.add(this.withKeyframes(new AnimationController<BiaEntity>("action", 2, test -> {
            Action action = this.getCurrentAction();
            if (action == Action.ATTACK && this.getAttackCount() != this.shownAttack) {
                this.shownAttack = this.getAttackCount();
                test.controller().reset();
            }
            if (action == Action.PRONE_DOGGY_HARD && this.getVariant() != this.shownVariant) {
                this.shownVariant = this.getVariant();
                test.controller().reset();
            }
            AnimTable.Anim anim = this.anim(action);
            test.controller().setTransitionTicks(action.transitionTick);
            return test.setAndContinue(anim == null ? NONE : anim.raw());
        })));
        controllers.add(new AnimationController<BiaEntity>("eyes", 0, test -> {
            Action action = this.getCurrentAction();
            return test.setAndContinue(action == Action.NULL && action.autoBlink ? EYES : NONE);
        }));
    }

    // ------------------------------------------------------------------ keyframes (client)

    private static final String B = "girls.bia.";

    /**
     * Port of the 1.12.2 sound listener: sounds, dialogue and the horny meter. The scene steps it
     * made on the client (talk_hornyDone, anal_prepareDone, sitdownDone, doggySwitch, ...) run on
     * the server instead.
     */
    @Override
    protected void onKeyframe(String event) {
        switch (event) {
            case "attackSound" -> this.play(SoundEvents.PLAYER_ATTACK_STRONG, 1.0F);
            case "stripMSG1" -> {
                this.say("bia.dialogue.hihi");
                this.randomSound(B + "giggle");
            }
            case "sexUiOn", "openSexUI" -> this.meterShow();
            case "talk_hornyMSG1" -> {
                this.say("bia.dialogue.heya");
                this.randomSound(B + "hey");
            }
            case "talk_hornyMSG2" -> {
                this.say("bia.dialogue.horny");
                this.sound(B + "giggle", 2);
            }
            case "talk_hornyMSG3" -> {
                this.say("bia.dialogue.so");
                this.sound(B + "breath", 0);
            }
            case "talk_hornyMSG4" -> {
                this.say("bia.dialogue.fun");
                this.sound(B + "huh", 0);
            }
            case "talk_responseMSG1" -> {
                this.say("bia.dialogue.huh");
                this.sound(B + "huh", 2);
            }
            case "talk_responseMSG2" -> {
                this.say("bia.dialogue.iuhm");
                this.sound(B + "breath", 1);
            }
            case "talk_responseMSG3" -> {
                this.say("bia.dialogue.yes");
                this.sound(B + "giggle", 0);
            }
            case "anal_prepareMSG1" -> this.sound("misc.plob", 0);
            case "anal_prepareMSG2" -> this.sound("misc.bedrustle", 0);
            case "anal_prepareDone" -> this.meterReset();
            case "anal_startMSG1" -> {
                this.sound(B + "mmm", 3);
                this.sound("misc.pounding", 34);
            }
            case "anal_fastMSG1", "anal_slowMSG1", "anal_startMSG2" -> {
                this.meterAdd("anal_fastMSG1".equals(event) ? 0.04 : 0.02);
                this.randomSound("misc.pounding", 0.5F);
                this.randomSound(B + "ahh");
            }
            case "anal_startDone" -> this.meterShow();
            case "anal_cumMSG2" -> this.randomSound(B + "ahh");
            case "blackScreen", "anal_cumBlackScreen" -> this.fadeToBlack();
            case "doggy_cumDone", "anal_cumDone" -> {
                this.meterReset();
                this.meterHide();
            }
            case "headpatMSG1" -> {
                this.say("bia.dialogue.headpats");
                this.sound(B + "breath", 0);
            }
            case "headpatMSG2" -> {
                this.say("bia.dialogue.hmm");
                this.sound(B + "mmm", 0);
            }
            case "headpatMSG3" -> {
                this.say("bia.dialogue.huh2");
                this.sound(B + "huh", 0);
            }
            case "headpatMSG4" -> {
                this.say("bia.dialogue.thankyou");
                this.sound(B + "giggle", 1);
            }
            case "sitdownMSG1" -> {
                this.say("bia.dialogue.comehere");
                this.randomSound(B + "breath");
            }
            case "slide" -> {
                this.randomSound("misc.slide");
                this.meterAdd(0.005);
            }
            case "pound" -> this.randomSound("misc.pounding");
            case "doggyMoan" -> {
                this.randomSound(B + (this.getRandom().nextBoolean() ? "ahh" : "mmm"));
                this.meterAdd(0.04);
            }
            case "cum" -> this.randomSound("misc.inserts", 6.0F);
            case "orgasm1" -> this.sound(B + "mmm", 6);
            case "orgasm2" -> this.sound(B + "mmm", 7);
            default -> {
            }
        }
    }
}
