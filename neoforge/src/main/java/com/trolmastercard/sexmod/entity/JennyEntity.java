package com.trolmastercard.sexmod.entity;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Jenny: the first girl ported to 26.1.2.
 * <p>
 * Scene graph (all transitions run on the server; see {@link BaseGirlEntity}):
 * <pre>
 * blowjob  PAYMENT -> STARTBLOWJOB -> SUCKBLOWJOB <-> THRUSTBLOWJOB -> CUMBLOWJOB
 * boobjob  PAYMENT -> [STRIP] -> PAIZURI_START -> PAIZURI_SLOW <-> PAIZURI_FAST -> PAIZURI_CUM
 * doggy    PAYMENT -> walk to bed -> STARTDOGGY -> WAITDOGGY -> (partner close) DOGGYSTART
 *          -> DOGGYSLOW <-> DOGGYFAST -> DOGGYCUM
 * strip    PAYMENT -> STRIP            dressup  STRIP (no partner, free)
 * </pre>
 * Sneak toggles the slow/fast loop, jump finishes. Prices match 1.12.2.
 */
public class JennyEntity extends BaseGirlEntity {
    public static final String ANIMATION_FILE = "jenny/jenny";
    /** How close the partner must come while she waits on the bed for doggy to start. */
    public static final double JOIN_DISTANCE = 1.0;

    /** Action -> animation name and whether it loops. */
    private static final Map<Action, Anim> ANIMATIONS = new EnumMap<>(Action.class);
    /** Loops that only end on player input. */
    private static final Set<Action> INPUT_LOOPS = EnumSet.of(
            Action.SUCKBLOWJOB, Action.PAIZURI_SLOW, Action.WAITDOGGY, Action.DOGGYSLOW,
            Action.WAVE_IDLE, Action.SIT, Action.RIDE, Action.DOWNED);

