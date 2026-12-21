package com.trolmastercard.sexmod.entity;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;

/**
 * The slime girl, ported from 1.12.2's {@code SlimeEntity}.
 * <p>
 * Scene graph (all transitions run on the server; see {@link BaseGirlEntity}):
 * <pre>
 * blowjob  (UNDRESS) -> SUCKBLOWJOB <-> THRUSTBLOWJOB -> CUMBLOWJOB
 * doggy    (UNDRESS) -> STARTDOGGY -> WAITDOGGY -> (partner close) DOGGYSTART -> DOGGYSLOW <-> DOGGYFAST -> DOGGYCUM
 * strip    STRIP (dressed)            dress up   DRESS (nude)
 * </pre>
 * In 1.12.2 she had no menu: a pregnant slime girl locked any player who came within a block into
 * the blowjob, and started doggy herself. The port gives her a menu instead (see
 * {@code CONTENT-EXCLUSIONS.md}); walking near her does nothing. Her doggy scene plays on the slime
 * bed of her own rig, as in 1.12.2, so it needs no real bed.
 * <p>
 * She gets around by hopping ({@link SlimeHopGoal}). Her pregnancy and what came of it are not ported
 * ({@code CONTENT-EXCLUSIONS.md}). She has no voice and no lines, does not show her name and, as in 1.12.2, offers no
 * companion commands.
 */
public class SlimeGirlEntity extends BaseGirlEntity {
    public static final String ANIMATION_FILE = "slime/slime";
    public static final String BLOWJOB = "blowjob";
    public static final String DOGGY = "doggy";
    public static final String STRIP = "strip";
    public static final String DRESS_UP = "dressup";
    /** 1.12.2 {@code WAITDOGGY}: the partner joins by coming this close. */
    public static final double JOIN_DISTANCE = 1.0;

    private static final AnimTable ANIMS = new AnimTable("slime")
            .once(Action.UNDRESS, "undress")
            .once(Action.DRESS, "dress")
            .once(Action.STRIP, "strip")
            .loop(Action.SUCKBLOWJOB, "blowjobsuck")
            .loop(Action.THRUSTBLOWJOB, "blowjobthrust")
            .once(Action.CUMBLOWJOB, "blowjobcum")
            .once(Action.STARTDOGGY, "doggygoonbed")
            .loop(Action.WAITDOGGY, "doggywait")
            .once(Action.DOGGYSTART, "doggystart")
            .loop(Action.DOGGYSLOW, "doggyslow")
            .loop(Action.DOGGYFAST, "doggyfast")
            .once(Action.DOGGYCUM, "doggycum");
    private static final Set<Action> INPUT_LOOPS = EnumSet.of(Action.SUCKBLOWJOB, Action.WAITDOGGY, Action.DOGGYSLOW);
    /** The bed of slime under her during doggy (1.12.2 {@code SlimeNpcModel.setLivingAnimations}). */
    private static final Set<Action> BED_ACTIONS = EnumSet.of(Action.STARTDOGGY, Action.WAITDOGGY, Action.DOGGYSTART,
            Action.DOGGYSLOW, Action.DOGGYFAST, Action.DOGGYCUM);

    private static final RawAnimation IDLE = ANIMS.looping("idle");
    private static final RawAnimation WALK = ANIMS.looping("walk");
    /** {@link #getVariant()} while she hops: 1.12.2's {@code SlimeEntityState}. */
    static final int HOP_NONE = 0, HOP_START = 1, HOP_AIR = 2, HOP_END = 3;
    private static final RawAnimation JUMP_START = ANIMS.playing("jumpstart"), JUMP_AIR = ANIMS.looping("jumpair"), JUMP_END = ANIMS.playing("jumpend");
    private static final RawAnimation NONE = ANIMS.looping("null");
    private static final RawAnimation EYES = ANIMS.looping("fhappy");

    /** CLIENT: alternates the fast doggy loop's sounds (1.12.2 blinkTicks). */
    private int fastBeat;

