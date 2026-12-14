package com.trolmastercard.sexmod.entity;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.util.GeckoLibUtil;
import com.geckolib.animation.AnimationController;
import com.trolmastercard.sexmod.registry.ModSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Shared base for every girl NPC: synced scene state, the server-run scene timeline and
 * the validation every client request goes through.
 * <p>
 * <b>Authority.</b> Only the server changes {@link #DATA_ACTION}, the outfit or the scene
 * partner. Clients send {@link com.trolmastercard.sexmod.network.RequestGirlActionPayload}
 * and {@link com.trolmastercard.sexmod.network.SceneInputPayload}; both are checked here
 * against the sending player (never a UUID from the packet), their distance, the girl's
 * owner and whether she is already busy.
 */
public abstract class BaseGirlEntity extends PathfinderMob implements GeoEntity {
    public static final EntityDataAccessor<Integer> DATA_ACTION = SynchedEntityData.defineId(BaseGirlEntity.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Boolean> DATA_DRESSED = SynchedEntityData.defineId(BaseGirlEntity.class, EntityDataSerializers.BOOLEAN);
    public static final EntityDataAccessor<String> DATA_MASTER = SynchedEntityData.defineId(BaseGirlEntity.class, EntityDataSerializers.STRING);
    public static final EntityDataAccessor<Integer> DATA_PARTNER = SynchedEntityData.defineId(BaseGirlEntity.class, EntityDataSerializers.INT);
    /** The menu option that started the current scene ("" when idle); 1.12.2's GIRL_HAND_STATES. */
    public static final EntityDataAccessor<String> DATA_SCENE = SynchedEntityData.defineId(BaseGirlEntity.class, EntityDataSerializers.STRING);

    /** Furthest a player may stand from a girl when asking her for something. */
    public static final double INTERACT_RANGE = 6.0;
    /** A scene ends if its partner wanders further away than this. */
    public static final double SCENE_LEASH = 12.0;

    /** Set by the client entry point; opens the action menu. Never called on a dedicated server. */
    public static Consumer<BaseGirlEntity> openActionScreen = girl -> {};

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private int actionTicks;
    /** Set by FASTER input during a fast loop: play one more fast cycle (server only). */
    private boolean fastRequested;
    /** SERVER: the heading she keeps during a scene, facing the partner as it started. */
    private float sceneYaw;

    protected BaseGirlEntity(EntityType<? extends BaseGirlEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 30.0);
    }

    // ------------------------------------------------------------------ per-girl hooks

    /** GeckoLib animation file id path, e.g. {@code "jenny/jenny"}. */
    public abstract String animationFile();

    /** The animation that plays for {@code action}, or {@code null} if this girl has none. */
    public abstract @Nullable String animationFor(Action action);

    /** The options shown in the action menu, in order. */
    public abstract List<GirlOption> options(Player player);

    /** Start the scene for {@code option}. The player has already been validated and charged. */
    protected abstract void startOption(ServerPlayer player, GirlOption option);

    /** Called every server tick while {@code action} runs; {@code ticks} counts from 0. */
    protected void onActionTick(Action action, int ticks) {
    }

    /** The action that follows {@code finished} once its timeline ends. */
    protected Action nextAfter(Action finished) {
        return finished.followUp != null ? finished.followUp : Action.NULL;
    }

    /** React to scene input from the partner. Only the partner's input reaches this. */
    protected void onSceneInput(ServerPlayer partner, SceneInput input) {
    }

    /**
     * For a fast loop, the slow loop it falls back to after one cycle unless the partner keeps
     * asking for more (1.12.2: holding the key at the {@code ...Ready} keyframe). Null otherwise.
     */
    protected @Nullable Action slowFor(Action action) {
        return null;
    }

    /**
     * CLIENT: an animation keyframe fired (the 1.12.2 sound-listener events such as
     * {@code stripMSG1}). Plays sounds and dialogue only; state changes happen on the server.
     */
    protected void onKeyframe(String event) {
    }

    // ------------------------------------------------------------------ synced state

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ACTION, Action.NULL.ordinal());
        builder.define(DATA_DRESSED, true);
        builder.define(DATA_MASTER, "");
        builder.define(DATA_PARTNER, -1);
        builder.define(DATA_SCENE, "");
        builder.define(DATA_ATTACK_MODE, 0);
        builder.define(DATA_ATTACK_COUNT, 0);
    }

    public String getSceneId() {
        return this.entityData.get(DATA_SCENE);
    }

    /** SERVER only. */
    protected void setSceneId(String scene) {
        this.entityData.set(DATA_SCENE, scene);
    }

    public Action getCurrentAction() {
        int ordinal = this.entityData.get(DATA_ACTION);
        Action[] values = Action.values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : Action.NULL;
    }

    /** SERVER only. */
    public void setCurrentAction(Action action) {
        if (this.level().isClientSide()) {
            return;
        }
        this.entityData.set(DATA_ACTION, action.ordinal());
        this.actionTicks = 0;
        this.fastRequested = false;
    }

    /** SERVER: FASTER input. Slow loop -> its fast loop; during a fast loop, keep it going. */
    protected boolean requestFaster(Action slow, Action fast) {
        Action current = this.getCurrentAction();
        if (current == slow) {
            this.setCurrentAction(fast);
            return true;
        }
        if (current == fast) {
            this.fastRequested = true;
            return true;
        }
        return false;
    }

    public boolean isDressed() {
        return this.entityData.get(DATA_DRESSED);
    }

    /** SERVER only. */
    public void setDressed(boolean dressed) {
        if (!this.level().isClientSide()) {
            this.entityData.set(DATA_DRESSED, dressed);
        }
    }

    public @Nullable UUID getMaster() {
        String master = this.entityData.get(DATA_MASTER);
        try {
            return master.isEmpty() ? null : UUID.fromString(master);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public void setMaster(@Nullable UUID master) {
        this.entityData.set(DATA_MASTER, master == null ? "" : master.toString());
    }

    // ------------------------------------------------------------------ companion (work in progress)

    /** Synced for the client renderer: 0 idle, 1 melee weapon out, 2 bow out. */
    public static final EntityDataAccessor<Integer> DATA_ATTACK_MODE = SynchedEntityData.defineId(BaseGirlEntity.class, EntityDataSerializers.INT);
    /** Counts melee swings so the client can cycle attack0/1/2 and restart the animation. */
    public static final EntityDataAccessor<Integer> DATA_ATTACK_COUNT = SynchedEntityData.defineId(BaseGirlEntity.class, EntityDataSerializers.INT);

    /** The master, if online in this level. */
    public @Nullable Player getMasterPlayer() {
        UUID master = this.getMaster();
        return master == null ? null : this.level().getPlayerByUUID(master);
    }

    /** Whether companion AI may act: no scene running and only companion actions playing. */
    public boolean isCompanionFree() {
        if (this.isInScene()) {
            return false;
        }
        Action action = this.getCurrentAction();
        return action == Action.NULL || action == Action.ATTACK || action == Action.BOW
                || action == Action.SIT || action == Action.RIDE || action == Action.DOWNED;
    }

    public boolean isDowned() {
        return this.getCurrentAction() == Action.DOWNED;
    }

    public int getAttackMode() {
        return this.entityData.get(DATA_ATTACK_MODE);
    }

    /** SERVER only. */
    public void setAttackMode(int mode) {
        this.entityData.set(DATA_ATTACK_MODE, mode);
    }

    public int getAttackCount() {
        return this.entityData.get(DATA_ATTACK_COUNT);
    }

    /** SERVER: play the next melee swing animation. */
    public void startAttackAnimation() {
        this.entityData.set(DATA_ATTACK_COUNT, this.getAttackCount() + 1);
        this.setCurrentAction(Action.ATTACK);
    }

    public @Nullable Player getPartner() {
        Entity entity = this.level().getEntity(this.entityData.get(DATA_PARTNER));
        return entity instanceof Player player ? player : null;
    }

    public boolean isPartner(Player player) {
        return this.entityData.get(DATA_PARTNER) == player.getId();
    }

    public boolean isInScene() {
        return this.entityData.get(DATA_PARTNER) != -1;
    }

    protected void setPartner(@Nullable Player player) {
        this.entityData.set(DATA_PARTNER, player == null ? -1 : player.getId());
    }

    // ------------------------------------------------------------------ server-side validation

    /** Why a player may not use this girl right now, or {@code null} if they may. */
    public @Nullable Component refusalFor(Player player) {
        UUID master = this.getMaster();
        if (master != null && !master.equals(player.getUUID())) {
            return Component.translatable("message.sexmod.not_your_girl", this.getDisplayName());
        }
        if (this.isInScene() && !this.isPartner(player)) {
            return Component.translatable("message.sexmod.busy", this.getDisplayName());
        }
        if (this.getCurrentAction() != Action.NULL) {
            return Component.translatable("message.sexmod.busy", this.getDisplayName());
        }
        if (this.distanceToSqr(player) > INTERACT_RANGE * INTERACT_RANGE) {
            return Component.translatable("message.sexmod.too_far");
        }
        return null;
    }

    /** Entry point for {@code RequestGirlActionPayload}, on the server thread. */
    public void handleActionRequest(ServerPlayer player, String optionId) {
        Component refusal = this.refusalFor(player);
        if (refusal != null) {
            player.sendOverlayMessage(refusal);
            return;
        }
        GirlOption option = null;
        for (GirlOption candidate : this.options(player)) {
            if (candidate.id().equals(optionId)) {
                option = candidate;
                break;
            }
        }
        if (option == null) {
            return; // not something this girl offers this player: ignore
        }
        if (!option.price().isEmpty() && !player.isCreative()) {
            if (!GirlOption.takePrice(player, option.price())) {
                player.sendOverlayMessage(Component.translatable("message.sexmod.cannot_afford", GirlOption.describe(option.price())));
                return;
            }
        }
        this.getNavigation().stop();
        this.getLookControl().setLookAt(player);
        this.startOption(player, option);
    }

    /** Entry point for {@code SceneInputPayload}, on the server thread. */
    public void handleSceneInput(ServerPlayer player, SceneInput input) {
        if (!this.isPartner(player)) {
            return;
        }
        if (input == SceneInput.LEAVE) {
            this.endScene();
            return;
        }
        this.onSceneInput(player, input);
    }

    protected void beginScene(ServerPlayer partner, Action first) {
        // Turn to the partner and have them face her, as 1.12.2's GirlPlayerPlacement did.
        double dx = partner.getX() - this.getX();
        double dz = partner.getZ() - this.getZ();
        this.sceneYaw = (float) (net.minecraft.util.Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
        this.holdSceneYaw(true);
        partner.teleportTo(partner.level(), partner.getX(), partner.getY(), partner.getZ(), java.util.Set.of(),
                this.sceneYaw + 180.0F, 0.0F, true);
        this.setPartner(partner);
        this.setCurrentAction(first);
        partner.sendOverlayMessage(Component.translatable("message.sexmod.scene_controls", Component.keybind("key.sexmod.leave_scene")));
    }

    public void endScene() {
        Player partner = this.getPartner();
        boolean placed = this.getCurrentAction().hasPlayer;
        this.setPartner(null);
        this.setCurrentAction(Action.NULL);
        this.setSceneId("");
        if (placed && partner instanceof ServerPlayer player && player.isAlive()) {
            // Step the partner out of her: one block in front of her.
            double yaw = Math.toRadians(this.getYRot());
            player.teleportTo(this.getX() - Math.sin(yaw) * 1.2, this.getY(), this.getZ() + Math.cos(yaw) * 1.2);
        }
    }

    /**
     * During a scene the partner's body is the {@code steve} bone of her rig, so the real player
     * is kept where the rig is (her position) and hidden by the client. Corrects drift only.
     */
    /** Keeps her body (and, while the partner is in her rig, her head) on the scene heading. */
    private void holdSceneYaw(boolean head) {
        this.setYRot(this.sceneYaw);
        this.setYBodyRot(this.sceneYaw);
        if (head) {
            this.setYHeadRot(this.sceneYaw);
        }
    }

    private void anchorPartner(Player partner) {
        if (partner instanceof ServerPlayer player && player.distanceToSqr(this.getX(), this.getY(), this.getZ()) > 0.09) {
            player.teleportTo(this.getX(), this.getY(), this.getZ());
        }
        partner.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            return;
        }

        if (this.isInScene()) {
            Player partner = this.getPartner();
            if (partner == null || !partner.isAlive() || this.distanceToSqr(partner) > SCENE_LEASH * SCENE_LEASH) {
                this.endScene();
                return;
            }
            this.getNavigation().stop();
            this.holdSceneYaw(this.getCurrentAction().hasPlayer);
            if (this.getCurrentAction().hasPlayer) {
                this.anchorPartner(partner);
            } else {
                this.getLookControl().setLookAt(partner);
            }
        }

        Action action = this.getCurrentAction();
        if (action == Action.NULL) {
            return;
        }
        int ticks = this.actionTicks++;
        this.onActionTick(action, ticks);
        if (this.getCurrentAction() != action) {
            return; // the hook already moved on
        }
        OptionalInt length = this.actionLength(action);
        if (length.isPresent() && this.actionTicks >= length.getAsInt()) {
            Action slow = this.slowFor(action);
            if (slow != null) {
                if (this.fastRequested) {
                    this.fastRequested = false;
                    this.actionTicks = 0; // another fast cycle
                } else {
                    this.setCurrentAction(slow);
                }
                return;
            }
            Action next = this.nextAfter(action);
            if (next == Action.NULL && this.isInScene()) {
                this.endScene();
            } else {
                this.setCurrentAction(next);
                if (next == Action.NULL) {
                    this.setSceneId("");
                }
            }
        }
    }

    /** How long {@code action} runs before {@link #nextAfter}; empty for input-driven loops. */
    public OptionalInt actionLength(Action action) {
        if (action.length > 0) {
            return OptionalInt.of(action.length);
        }
        String animation = this.animationFor(action);
        return animation == null ? OptionalInt.of(1) : SceneTimings.doneTick(this.animationFile(), animation);
    }

    /** Ticks into {@code action}'s animation at which keyframe {@code event} fires. */
    protected boolean isKeyframe(Action action, int ticks, String event) {
        String animation = this.animationFor(action);
        if (animation == null) {
            return false;
        }
        OptionalInt at = SceneTimings.eventTick(this.animationFile(), animation, event);
        return at.isPresent() && at.getAsInt() == ticks;
    }

    // ------------------------------------------------------------------ client keyframe helpers

    /** Wire this girl's keyframe handler into a GeckoLib controller. */
    protected <T extends BaseGirlEntity> AnimationController<T> withKeyframes(AnimationController<T> controller) {
        return controller.setSoundKeyframeHandler(event -> this.onKeyframe(event.keyframeData().getSound()));
    }

    /** Play {@code group[index]} at her position (client side, as in 1.12.2). */
    protected void sound(String group, int index) {
        this.sound(group, index, 1.0F);
    }

    protected void sound(String group, int index, float volume) {
        this.play(ModSounds.get(group, index), volume);
    }

    /** Play a random sound of {@code group}, never the same twice in a row. */
    protected void randomSound(String group) {
        this.randomSound(group, 1.0F);
    }

    protected void randomSound(String group, float volume) {
        this.play(ModSounds.random(group, this.getRandom()), volume);
    }

    protected void play(@Nullable SoundEvent sound, float volume) {
        if (sound != null && this.level().isClientSide()) {
            this.level().playLocalSound(this.getX(), this.getY(), this.getZ(), sound, SoundSource.NEUTRAL, volume, 1.0F, false);
        }
    }

    /** {@code <girl> text} for a translation key. */
    protected void say(String key) {
        SceneFx.get().say(this, Component.translatable(key));
    }

    /** {@code <partner> text} for a translation key. */
    protected void partnerSays(String key) {
        SceneFx.get().partnerSays(this, Component.translatable(key));
    }

    protected boolean isLocalPartner() {
        return this.level().isClientSide() && SceneFx.get().isLocalPartner(this);
    }

    protected void meterAdd(double amount) {
        if (this.isLocalPartner()) {
            SceneFx.get().meterAdd(this, amount);
        }
    }

    protected void meterShow() {
        if (this.isLocalPartner()) {
            SceneFx.get().meterShow(this);
        }
    }

    protected void meterHide() {
        if (this.isLocalPartner()) {
            SceneFx.get().meterHide(this);
        }
    }

    protected void meterReset() {
        if (this.isLocalPartner()) {
            SceneFx.get().meterReset(this);
        }
    }

    protected void fadeToBlack() {
        if (this.isLocalPartner()) {
            SceneFx.get().fadeToBlack(this);
        }
    }

    // ------------------------------------------------------------------ AI, interaction, saving

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.6) {
            @Override
            public boolean canUse() {
                return BaseGirlEntity.this.getCurrentAction() == Action.NULL && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return BaseGirlEntity.this.getCurrentAction() == Action.NULL && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (this.level().isClientSide()) {
            Component refusal = this.refusalFor(player);
            if (refusal != null) {
                player.sendOverlayMessage(refusal);
            } else {
                openActionScreen.accept(this);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return !this.isInScene() && super.isPushable();
    }

    @Override
    protected void pushEntities() {
        if (!this.isInScene()) {
            super.pushEntities();
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Dressed", this.isDressed());
        output.putString("Master", this.entityData.get(DATA_MASTER));
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.entityData.set(DATA_DRESSED, input.getBooleanOr("Dressed", true));
        this.entityData.set(DATA_MASTER, input.getStringOr("Master", ""));
        // Scenes are not saved: a girl always loads idle, with no partner.
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    /** Convenience for {@link GirlOption} prices. */
    protected static ItemStack stack(net.minecraft.world.item.Item item, int count) {
        return new ItemStack(item, count);
    }
}