    static {
        once(Action.STRIP, "strip");
        once(Action.PAYMENT, "payment");
        once(Action.STARTBLOWJOB, "blowjobintro");
        loop(Action.SUCKBLOWJOB, "blowjobsuck");
        loop(Action.THRUSTBLOWJOB, "blowjobthrust");
        once(Action.CUMBLOWJOB, "blowjobcum");
        once(Action.STARTDOGGY, "doggygoonbed");
        loop(Action.WAITDOGGY, "doggywait");
        once(Action.DOGGYSTART, "doggystart");
        loop(Action.DOGGYSLOW, "doggyslow");
        loop(Action.DOGGYFAST, "doggyfast_soft");
        once(Action.DOGGYCUM, "doggycum");
        once(Action.BOW, "bowcharge");
        loop(Action.RIDE, "ride");
        loop(Action.SIT, "sit");
        once(Action.THROW_PEARL, "throwpearl");
        loop(Action.DOWNED, "downed");
        once(Action.PAIZURI_START, "paizuri_start");
        loop(Action.PAIZURI_SLOW, "paizuri_slow");
        loop(Action.PAIZURI_FAST, "paizuri_fast");
        once(Action.PAIZURI_CUM, "paizuri_cum");
        once(Action.WAVE, "wave");
        loop(Action.WAVE_IDLE, "wave_idle");
    }

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.jenny.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.jenny.walk");
    private static final RawAnimation FAST_WALK = RawAnimation.begin().thenLoop("animation.jenny.fastwalk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop("animation.jenny.run");
    /** The three melee swings; {@code getAttackCount() % 3} picks one (0 is the stab). */
    private static final Anim[] ATTACKS = {
            new Anim("animation.jenny.attack0", false), new Anim("animation.jenny.attack1", false), new Anim("animation.jenny.attack2", false)};
    /** Horizontal blocks per tick, measured on the client from her position, above which she runs. */
    private static final double RUN_SPEED = 0.17;
    /** ... and above which she walks fast (following the master at a walk). */
    private static final double FAST_WALK_SPEED = 0.09;
    /** CLIENT: the attack count the action controller last started a swing for. */
    private int shownAttack = -1;
    private static final RawAnimation NONE = RawAnimation.begin().thenLoop("animation.jenny.null");
    private static final RawAnimation BLINK = RawAnimation.begin().thenLoop("animation.jenny.fhappy");

    public JennyEntity(EntityType<? extends JennyEntity> type, Level level) {
        super(type, level);
    }

    private static void once(Action action, String name) {
        ANIMATIONS.put(action, new Anim("animation.jenny." + name, false));
    }

    private static void loop(Action action, String name) {
        ANIMATIONS.put(action, new Anim("animation.jenny." + name, true));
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
        return action == Action.ATTACK ? ATTACKS[Math.floorMod(this.getAttackCount(), ATTACKS.length)] : ANIMATIONS.get(action);
    }

    // ------------------------------------------------------------------ menu and scenes

    @Override
    protected List<GirlOption> sceneOptions(Player player) {
        GirlOption clothes = this.isDressed()
                ? new GirlOption("strip", List.of(new ItemStack(Items.GOLD_INGOT, 1)), true)
                : new GirlOption("dressup", List.of(), false);
        return List.of(
                new GirlOption("blowjob", List.of(new ItemStack(Items.EMERALD, 3)), true),
                new GirlOption("boobjob", List.of(new ItemStack(Items.ENDER_PEARL, 2)), true),
                new GirlOption("doggy", List.of(new ItemStack(Items.DIAMOND, 2)), true),
                clothes);
    }

    @Override
    protected void startOption(ServerPlayer player, GirlOption option) {
        this.setSceneId(option.id());
        if (option.needsPartner()) {
            this.beginScene(player, Action.PAYMENT);
        } else {
            this.setCurrentAction(Action.STRIP);
        }
    }

    @Override
    protected Action nextAfter(Action finished) {
        String scene = this.getSceneId();
        return switch (finished) {
            case PAYMENT -> switch (scene) {
                case "blowjob" -> Action.STARTBLOWJOB;
                case "boobjob" -> this.isDressed() ? Action.STRIP : Action.PAIZURI_START;
                case "doggy" -> Action.NULL; // she walks to the bed first: see goToBed
                case "strip" -> Action.STRIP;
                default -> Action.NULL;
            };
            case STRIP -> "boobjob".equals(scene) ? Action.PAIZURI_START : Action.NULL;
            case STARTBLOWJOB -> Action.SUCKBLOWJOB;
            case PAIZURI_START -> Action.PAIZURI_SLOW;
            case STARTDOGGY -> Action.WAITDOGGY;
            case DOGGYSTART -> Action.DOGGYSLOW;
            case WAVE -> Action.WAVE_IDLE;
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
            case PAYMENT -> {
                if ("doggy".equals(this.getSceneId()) && this.isLastTick(action, ticks)) { // paymentDone
                    this.goToBed();
                }
            }
            case STARTDOGGY -> {
                if (ticks == 0) {
                    // 1.12.2 had her strip first when she was dressed (outfit index 0 for doggy);
                    // she stays undressed afterwards, as after a strip
                    this.setDressed(false);
                }
            }
            case WAITDOGGY -> {
                // 1.12.2 snapInPending: the scene starts once the partner steps up behind her
                if (this.partnerJoined(JOIN_DISTANCE, 0)) {
                    this.turnPartner(0.0F, 60.0F); // 1.12.2 positionPlayerRelative(0, 0, 0.4, 0, 60)
                    this.setCurrentAction(Action.DOGGYSTART);
                }
            }
            default -> {
            }
        }
    }

    /**
     * After the payment: walk to the free side of the nearest bed and climb on (1.12.2
     * {@code goToSexBed}, same side table as Bia's and Luna's bed edge), or say there is none.
     */
    private void goToBed() {
        if (!(this.getPartner() instanceof ServerPlayer partner)
                || !this.leadToBed(partner, BedSearch.BED_EDGE, Action.STARTDOGGY)) {
            this.noBed();
            this.endScene();
        }
    }

    private void noBed() {
        this.speak("jenny.dialogue.nobedinsight");
        this.serverSound(J + "hmph", 2, 1.0F);
    }

    @Override
    protected void onBedUnreachable() {
        this.noBed();
    }

    @Override
    protected @Nullable Action slowFor(Action action) {
        return switch (action) {
            case THRUSTBLOWJOB -> Action.SUCKBLOWJOB;
            case PAIZURI_FAST -> Action.PAIZURI_SLOW;
            case DOGGYFAST -> Action.DOGGYSLOW;
            default -> null;
        };
    }

    @Override
    protected void onSceneInput(ServerPlayer partner, SceneInput input) {
        Action current = this.getCurrentAction();
        if (input == SceneInput.FASTER) {
            if (!this.requestFaster(Action.SUCKBLOWJOB, Action.THRUSTBLOWJOB)
                    && !this.requestFaster(Action.PAIZURI_SLOW, Action.PAIZURI_FAST)) {
                this.requestFaster(Action.DOGGYSLOW, Action.DOGGYFAST);
            }
            return;
        }
        Action next = switch (input) {
            case FASTER -> null;
            case FINISH -> switch (current) {
                case SUCKBLOWJOB, THRUSTBLOWJOB -> Action.CUMBLOWJOB;
                case PAIZURI_SLOW, PAIZURI_FAST -> Action.PAIZURI_CUM;
                case DOGGYSLOW, DOGGYFAST -> Action.DOGGYCUM;
                default -> null;
            };
            case LEAVE -> null;
        };
        if (next != null) {
            this.setCurrentAction(next);
        }
    }

    // ------------------------------------------------------------------ animation (client)

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<JennyEntity>("movement", 5, test -> {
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
        }).setSoundKeyframeHandler(event -> {
            // idle carries a bare "idle" marker that 1.12.2 ignored as well
        }));
        controllers.add(this.withKeyframes(new AnimationController<JennyEntity>("action", 2, test -> {
            Action action = this.getCurrentAction();
            Anim anim = this.anim(action);
            if (action == Action.ATTACK && this.getAttackCount() != this.shownAttack) {
                // a new swing while the last one still shows: restart from its first frame
                this.shownAttack = this.getAttackCount();
                test.controller().reset();
            }
            test.controller().setTransitionTicks(action.transitionTick);
            return test.setAndContinue(anim == null ? NONE : anim.raw);
        })));
        controllers.add(new AnimationController<JennyEntity>("eyes", 0, test -> {
            Action action = this.getCurrentAction();
            return test.setAndContinue(action == Action.NULL && action.autoBlink ? BLINK : NONE); // as 1.12.2: idle only
        }));
    }

    // ------------------------------------------------------------------ keyframes (client)

    private static final String J = "girls.jenny.";
    private int fastMoanCount;

    /** Port of the 1.12.2 sound listener: sounds, dialogue and the horny meter. */
    @Override
    protected void onKeyframe(String event) {
        switch (event) {
            case "attackSound" -> this.play(net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_STRONG, 1.0F);
            case "stripMSG1" -> {
                this.say("jenny.dialogue.hihi");
                this.randomSound(J + "giggle");
            }
            case "paymentMSG1" -> {
                this.say("jenny.dialogue.huh");
                this.sound(J + "huh", 1);
            }
            case "paymentMSG2" -> {
                this.sound("misc.plob", 0, 0.5F);
                this.partnerSays(switch (this.getSceneId()) {
                    case "strip" -> "jenny.dialogue.showBobsandveganapls";
                    case "blowjob" -> "jenny.dialogue.giveblowjob";
                    case "doggy" -> "jenny.dialogue.givesex";
                    case "boobjob" -> "jenny.dialogue.givebooba";
                    default -> "jenny.dialogue.givesex";
                });
            }
            case "paymentMSG3" -> {
                this.say("jenny.dialogue.hehe");
                this.randomSound(J + "giggle");
            }
            case "paymentMSG4" -> this.sound("misc.plob", 0, 0.25F);
            case "sexUiOn" -> this.meterShow();
            case "bjiMSG1" -> {
                this.say("jenny.dialogue.blowjobtext1");
                this.sound(J + "mmm", 8);
                this.meterReset();
            }
            case "bjiMSG2" -> {
                this.say("jenny.dialogue.blowjobtext2");
                this.sound(J + "lightbreathing", 8);
            }
            case "bjiMSG3" -> {
                this.say("jenny.dialogue.blowjobtext3");
                this.sound(J + "aftersessionmoan", 0);
            }
            case "bjiMSG4" -> this.sound("misc.belljingle", 0);
            case "bjiMSG5" -> {
                this.say("jenny.dialogue.blowjobtext4");
                this.sound(J + "hmph", 1, 0.5F);
                this.meterReset();
            }
            case "bjiMSG6" -> {
                this.say("jenny.dialogue.blowjobtext5");
                this.sound(J + "lightbreathing", 8);
            }
            case "bjiMSG7" -> {
                this.say("jenny.dialogue.blowjobtext6");
                this.sound(J + "giggle", 4);
            }
            case "bjiMSG8" -> {
                this.partnerSays("jenny.dialogue.blowjobtext7");
                this.sound("misc.plob", 0, 0.5F);
            }
            case "bjiMSG9" -> {
                this.say("jenny.dialogue.blowjobtext8");
                this.sound(J + "giggle", 2);
            }
            case "bjiMSG11" -> {
                this.randomSound(J + "lipsound");
                this.meterAdd(0.02);
            }
            case "bjiMSG12" -> {
                if (this.getRandom().nextInt(5) == 0) {
                    this.randomSound(J + "bjmoan");
                }
                this.randomSound(J + "lipsound");
                this.meterAdd(0.02);
            }
            case "bjtMSG1" -> {
                this.randomSound(J + "mmm");
                this.randomSound(J + "lipsound");
                this.meterAdd(0.04);
            }
            case "bjiDone", "doggystartDone" -> this.meterShow();
            case "bjcMSG1" -> this.sound(J + "bjmoan", 1);
            case "bjcMSG2" -> {
                this.sound(J + "bjmoan", 7);
                this.meterHide();
            }
            case "bjcMSG3" -> this.sound(J + "aftersessionmoan", 1);
            case "bjcMSG4" -> this.sound(J + "lightbreathing", 0);
            case "bjcMSG5" -> this.sound(J + "lightbreathing", 1);
            case "bjcMSG6" -> this.sound(J + "lightbreathing", 2);
            case "bjcMSG7" -> this.sound(J + "lightbreathing", 3);
            case "bjcBlackScreen" -> this.fadeToBlack();
            case "bjcDone", "paizuri_cumDone", "doggyCumDone" -> this.meterHide();
            case "doggyGoOnBedMSG1" -> this.sound("misc.bedrustle", 0);
            case "doggyGoOnBedMSG2" -> {
                this.say("jenny.dialogue.doggytext1");
                this.sound(J + "lightbreathing", 9);
            }
            case "doggyGoOnBedMSG3" -> {
                this.say("jenny.dialogue.doggytext2");
                this.sound(J + "giggle", 0);
            }
            case "doggyGoOnBedMSG4" -> this.sound("misc.slap", 0, 0.75F);
            case "doggystartMSG1" -> this.sound("misc.touch", 0);
            case "doggystartMSG2" -> this.sound("misc.touch", 1);
            case "doggystartMSG3" -> this.sound("misc.bedrustle", 1, 0.5F);
            case "doggystartMSG4" -> {
                this.randomSound("misc.smallinserts");
                this.sound(J + "mmm", 1);
                this.meterReset();
            }
            case "doggystartMSG5" -> {
                this.randomSound("misc.pounding", 0.33F);
                this.randomSound(J + "moan");
            }
            case "doggyslowMSG1" -> {
                this.randomSound("misc.pounding", 0.33F);
                if (this.getRandom().nextInt(4) == 0) {
                    this.randomSound(this.getRandom().nextBoolean() ? J + "mmm" : J + "moan");
                } else {
                    this.randomSound(J + "heavybreathing");
                }
                this.meterAdd(0.00666);
            }
            case "doggyslowMSG2" -> this.randomSound(J + "lightbreathing", 0.5F);
            case "doggyfastMSG1" -> {
                this.randomSound("misc.pounding", 0.75F);
                this.meterAdd(0.02);
                if (++this.fastMoanCount % 2 == 0) {
                    this.randomSound(this.getRandom().nextBoolean() ? J + "moan" : J + "heavybreathing");
                } else {
                    this.randomSound(J + "ahh");
                }
            }
            case "doggycumMSG1" -> {
                this.sound("misc.cuminflation", 0, 2.0F);
                this.randomSound("misc.pounding", 2.0F);
                this.randomSound(J + "moan");
            }
            case "doggycumMSG2" -> this.sound(J + "heavybreathing", 4);
            case "doggycumMSG3" -> this.sound(J + "heavybreathing", 5);
            case "doggycumMSG4" -> this.sound(J + "heavybreathing", 6);
            case "doggycumMSG5" -> this.sound(J + "heavybreathing", 7);
            case "paizuri_startDone" -> {
                this.meterReset();
                this.meterShow();
            }
            case "paizuriFastMSG1" -> {
                this.randomSound("misc.pounding");
                this.randomSound(this.getRandom().nextBoolean() ? J + "mmm" : J + "ahh");
                this.meterAdd(0.04);
            }
            case "paizuriSlowMSG1", "paizuriStartMSG1" -> {
                this.randomSound("misc.pounding");
                this.meterAdd(0.02);
            }
            case "paizuri_startStep" -> this.play(this.getBlockStateOn().getSoundType().getStepSound(), 1.0F);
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