    public SlimeGirlEntity(EntityType<? extends SlimeGirlEntity> type, Level level) {
        super(type, level);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        this.goalSelector.removeAllGoals(goal -> goal instanceof WaterAvoidingRandomStrollGoal);
        this.goalSelector.addGoal(5, new SlimeHopGoal(this));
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

    @Override
    protected boolean isCompanionType() {
        return false;
    }

    @Override
    public boolean shouldShowName() {
        return false; // 1.12.2 shouldRenderNameTag() = false
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float multiplier, net.minecraft.world.damagesource.DamageSource source) {
        return false; // 1.12.2 fall() was a no-op
    }

    @Override
    public List<String> hiddenBones() {
        // "figure" is the player form's wrapper bone, never drawn on the NPC.
        return BED_ACTIONS.contains(this.getCurrentAction())
                ? List.of("figure")
                : List.of("figure", "bedSlime", "bedSlimeLayer");
    }

    // ------------------------------------------------------------------ menu and scenes

    @Override
    protected List<GirlOption> sceneOptions(Player player) {
        return List.of(
                new GirlOption(BLOWJOB, List.of(), true),
                new GirlOption(DOGGY, List.of(), true),
                this.isDressed() ? new GirlOption(STRIP, List.of(), false) : new GirlOption(DRESS_UP, List.of(), false));
    }

    @Override
    protected void startOption(ServerPlayer player, GirlOption option) {
        switch (option.id()) {
            case BLOWJOB, DOGGY -> {
                this.setSceneId(option.id());
                Action first = BLOWJOB.equals(option.id()) ? Action.SUCKBLOWJOB : Action.STARTDOGGY;
                this.beginScene(player, this.isDressed() ? Action.UNDRESS : first);
            }
            case STRIP -> this.setCurrentAction(Action.STRIP);
            case DRESS_UP -> this.setCurrentAction(Action.DRESS);
            default -> {
            }
        }
    }

    @Override
    protected Action nextAfter(Action finished) {
        return switch (finished) {
            case UNDRESS -> this.isInScene()
                    ? (BLOWJOB.equals(this.getSceneId()) ? Action.SUCKBLOWJOB : Action.STARTDOGGY)
                    : Action.NULL;
            case STARTDOGGY -> Action.WAITDOGGY;
            case DOGGYSTART -> Action.DOGGYSLOW;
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
            case UNDRESS -> {
                if (this.isKeyframe(action, ticks, "undress")) {
                    this.setDressed(false);
                }
            }
            case DRESS -> {
                if (this.isKeyframe(action, ticks, "dress")) {
                    this.setDressed(true);
                }
            }
            case STRIP -> {
                if (this.isKeyframe(action, ticks, "becomeNude")) {
                    this.setDressed(false);
                }
            }
            case WAITDOGGY -> {
                if (this.partnerJoined(JOIN_DISTANCE, 0)) {
                    this.turnPartner(0.0F, 60.0F); // 1.12.2 positionPlayerRelative(0, 0, 0.4, 0, 60)
                    this.setCurrentAction(Action.DOGGYSTART);
                }
            }
            default -> {
            }
        }
    }

    @Override
    protected @Nullable Action slowFor(Action action) {
        return switch (action) {
            case THRUSTBLOWJOB -> Action.SUCKBLOWJOB;
            case DOGGYFAST -> Action.DOGGYSLOW;
            default -> null;
        };
    }

    @Override
    protected void onSceneInput(ServerPlayer partner, SceneInput input) {
        switch (input) {
            case FASTER -> {
                if (!this.requestFaster(Action.SUCKBLOWJOB, Action.THRUSTBLOWJOB)) {
                    this.requestFaster(Action.DOGGYSLOW, Action.DOGGYFAST);
                }
            }
            case FINISH -> {
                Action cum = switch (this.getCurrentAction()) {
                    case SUCKBLOWJOB, THRUSTBLOWJOB -> Action.CUMBLOWJOB;
                    case DOGGYSLOW, DOGGYFAST -> Action.DOGGYCUM;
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
        controllers.add(this.withKeyframes(new AnimationController<SlimeGirlEntity>("movement", 5, test -> {
            if (this.getCurrentAction() != Action.NULL) {
                return test.setAndContinue(NONE);
            }
            return test.setAndContinue(switch (this.getVariant()) {
                case HOP_START -> JUMP_START;
                case HOP_AIR -> JUMP_AIR;
                case HOP_END -> JUMP_END;
                default -> test.isMoving() ? WALK : IDLE;
            });
        })));
        controllers.add(this.withKeyframes(new AnimationController<SlimeGirlEntity>("action", 2, test -> {
            Action action = this.getCurrentAction();
            AnimTable.Anim anim = ANIMS.get(action);
            test.controller().setTransitionTicks(action.transitionTick);
            return test.setAndContinue(anim == null ? NONE : anim.raw());
        })));
        controllers.add(new AnimationController<SlimeGirlEntity>("eyes", 0, test -> {
            Action action = this.getCurrentAction();
            // inverted compared to the other girls, as in 1.12.2
            return test.setAndContinue(action != Action.NULL && action.autoBlink ? EYES : NONE);
        }));
    }

    // ------------------------------------------------------------------ keyframes (client)

    /** Port of the 1.12.2 sound listener: vanilla slime sounds, shared scene sounds, the meter. */
    @Override
    protected void onKeyframe(String event) {
        switch (event) {
            case "jumpStart" -> this.play(SoundEvents.SLIME_JUMP, 1.0F);
            case "jumpEndSound" -> this.play(SoundEvents.SLIME_SQUISH, 1.0F);
            case "sexUiOn", "doggystartDone" -> this.meterShow();
            case "bjiMSG11" -> {
                this.play(SoundEvents.SLIME_SQUISH, 0.5F);
                this.meterAdd(0.02);
            }
            case "bjiMSG12" -> {
                if (this.getRandom().nextInt(5) == 0) {
                    this.play(SoundEvents.SLIME_JUMP, 0.5F);
                }
                this.play(SoundEvents.SLIME_SQUISH, 0.5F);
                this.meterAdd(0.02);
            }
            case "bjtMSG1" -> {
                this.play(SoundEvents.SLIME_BLOCK_HIT, 1.0F);
                this.play(SoundEvents.SLIME_DEATH, 1.0F);
                this.meterAdd(0.04);
            }
            case "bjcMSG1" -> this.play(SoundEvents.SLIME_JUMP, 1.0F);
            case "bjcMSG2" -> {
                this.play(SoundEvents.SLIME_JUMP, 1.0F);
                this.meterHide();
            }
            case "doggyslowMSG2" -> this.play(SoundEvents.SLIME_BLOCK_HIT, 1.0F);
            case "bjcBlackScreen" -> this.fadeToBlack();
            case "bjcDone", "doggyCumDone" -> {
                this.meterReset();
                this.meterHide();
            }
            case "doggyGoOnBedMSG1" -> this.play(SoundEvents.SLIME_SQUISH, 1.0F);
            case "doggystartMSG1" -> this.sound("misc.touch", 0);
            case "doggystartMSG2" -> this.sound("misc.touch", 1);
            case "doggystartMSG3" -> this.play(SoundEvents.SLIME_SQUISH, 0.25F);
            case "doggystartMSG4" -> this.randomSound("misc.smallinserts", 1.5F);
            case "doggystartMSG5" -> {
                this.randomSound("misc.pounding", 0.33F);
                this.play(SoundEvents.SLIME_BLOCK_HIT, 1.0F);
            }
            case "doggyslowMSG1" -> {
                this.randomSound("misc.pounding", 0.33F);
                if (this.getRandom().nextInt(4) == 0) {
                    this.play(this.getRandom().nextBoolean() ? SoundEvents.SLIME_JUMP : SoundEvents.SLIME_SQUISH, 1.0F);
                } else {
                    this.play(SoundEvents.SLIME_BLOCK_HIT, 1.0F);
                }
                this.meterAdd(0.02);
            }
            case "doggyfastMSG1" -> {
                this.randomSound("misc.pounding", 0.75F);
                this.meterAdd(0.04);
                if (++this.fastBeat % 2 == 0) {
                    this.play(this.getRandom().nextBoolean() ? SoundEvents.SLIME_JUMP : SoundEvents.SLIME_SQUISH, 1.0F);
                } else {
                    this.play(SoundEvents.SLIME_BLOCK_HIT, 1.0F);
                }
            }
            case "doggycumMSG1" -> {
                this.sound("misc.cuminflation", 0, 4.0F);
                this.randomSound("misc.pounding", 2.0F);
                this.play(SoundEvents.SLIME_DEATH, 1.0F);
            }
            default -> {
            }
        }
    }
}
