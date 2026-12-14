package com.trolmastercard.sexmod.entity;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Ellie, ported from 1.12.2's {@code EllieEntity}.
 * <p>
 * Scene graph (all transitions run on the server; see {@link BaseGirlEntity}):
 * <pre>
 * facefuck   CARRY_INTRO -> CARRY_SLOW (variants 1-4) <-> CARRY_FAST -> CARRY_CUM      (dressed only)
 * cowgirl    walk to bed -> SITDOWN -> SITDOWNIDLE -> COWGIRLSTART -> COWGIRLSLOW <-> COWGIRLFAST -> COWGIRLCUM
 * missionary walk to bed -> SITDOWN -> SITDOWNIDLE -> MISSIONARY_START -> MISSIONARY_SLOW <-> MISSIONARY_FAST -> MISSIONARY_CUM
 * dressup    STRIP (no partner)                                                       (nude only)
 * </pre>
 * In 1.12.2 the NPC reached cowgirl and missionary only through the horny-potion dash and hug,
 * which the port leaves out (see {@code CONTENT-EXCLUSIONS.md}). Here they are menu options: she
 * leads her partner to the nearest bed, sits down, and starts once the partner comes within
 * {@link #JOIN_DISTANCE}. Sneak toggles the slow/fast loop, jump finishes. All her scenes are free,
 * as in 1.12.2.
 */
public class EllieEntity extends BaseGirlEntity {
    public static final String ANIMATION_FILE = "ellie/ellie";
    public static final String FACE_FUCK = "facefuck";
    public static final String COWGIRL = "cowgirl";
    public static final String MISSIONARY = "missionary";
    public static final String DRESS_UP = "dressup";
    /** 1.12.2 {@code handleSitTransition}: the partner starts the bed scene by coming this close. */
    public static final double JOIN_DISTANCE = 1.5;
    /** Number of {@code carry_slow} variants. */
    public static final int CARRY_VARIANTS = 4;

    private static final Map<Action, Anim> ANIMATIONS = new EnumMap<>(Action.class);
    /** Loops that only end on player input. */
    private static final Set<Action> INPUT_LOOPS = EnumSet.of(
            Action.SITDOWNIDLE, Action.COWGIRLSLOW, Action.MISSIONARY_SLOW, Action.CARRY_SLOW,
            Action.SIT, Action.RIDE, Action.DOWNED);

    static {
        once(Action.STRIP, "strip");
        once(Action.SITDOWN, "sitdown");
        loop(Action.SITDOWNIDLE, "sitdownidle");
        once(Action.COWGIRLSTART, "cowgirlstart");
        loop(Action.COWGIRLSLOW, "cowgirlslow2");
        loop(Action.COWGIRLFAST, "cowgirlfast");
        once(Action.COWGIRLCUM, "cowgirlcum");
        once(Action.MISSIONARY_START, "missionary_start");
        loop(Action.MISSIONARY_SLOW, "missionary_slow");
        loop(Action.MISSIONARY_FAST, "missionary_fast");
        once(Action.MISSIONARY_CUM, "missionary_cum");
        once(Action.CARRY_INTRO, "carry_intro");
        loop(Action.CARRY_FAST, "carry_fast");
        once(Action.CARRY_CUM, "carry_cum");
        once(Action.BOW, "bowcharge");
        loop(Action.RIDE, "ride");
        loop(Action.SIT, "sit");
        once(Action.THROW_PEARL, "throwpearl");
        loop(Action.DOWNED, "downed");
    }

    private static final Anim[] CARRY_SLOW = new Anim[CARRY_VARIANTS];
    private static final Anim[] ATTACKS = new Anim[3];

    static {
        for (int i = 0; i < CARRY_VARIANTS; i++) {
            CARRY_SLOW[i] = new Anim("animation.ellie.carry_slow" + (i + 1), true);
        }
        for (int i = 0; i < ATTACKS.length; i++) {
            ATTACKS[i] = new Anim("animation.ellie.attack" + i, false);
        }
    }

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.ellie.idle");
    private static final RawAnimation CROUCH_IDLE = RawAnimation.begin().thenLoop("animation.ellie.crouchidle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.ellie.walk");
    private static final RawAnimation FAST_WALK = RawAnimation.begin().thenLoop("animation.ellie.fastwalk");
    private static final RawAnimation CROUCH_WALK = RawAnimation.begin().thenLoop("animation.ellie.crouchwalk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop("animation.ellie.run");
    private static final RawAnimation NONE = RawAnimation.begin().thenLoop("animation.ellie.null");
    private static final RawAnimation EYES = RawAnimation.begin().thenLoop("animation.ellie.eyes");
    /** Horizontal blocks per tick, measured on the client, above which she runs (as Jenny). */
    private static final double RUN_SPEED = 0.17;
    private static final double FAST_WALK_SPEED = 0.09;

    /** CLIENT: the attack count the action controller last started a swing for. */
    private int shownAttack = -1;

    public EllieEntity(EntityType<? extends EllieEntity> type, Level level) {
        super(type, level);
    }

    private static void once(Action action, String name) {
        ANIMATIONS.put(action, new Anim("animation.ellie." + name, false));
    }

    private static void loop(Action action, String name) {
        ANIMATIONS.put(action, new Anim("animation.ellie." + name, true));
    }

    @Override
    public String animationFile() {
        return ANIMATION_FILE;
    }

    @Override
    public @Nullable String animationFor(Action action) {
        Anim anim = this.anim(action);
        return anim == null ? null : anim.name;
    }

    private @Nullable Anim anim(Action action) {
        return switch (action) {
            case ATTACK -> ATTACKS[Math.floorMod(this.getAttackCount(), ATTACKS.length)];
            case CARRY_SLOW -> CARRY_SLOW[Math.floorMod(this.getVariant(), CARRY_VARIANTS)];
            default -> ANIMATIONS.get(action);
        };
    }

    // ------------------------------------------------------------------ companion lines

    /** Ellie's own lang keys; 1.12.2 hard-coded "stay safe darling~" when sent home. */
    @Override
    protected String companionDialogue(String line) {
        return "ellie.dialogue." + (GO_HOME.equals(line) ? STOP_FOLLOW : line);
    }

    @Override
    protected void companionSound(String line) {
        if (GO_HOME.equals(line)) {
            this.serverSound("girls.ellie.sigh", 1, 6.0F);
        }
    }

    @Override
    protected void onArriveHome() {
        this.speak("ellie.dialogue.residing");
        this.serverSound("girls.ellie.huh", 0, 6.0F);
    }

    // ------------------------------------------------------------------ menu and scenes

    @Override
    protected List<GirlOption> sceneOptions(Player player) {
        GirlOption first = this.isDressed()
                ? new GirlOption(FACE_FUCK, List.of(), true)
                : new GirlOption(DRESS_UP, List.of(), false);
        return List.of(first, new GirlOption(COWGIRL, List.of(), true), new GirlOption(MISSIONARY, List.of(), true));
    }

    @Override
    protected void startOption(ServerPlayer player, GirlOption option) {
        switch (option.id()) {
            case FACE_FUCK -> {
                this.setSceneId(FACE_FUCK);
                this.beginScene(player, Action.CARRY_INTRO);
                this.turnPartner(180.0F, 75.0F); // held above her: look down at her
            }
            case COWGIRL, MISSIONARY -> {
                if (this.leadToBed(player, BedSearch.BED_END, Action.SITDOWN)) {
                    this.setSceneId(option.id());
                    // 1.12.2's hugselected lines, said as she sets off
                    this.speak("ellie.dialogue.iknow");
                    this.speak("ellie.dialogue.followmedarling");
                    this.serverSound("girls.ellie.giggle", 3, 6.0F);
                } else {
                    this.noBed();
                }
            }
            case DRESS_UP -> this.setCurrentAction(Action.STRIP);
            default -> {
            }
        }
    }

    private void noBed() {
        this.speak("ellie.dialogue.nobed");
        this.serverSound("girls.ellie.sigh", 0, 6.0F);
    }

    @Override
    protected void onBedUnreachable() {
        this.noBed();
    }

    @Override
    protected Action nextAfter(Action finished) {
        return switch (finished) {
            case CARRY_INTRO -> Action.CARRY_SLOW;
            case SITDOWN -> Action.SITDOWNIDLE;
            case COWGIRLSTART -> Action.COWGIRLSLOW;
            case MISSIONARY_START -> Action.MISSIONARY_SLOW;
            default -> Action.NULL;
        };
    }

    @Override
    public OptionalInt actionLength(Action action) {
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
            case SITDOWNIDLE -> {
                Player partner = this.getPartner();
                if (partner != null && this.horizontalDistanceTo(partner) <= JOIN_DISTANCE) {
                    // 1.12.2 startActionFromHandState: both bed scenes undress her
                    this.setDressed(false);
                    if (MISSIONARY.equals(this.getSceneId())) {
                        this.turnPartner(0.0F, 60.0F); // over her, looking down
                        this.setCurrentAction(Action.MISSIONARY_START);
                    } else {
                        this.turnPartner(180.0F, -40.0F); // on the back, looking up at her
                        this.setCurrentAction(Action.COWGIRLSTART);
                    }
                }
            }
            case CARRY_SLOW -> {
                // carry_slowDone re-rolls the variant, never the same twice (1.12.2 carryVariant)
                if (this.isKeyframe(action, ticks, "carry_slowDone")) {
                    int next = this.getRandom().nextInt(CARRY_VARIANTS - 1);
                    this.setVariant(next >= this.getVariant() ? next + 1 : next);
                    this.restartActionTimer();
                }
            }
            default -> {
            }
        }
    }

    private double horizontalDistanceTo(Player player) {
        double dx = player.getX() - this.getX();
        double dz = player.getZ() - this.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    @Override
    protected @Nullable Action slowFor(Action action) {
        return switch (action) {
            case COWGIRLFAST -> Action.COWGIRLSLOW;
            case MISSIONARY_FAST -> Action.MISSIONARY_SLOW;
            case CARRY_FAST -> Action.CARRY_SLOW;
            default -> null;
        };
    }

    @Override
    protected void onSceneInput(ServerPlayer partner, SceneInput input) {
        Action current = this.getCurrentAction();
        switch (input) {
            case FASTER -> {
                if (!this.requestFaster(Action.COWGIRLSLOW, Action.COWGIRLFAST)
                        && !this.requestFaster(Action.MISSIONARY_SLOW, Action.MISSIONARY_FAST)) {
                    this.requestFaster(Action.CARRY_SLOW, Action.CARRY_FAST);
                }
            }
            case FINISH -> {
                Action cum = switch (current) {
                    case COWGIRLSLOW, COWGIRLFAST -> Action.COWGIRLCUM;
                    case MISSIONARY_SLOW, MISSIONARY_FAST -> Action.MISSIONARY_CUM;
                    case CARRY_SLOW, CARRY_FAST -> Action.CARRY_CUM;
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

    /** 1.12.2 {@code isBedBlocked}: a block two above her makes her crouch. */
    private boolean isCrouched() {
        return !this.level().getBlockState(this.blockPosition().above(2)).isAir();
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<EllieEntity>("movement", 5, test -> {
            if (this.getCurrentAction() != Action.NULL) {
                return test.setAndContinue(NONE);
            }
            boolean crouched = this.isCrouched();
            if (test.isMoving()) {
                if (crouched) {
                    return test.setAndContinue(CROUCH_WALK);
                }
                double dx = this.getX() - this.xo;
                double dz = this.getZ() - this.zo;
                double speed = Math.sqrt(dx * dx + dz * dz);
                return test.setAndContinue(speed > RUN_SPEED ? RUN : speed > FAST_WALK_SPEED ? FAST_WALK : WALK);
            }
            return test.setAndContinue(crouched ? CROUCH_IDLE : IDLE);
        }));
        controllers.add(this.withKeyframes(new AnimationController<EllieEntity>("action", 2, test -> {
            Action action = this.getCurrentAction();
            if (action == Action.ATTACK && this.getAttackCount() != this.shownAttack) {
                this.shownAttack = this.getAttackCount();
                test.controller().reset();
            }
            if (action == Action.CARRY_SLOW) {
                this.meterShow(); // 1.12.2 showHornyMeter: always on during the carry loop
            }
            Anim anim = this.anim(action);
            test.controller().setTransitionTicks(action.transitionTick);
            return test.setAndContinue(anim == null ? NONE : anim.raw);
        })));
        controllers.add(new AnimationController<EllieEntity>("eyes", 0, test -> {
            Action action = this.getCurrentAction();
            return test.setAndContinue(action == Action.NULL && action.autoBlink ? EYES : NONE);
        }));
    }

    // ------------------------------------------------------------------ keyframes (client)

    private static final String E = "girls.ellie.";

    /**
     * Port of the 1.12.2 sound listener: sounds, dialogue and the horny meter. Scene transitions
     * it made on the client run on the server instead; the hug and dash keyframes are not used
     * (see the class comment).
     */
    @Override
    protected void onKeyframe(String event) {
        switch (event) {
            case "attackSound" -> this.play(SoundEvents.PLAYER_ATTACK_STRONG, 1.0F);
            case "sitdownMSG1" -> {
                this.randomSound(E + "cometomommy", 0.5F);
                this.say("ellie.dialogue.cometomommy");
            }
            case "cowgirlStartMSG0" -> this.sound(E + "giggle", 4, 6.0F);
            case "cowgirlStartMSG1" -> {
                this.say("ellie.dialogue.like");
                this.meterReset();
            }
            case "cowgirlStartMSG2" -> {
                this.randomSound(E + "ahh", 6.0F);
                this.randomSound("misc.pounding", 0.75F);
                this.meterAdd(0.02);
            }
            case "cowgirlStartDone", "missionary_startDone", "openSexUi", "sexUI" -> this.meterShow();
            case "cowgirlfastMSG1" -> {
                this.randomSound(E + "ahh", 6.0F);
                this.randomSound("misc.pounding", 0.75F);
                this.meterAdd(0.04);
            }
            case "cowgirlfastdomMSG1" -> {
                this.randomSound("misc.pounding", 0.75F);
                this.meterAdd(0.2);
            }
            case "cowgirlcumMSG1" -> {
                this.randomSound(E + "ahh", 6.0F);
                this.randomSound("misc.pounding", 0.75F);
            }
            case "cowgirlcumMSG2" -> {
                this.sound(E + "moan", 5, 3.0F);
                this.randomSound("misc.pounding", 0.75F);
            }
            case "cowgirlcumMSG3" -> this.randomSound("misc.pounding", 0.75F);
            case "cowgirlcumMSG4" -> this.meterHide();
            case "cowgirlcumMSG5", "missionary_cumMSG2" -> {
                this.randomSound(E + "goodboy", 0.5F);
                this.say("ellie.dialogue.goodboy");
            }
            case "cowgirlcumMSG6", "blackScreen" -> this.fadeToBlack();
            case "missionary_cumDone", "cowgirlcumDone", "carry_cumDone" -> {
                this.meterReset();
                this.meterHide();
            }
            case "missionary_slowMSG1" -> {
                this.randomSound("misc.pounding");
                boolean moan = this.getRandom().nextBoolean() && this.getRandom().nextBoolean();
                this.randomSound(E + (moan ? "moan" : "ahh"), 6.0F);
                this.meterAdd(0.02);
            }
            case "missionary_fastMSG1" -> {
                this.randomSound("misc.pounding");
                boolean ahh = !this.getRandom().nextBoolean() && !this.getRandom().nextBoolean();
                this.randomSound(E + (ahh ? "ahh" : "moan"), 6.0F);
                this.meterAdd(0.05);
            }
            case "bedRustle" -> {
                this.randomSound("misc.pounding");
                this.sound("misc.bedrustle", 0);
            }
            case "bedRustle1" -> this.sound("misc.bedrustle", 1);
            case "missionary_cumMSG1" -> this.randomSound(E + "ahh", 6.0F);
            case "carry_introMSG1" -> {
                this.say("ellie.dialogue.hungry");
                this.randomSound(E + "hmph", 6.0F);
            }
            case "carry_introMSG2" -> {
                this.say("ellie.dialogue.heh");
                this.sound(E + "giggle", 3, 6.0F);
            }
            case "lipsound" -> {
                this.randomSound("girls.allie.lipsound"); // 1.12.2 plays Allie's lip sounds here
                this.meterAdd(0.02);
            }
            case "cum" -> {
                this.randomSound("misc.inserts", 6.0F);
                this.randomSound("misc.pounding");
            }
            case "pound" -> {
                this.randomSound("misc.pounding");
                this.meterAdd(0.04);
            }
            default -> {
            }
        }
    }

    private record Anim(String name, boolean loop, RawAnimation raw) {
        Anim(String name, boolean loop) {
            this(name, loop, loop ? RawAnimation.begin().thenLoop(name) : RawAnimation.begin().thenPlayAndHold(name));
        }
    }
}
