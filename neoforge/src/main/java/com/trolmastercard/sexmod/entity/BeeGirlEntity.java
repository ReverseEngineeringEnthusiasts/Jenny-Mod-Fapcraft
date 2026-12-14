package com.trolmastercard.sexmod.entity;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

/**
 * The bee girl, ported from 1.12.2's {@code BeeEntity}.
 * <p>
 * Scene graph (all transitions run on the server; see {@link BaseGirlEntity}):
 * <pre>
 * sex  CITIZEN_START -> CITIZEN_SLOW <-> CITIZEN_FAST -> CITIZEN_CUM
 * </pre>
 * After the scene she makes up her mind, as in 1.12.2: half the time she takes to the partner
 * (hearts) and becomes tame, otherwise not (angry particles). A tame bee carries a chest of 27 slots
 * for her master and follows, goes home and takes a new home like the other girls, but does not
 * fight, ride or wear equipment.
 * <p>
 * In 1.12.2 a wild bee flew at the nearest player once her timer ran out, locked him and started
 * the scene. Here she still seeks out a player now and then and shows interest, but the scene
 * starts only from her menu (see {@code CONTENT-EXCLUSIONS.md}).
 */
public class BeeGirlEntity extends BaseGirlEntity {
    public static final String ANIMATION_FILE = "bee/bee";
    public static final String SEX = "sex";
    public static final String CHEST = "chest";
    public static final int CHEST_SIZE = 27;
    /** 1.12.2 {@code hornyTimer}: she starts at this ... */
    public static final int INTEREST_START = 3200;
    /** ... and seeks out a player when it reaches this. */
    public static final int INTEREST_AT = 4800;
    /** She looks for a player this far away and stops this close to them. */
    public static final double SEEK_RANGE = 10.0;
    public static final double SEEK_STOP = 1.5;

    private static final EntityDataAccessor<Boolean> DATA_TAMED = SynchedEntityData.defineId(BeeGirlEntity.class, EntityDataSerializers.BOOLEAN);

    private static final AnimTable ANIMS = new AnimTable("bee")
            .once(Action.CITIZEN_START, "sex_start")
            .loop(Action.CITIZEN_SLOW, "sex_slow")
            .loop(Action.CITIZEN_FAST, "sex_fast")
            .once(Action.CITIZEN_CUM, "sex_cum")
            .once(Action.THROW_PEARL, "throw_pearl");
    private static final RawAnimation IDLE = ANIMS.looping("idle");
    private static final RawAnimation IDLE_CHEST = ANIMS.looping("idle_has_chest");
    private static final RawAnimation NONE = ANIMS.looping("null");

    private final SimpleContainer chest = new SimpleContainer(CHEST_SIZE);
    /** SERVER: counts up while she is wild and idle. */
    private int interest = INTEREST_START;

