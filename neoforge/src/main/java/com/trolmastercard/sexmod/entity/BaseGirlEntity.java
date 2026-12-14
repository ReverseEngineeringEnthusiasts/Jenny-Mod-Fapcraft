package com.trolmastercard.sexmod.entity;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.util.GeckoLibUtil;
import net.minecraft.network.chat.Component;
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

    /** Furthest a player may stand from a girl when asking her for something. */
    public static final double INTERACT_RANGE = 6.0;
    /** A scene ends if its partner wanders further away than this. */
    public static final double SCENE_LEASH = 12.0;

    /** Set by the client entry point; opens the action menu. Never called on a dedicated server. */
    public static Consumer<BaseGirlEntity> openActionScreen = girl -> {};

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private int actionTicks;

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

    // ------------------------------------------------------------------ synced state

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ACTION, Action.NULL.ordinal());
        builder.define(DATA_DRESSED, true);
        builder.define(DATA_MASTER, "");
        builder.define(DATA_PARTNER, -1);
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
        this.setPartner(partner);
        this.setCurrentAction(first);
        partner.sendOverlayMessage(Component.translatable("message.sexmod.scene_controls"));
    }

    public void endScene() {
        this.setPartner(null);
        this.setCurrentAction(Action.NULL);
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
            this.getLookControl().setLookAt(partner);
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
            Action next = this.nextAfter(action);
            if (next == Action.NULL && this.isInScene()) {
                this.endScene();
            } else {
                this.setCurrentAction(next);
            }
        }
    }

    /** How long {@code action} runs before {@link #nextAfter}; empty for input-driven loops. */
    protected OptionalInt actionLength(Action action) {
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
