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
 * doggy    PAYMENT -> STARTDOGGY -> WAITDOGGY -> DOGGYSTART -> DOGGYSLOW <-> DOGGYFAST -> DOGGYCUM
 * strip    PAYMENT -> STRIP            dressup  STRIP (no partner, free)
 * </pre>
 * Sneak toggles the slow/fast loop, jump finishes. Prices match 1.12.2.
 */
public class JennyEntity extends BaseGirlEntity {
    public static final String ANIMATION_FILE = "jenny/jenny";

    /** Action -> animation name and whether it loops. */
    private static final Map<Action, Anim> ANIMATIONS = new EnumMap<>(Action.class);
    /** Loops that only end on player input. */
    private static final Set<Action> INPUT_LOOPS = EnumSet.of(
            Action.SUCKBLOWJOB, Action.THRUSTBLOWJOB, Action.PAIZURI_SLOW, Action.PAIZURI_FAST,
            Action.WAITDOGGY, Action.DOGGYSLOW, Action.DOGGYFAST, Action.WAVE_IDLE, Action.SIT, Action.RIDE, Action.DOWNED);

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
        once(Action.ATTACK, "attack0");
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
    private static final RawAnimation NONE = RawAnimation.begin().thenLoop("animation.jenny.null");
    private static final RawAnimation BLINK = RawAnimation.begin().thenLoop("animation.jenny.fhappy");

    /** The menu entry that started the current scene (server only, not saved). */
    private @Nullable String pendingScene;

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
        Anim anim = ANIMATIONS.get(action);
        return anim == null ? null : anim.name;
    }

    // ------------------------------------------------------------------ menu and scenes

    @Override
    public List<GirlOption> options(Player player) {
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
        this.pendingScene = option.id();
        if (option.needsPartner()) {
            this.beginScene(player, Action.PAYMENT);
        } else {
            this.setCurrentAction(Action.STRIP);
        }
    }

    @Override
    protected Action nextAfter(Action finished) {
        String scene = this.pendingScene == null ? "" : this.pendingScene;
        return switch (finished) {
            case PAYMENT -> switch (scene) {
                case "blowjob" -> Action.STARTBLOWJOB;
                case "boobjob" -> this.isDressed() ? Action.STRIP : Action.PAIZURI_START;
                case "doggy" -> Action.STARTDOGGY;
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
    protected OptionalInt actionLength(Action action) {
        return INPUT_LOOPS.contains(action) ? OptionalInt.empty() : super.actionLength(action);
    }

    @Override
    protected void onActionTick(Action action, int ticks) {
        if (action == Action.STRIP && this.isKeyframe(action, ticks, "becomeNude")) {
            this.setDressed(!this.isDressed());
        }
    }

    @Override
    protected void onSceneInput(ServerPlayer partner, SceneInput input) {
        Action current = this.getCurrentAction();
        Action next = switch (input) {
            case FASTER -> switch (current) {
                case SUCKBLOWJOB -> Action.THRUSTBLOWJOB;
                case THRUSTBLOWJOB -> Action.SUCKBLOWJOB;
                case PAIZURI_SLOW -> Action.PAIZURI_FAST;
                case PAIZURI_FAST -> Action.PAIZURI_SLOW;
                case WAITDOGGY -> Action.DOGGYSTART;
                case DOGGYSLOW -> Action.DOGGYFAST;
                case DOGGYFAST -> Action.DOGGYSLOW;
                default -> null;
            };
            case FINISH -> switch (current) {
                case SUCKBLOWJOB, THRUSTBLOWJOB -> Action.CUMBLOWJOB;
                case PAIZURI_SLOW, PAIZURI_FAST -> Action.PAIZURI_CUM;
                case DOGGYSLOW, DOGGYFAST -> Action.DOGGYCUM;
                case WAITDOGGY -> Action.DOGGYSTART;
                default -> null;
            };
            case LEAVE -> null;
        };
        if (next != null) {
            this.setCurrentAction(next);
        }
    }

    @Override
    public void endScene() {
        super.endScene();
        this.pendingScene = null;
    }

    // ------------------------------------------------------------------ animation (client)

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<JennyEntity>("movement", 5, test -> {
            if (this.getCurrentAction() != Action.NULL) {
                return test.setAndContinue(NONE);
            }
            if (test.isMoving()) {
                return test.setAndContinue(this.getDeltaMovement().horizontalDistanceSqr() > 0.01 ? FAST_WALK : WALK);
            }
            return test.setAndContinue(IDLE);
        }));
        controllers.add(new AnimationController<JennyEntity>("action", 2, test -> {
            Action action = this.getCurrentAction();
            Anim anim = ANIMATIONS.get(action);
            test.controller().setTransitionTicks(action.transitionTick);
            return test.setAndContinue(anim == null ? NONE : anim.raw);
        }));
        controllers.add(new AnimationController<JennyEntity>("eyes", 0, test -> {
            Action action = this.getCurrentAction();
            return test.setAndContinue(action == Action.NULL && action.autoBlink ? BLINK : NONE);
        }));
    }

    private record Anim(String name, boolean loop, RawAnimation raw) {
        Anim(String name, boolean loop) {
            this(name, loop, loop ? RawAnimation.begin().thenLoop(name) : RawAnimation.begin().thenPlayAndHold(name));
        }
    }
}