    public BeeGirlEntity(EntityType<? extends BeeGirlEntity> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 20, true);
    }

    /** 1.12.2: 12 health, flying speed 0.4, walking speed 0.2, follow range 16. */
    public static AttributeSupplier.Builder createBeeAttributes() {
        return createAttributes()
                .add(Attributes.MAX_HEALTH, 12.0)
                .add(Attributes.FLYING_SPEED, 0.4)
                .add(Attributes.MOVEMENT_SPEED, 0.2)
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation navigation = new FlyingPathNavigation(this, level);
        navigation.setCanOpenDoors(false);
        navigation.setCanFloat(true);
        return navigation;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_TAMED, false);
    }

    public boolean isTamed() {
        return this.entityData.get(DATA_TAMED);
    }

    /** SERVER only. */
    public void setTamed(boolean tamed) {
        this.entityData.set(DATA_TAMED, tamed);
    }

    public SimpleContainer getChest() {
        return this.chest;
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
    public boolean causeFallDamage(double fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public List<String> hiddenBones() {
        // 1.12.2 showed the chest only while idle_has_chest played
        return this.isTamed() && this.getCurrentAction() == Action.NULL ? List.of() : List.of("chest");
    }

    // ------------------------------------------------------------------ companion

    /** Only a tame bee follows anyone (1.12.2's bee dialogue screen). */
    @Override
    protected boolean isCompanionType() {
        return this.isTamed();
    }

    @Override
    public boolean fightsAndRides() {
        return false;
    }

    @Override
    protected boolean hasEquipment() {
        return false;
    }

    /** Her lines describe her, as 1.12.2's bee dialogue screen did ("The bee looks sad"). */
    @Override
    protected Component chatLine(Component text) {
        return text.copy().withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
    }

    @Override
    protected String companionDialogue(String line) {
        return "bee.dialogue." + switch (line) {
            case FOLLOW -> "exited";
            case GO_HOME -> "gohome";
            default -> "sad";
        };
    }

    // ------------------------------------------------------------------ menu and scenes

    @Override
    protected List<GirlOption> sceneOptions(Player player) {
        List<GirlOption> options = new ArrayList<>();
        options.add(new GirlOption(SEX, List.of(), true));
        if (this.isTamed() && player.getUUID().equals(this.getMaster())) {
            options.add(new GirlOption(CHEST, List.of(), false));
        }
        return options;
    }

    @Override
    protected void startOption(ServerPlayer player, GirlOption option) {
        switch (option.id()) {
            case SEX -> {
                this.setSceneId(SEX);
                this.setDressed(false); // 1.12.2 setOutfitIndex(0) as it starts
                this.beginScene(player, Action.CITIZEN_START);
            }
            case CHEST -> player.openMenu(new SimpleMenuProvider(
                    (id, inventory, p) -> ChestMenu.threeRows(id, inventory, this.chest), this.getDisplayName()));
            default -> {
            }
        }
    }

    @Override
    public void endScene() {
        super.endScene();
        this.setDressed(true);
    }

    @Override
    protected Action nextAfter(Action finished) {
        return switch (finished) {
            case CITIZEN_START -> Action.CITIZEN_SLOW;
            default -> super.nextAfter(finished);
        };
    }

    @Override
    public OptionalInt actionLength(Action action) {
        return action == Action.CITIZEN_SLOW ? OptionalInt.empty() : super.actionLength(action);
    }

    @Override
    protected void onActionTick(Action action, int ticks) {
        if (action == Action.CITIZEN_CUM && this.isLastTick(action, ticks)) {
            // 1.12.2 doParticleStuff: a coin flip decides whether she takes to the partner
            if (!this.isTamed()) {
                this.setTamed(this.getRandom().nextBoolean());
            }
            this.particles(this.isTamed() ? ParticleTypes.HEART : ParticleTypes.ANGRY_VILLAGER, 7);
        }
    }

    private void particles(SimpleParticleType type, int count) {
        if (this.level() instanceof ServerLevel level) {
            level.sendParticles(type, this.getX(), this.getY() + 1.0, this.getZ(), count, 0.4, 0.4, 0.4, 0.0);
        }
    }

    @Override
    protected @Nullable Action slowFor(Action action) {
        return action == Action.CITIZEN_FAST ? Action.CITIZEN_SLOW : null;
    }

    @Override
    protected void onSceneInput(ServerPlayer partner, SceneInput input) {
        switch (input) {
            case FASTER -> this.requestFaster(Action.CITIZEN_SLOW, Action.CITIZEN_FAST);
            case FINISH -> {
                Action current = this.getCurrentAction();
                if (current == Action.CITIZEN_SLOW || current == Action.CITIZEN_FAST) {
                    this.setCurrentAction(Action.CITIZEN_CUM);
                }
            }
            case LEAVE -> {
            }
        }
    }

    // ------------------------------------------------------------------ interest (server)

    @Override
    public void tick() {
        super.tick();
        if (this.level() instanceof ServerLevel && !this.isNoAi()) {
            this.tickInterest();
        }
    }

    /**
     * 1.12.2 {@code handleBeeIdle}, without the lock-in: a wild bee now and then flies up to the
     * nearest player and shows hearts. Nothing starts unless the player picks it from her menu.
     */
    private void tickInterest() {
        if (this.isTamed() || this.isInScene() || this.getCurrentAction() != Action.NULL) {
            return;
        }
        if (++this.interest < INTEREST_AT) {
            return;
        }
        Player player = this.level().getNearestPlayer(this, SEEK_RANGE);
        if (player == null || player.isSpectator()) {
            return;
        }
        if (this.distanceTo(player) > SEEK_STOP) {
            if (this.interest % 20 == 0 || this.getNavigation().isDone()) {
                this.getNavigation().moveTo(player, 1.0);
            }
            this.getLookControl().setLookAt(player);
            if (this.interest > INTEREST_AT + 400) {
                this.interest = INTEREST_START; // could not reach them: try again later
            }
            return;
        }
        this.getNavigation().stop();
        this.getLookControl().setLookAt(player);
        this.particles(ParticleTypes.HEART, 3);
        this.interest = INTEREST_START;
    }

    /** SERVER: how far her interest has come, for tests. */
    public int getInterest() {
        return this.interest;
    }

    /** SERVER: for tests. */
    public void setInterest(int interest) {
        this.interest = interest;
    }

    // ------------------------------------------------------------------ saving

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Tamed", this.isTamed());
        this.chest.storeAsItemList(output.list("Chest", ItemStack.CODEC));
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.setTamed(input.getBooleanOr("Tamed", false));
        this.chest.fromItemList(input.listOrEmpty("Chest", ItemStack.CODEC));
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (this.level() instanceof ServerLevel level) {
            for (ItemStack stack : this.chest.removeAllItems()) {
                this.spawnAtLocation(level, stack);
            }
        }
    }

    // ------------------------------------------------------------------ animation (client)

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<BeeGirlEntity>("movement", 5, test -> {
            if (this.getCurrentAction() != Action.NULL) {
                return test.setAndContinue(NONE);
            }
            return test.setAndContinue(this.isTamed() ? IDLE_CHEST : IDLE);
        }));
        controllers.add(this.withKeyframes(new AnimationController<BeeGirlEntity>("action", 2, test -> {
            Action action = this.getCurrentAction();
            AnimTable.Anim anim = ANIMS.get(action);
            test.controller().setTransitionTicks(action.transitionTick);
            return test.setAndContinue(anim == null ? NONE : anim.raw());
        })));
    }

    /** Port of the 1.12.2 sound listener; she has no voice, only the shared scene sounds. */
    @Override
    protected void onKeyframe(String event) {
        switch (event) {
            case "resetCumPercentage" -> this.meterReset();
            case "sex_fastMSG1" -> {
                this.randomSound("misc.pounding");
                this.meterAdd(0.04);
            }
            case "sex_startMSG1" -> {
                this.randomSound("misc.pounding");
                this.meterAdd(0.02);
            }
            case "sex_startDone" -> this.meterShow();
            case "sex_cumMSG1" -> {
                this.randomSound("misc.cuminflation", 2.0F);
                this.randomSound("misc.pounding");
            }
            case "blackscreen" -> this.fadeToBlack();
            case "sex_cumDone" -> {
                this.meterReset();
                this.meterHide();
            }
            default -> {
            }
        }
    }
}
