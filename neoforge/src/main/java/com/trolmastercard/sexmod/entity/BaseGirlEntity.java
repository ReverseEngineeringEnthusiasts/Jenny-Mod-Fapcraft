package com.trolmastercard.sexmod.entity;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animation.AnimationController;
import com.geckolib.util.GeckoLibUtil;
import com.trolmastercard.sexmod.custom.GirlDesign;
import com.trolmastercard.sexmod.form.PlayerForms;
import com.trolmastercard.sexmod.menu.GirlEquipmentMenu;
import com.trolmastercard.sexmod.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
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
    /** Which variant of a loop plays, for girls with several (e.g. Ellie's carry_slow1..4). */
    public static final EntityDataAccessor<Integer> DATA_VARIANT = SynchedEntityData.defineId(BaseGirlEntity.class, EntityDataSerializers.INT);

    /** Furthest a player may stand from a girl when asking her for something. */
    public static final double INTERACT_RANGE = 6.0;
    /** Players this close hear what she says. */
    public static final double CHAT_RANGE = 40.0;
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
    /** SERVER: where she is walking to sit down for a bed scene, or null. */
    private BedSearch.@Nullable Spot bedSpot;
    /** SERVER: the action she starts once she reaches {@link #bedSpot}. */
    private Action bedArrival = Action.NULL;
    private int bedWalkTicks;
    /** SERVER: placed at a bed spot with physics off; undone when the scene ends. */
    private boolean seated;
    /** She gives up walking to the bed after this many ticks. */
    public static final int BED_WALK_TIMEOUT = 400;

    protected BaseGirlEntity(EntityType<? extends BaseGirlEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        for (GirlEquipment piece : GirlEquipment.values()) {
            this.setDropChance(piece.slot, 2.0F); // above 1: always drops, undamaged
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 30.0)
                .add(Attributes.ATTACK_DAMAGE, 1.0)
                .add(Attributes.ATTACK_SPEED, 4.0)
                .add(Attributes.ATTACK_KNOCKBACK, 0.0)
                .add(Attributes.TEMPT_RANGE, 10.0);
    }

    // ------------------------------------------------------------------ per-girl hooks

    /** GeckoLib animation file id path, e.g. {@code "jenny/jenny"}. */
    public abstract String animationFile();

    /** The animation that plays for {@code action}, or {@code null} if this girl has none. */
    public abstract @Nullable String animationFor(Action action);

    /**
     * The options shown to {@code player} in the action menu, in order: the companion commands,
     * then this girl's scenes. Both sides call it; the server also uses it to decide whether a
     * requested option id is on offer.
     */
    public final List<GirlOption> options(Player player) {
        if (this.isInScene()) {
            // Mid-scene the partner only gets the choices the scene offers (see partnerMenuDuring).
            return this.isPartner(player) ? List.copyOf(this.sceneOptions(player)) : List.of();
        }
        List<GirlOption> options = new ArrayList<>(this.companionOptions(player));
        options.addAll(this.sceneOptions(player));
        return List.copyOf(options);
    }

    /** This girl's scene options (and anything else that is not a companion command), in order. */
    protected abstract List<GirlOption> sceneOptions(Player player);

    /** Start the scene for {@code option}. The player has already been validated and charged. */
    protected abstract void startOption(ServerPlayer player, GirlOption option);

    /**
     * Whether, during {@code action}, her partner chooses how the scene goes on from her menu
     * (1.12.2: Bia's talk ends by opening a second menu). The partner's client opens the menu when
     * the action starts, {@link #refusalFor} lets the partner through and {@link #sceneOptions}
     * must then return the choices.
     */
    protected boolean partnerMenuDuring(Action action) {
        return false;
    }

    /** CLIENT: bones of her rig not to draw right now (1.12.2 hid some per state in the model). */
    public List<String> hiddenBones() {
        return List.of();
    }

    /**
     * Whether she offers the companion commands (follow, home, equipment). 1.12.2's slime girl,
     * which was not an {@code AbstractGirlNpcEntity}, did not.
     */
    protected boolean isCompanionType() {
        return true;
    }

    /** Whether, as a companion, she fights and rides along (1.12.2's bee only followed). */
    public boolean fightsAndRides() {
        return true;
    }

    /** Whether her companion menu has the equipment screen. */
    protected boolean hasEquipment() {
        return true;
    }

    /** What a new companion has in hand, next to her bow. */
    protected ItemStack startingWeapon() {
        return new ItemStack(Items.IRON_SWORD);
    }

    /** 1.12.2's starting weapons, once: it filled the empty slots again on every load. */
    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData group) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, group);
        if (this.isCompanionType() && this.hasEquipment()) {
            this.setItemSlot(GirlEquipment.WEAPON.slot, this.startingWeapon());
            this.setItemSlot(GirlEquipment.BOW.slot, new ItemStack(Items.BOW));
        }
        return data;
    }

    /** Whether lethal damage knocks her down instead when she has a master. */
    protected boolean canBeDowned() {
        return true;
    }

    /** Pitch of her voice. */
    protected float voicePitch() {
        return 1.0F;
    }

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
        builder.define(DATA_VARIANT, 0);
        builder.define(DATA_ATTACK_MODE, 0);
        builder.define(DATA_ATTACK_COUNT, 0);
        builder.define(DATA_HOME, Optional.empty());
        builder.define(DATA_PLAYED_BY, -1);
        builder.define(DATA_PARTS, "");
    }

    // ------------------------------------------------------------------ design (the girl wand)

    /** Ids of the custom parts she wears, comma-separated ({@link GirlDesign}). */
    private static final EntityDataAccessor<String> DATA_PARTS = SynchedEntityData.defineId(BaseGirlEntity.class, EntityDataSerializers.STRING);
    private String shownParts = "";
    private List<Identifier> parts = List.of();

    public List<Identifier> getWornParts() {
        String synced = this.entityData.get(DATA_PARTS);
        if (!synced.equals(this.shownParts)) {
            List<Identifier> parsed = GirlDesign.parseParts(synced);
            this.parts = parsed == null ? List.of() : parsed;
            this.shownParts = synced;
        }
        return this.parts;
    }

    private void setParts(List<Identifier> parts) {
        this.entityData.set(DATA_PARTS, new GirlDesign(0, this.wearsParts() ? parts : List.of()).partList());
    }

    /** Whether resource pack parts go on her. Nobody checks what a pack adds, so goblins and kobolds take none. */
    public boolean wearsParts() {
        return true;
    }

    public GirlDesign getDesign() {
        return new GirlDesign(0, this.getWornParts());
    }

    /** SERVER, or the client on a girl that is only shown in a screen. */
    public void applyDesign(GirlDesign design) {
        this.setParts(design.parts());
    }

    public String getSceneId() {
        return this.entityData.get(DATA_SCENE);
    }

    /** SERVER only. */
    protected void setSceneId(String scene) {
        this.entityData.set(DATA_SCENE, scene);
    }

    public int getVariant() {
        return this.entityData.get(DATA_VARIANT);
    }

    /** SERVER only. */
    protected void setVariant(int variant) {
        this.entityData.set(DATA_VARIANT, variant);
    }

    /** SERVER: play the current action again from its first tick (e.g. a new loop variant). */
    protected void restartActionTimer() {
        this.actionTicks = 0;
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
        this.joinTicks = 0;
    }

    /** SERVER: ticks in a row the partner has stood close enough to join her (see partnerJoined). */
    private int joinTicks;

    /**
     * SERVER: whether the partner has now stood within {@code distance} blocks of her (measured
     * flat) for {@code delay} ticks in a row. Bed scenes wait for this before they start.
     */
    protected boolean partnerJoined(double distance, int delay) {
        Player partner = this.getPartner();
        if (partner == null) {
            return false;
        }
        double dx = partner.getX() - this.getX();
        double dz = partner.getZ() - this.getZ();
        if (dx * dx + dz * dz > distance * distance) {
            this.joinTicks = 0;
            return false;
        }
        return ++this.joinTicks > delay;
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

    // ------------------------------------------------------------------ companion

    /** Companion command ids, handled here for every girl. They are free and need no partner. */
    public static final String FOLLOW = "followme", STOP_FOLLOW = "stopfollowme", SET_HOME = "setnewhome",
            GO_HOME = "gohome", EQUIPMENT = "equipment";
    private static final Set<String> COMPANION_COMMANDS = Set.of(FOLLOW, STOP_FOLLOW, SET_HOME, GO_HOME, EQUIPMENT);
    /** Her home, synced so the client menu knows whether to offer "go home". */
    public static final EntityDataAccessor<Optional<BlockPos>> DATA_HOME =
            SynchedEntityData.defineId(BaseGirlEntity.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);
    /** Regeneration interval in ticks (1.12.2: every 80 ticks while hurt). */
    public static final int REGEN_INTERVAL = 80;
    /** SERVER: the dimension her home is in (homes are not reachable from other dimensions). */
    private @Nullable ResourceKey<Level> homeDimension;

    private List<GirlOption> companionOptions(Player player) {
        if (!this.isCompanionType()) {
            return List.of();
        }
        UUID master = this.getMaster();
        if (master == null) {
            return List.of(companion(FOLLOW));
        }
        if (!master.equals(player.getUUID())) {
            return List.of();
        }
        List<GirlOption> options = new ArrayList<>();
        options.add(companion(STOP_FOLLOW));
        options.add(companion(SET_HOME));
        if (this.hasReachableHome()) {
            options.add(companion(GO_HOME));
        }
        if (this.hasEquipment()) {
            options.add(companion(EQUIPMENT));
        }
        return options;
    }

    private static GirlOption companion(String id) {
        return new GirlOption(id, List.of(), false);
    }

    public Optional<BlockPos> getHome() {
        return this.entityData.get(DATA_HOME);
    }

    /** SERVER only. */
    public void setHome(BlockPos home) {
        this.entityData.set(DATA_HOME, Optional.of(home.immutable()));
        this.homeDimension = this.level().dimension();
    }

    /** Whether she has a home in this dimension. The client only knows a home exists. */
    private boolean hasReachableHome() {
        return this.getHome().isPresent() && (this.level().isClientSide() || this.level().dimension().equals(this.homeDimension));
    }

    /** SERVER: run a companion command for a player the request checks have already cleared. */
    private void runCompanionCommand(ServerPlayer player, String command) {
        switch (command) {
            case FOLLOW -> {
                this.setMaster(player.getUUID());
                this.speak(this.companionDialogue(FOLLOW), player.getName());
                this.companionSound(FOLLOW);
            }
            case STOP_FOLLOW -> {
                this.releaseMaster();
                this.speak(this.companionDialogue(STOP_FOLLOW));
                this.companionSound(STOP_FOLLOW);
            }
            case SET_HOME -> {
                this.setHome(this.blockPosition());
                player.sendOverlayMessage(Component.translatable("message.sexmod.home_set", this.getDisplayName()));
            }
            case GO_HOME -> {
                this.leaveCompanionPose();
                this.releaseMaster();
                this.getNavigation().stop();
                this.getHome().ifPresent(home -> this.faceTowards(Vec3.atBottomCenterOf(home)));
                this.setCurrentAction(Action.THROW_PEARL);
                this.speak(this.companionDialogue(GO_HOME));
                this.companionSound(GO_HOME);
            }
            case EQUIPMENT -> player.openMenu(new SimpleMenuProvider(
                    (id, inventory, p) -> GirlEquipmentMenu.server(id, inventory, this),
                    this.getDisplayName()));
            default -> {
            }
        }
    }

    private void releaseMaster() {
        this.setMaster(null);
        this.setTarget(null);
        if (this.isDowned()) {
            this.setCurrentAction(Action.NULL); // 1.12.2: a girl without a master is never downed
        }
    }

    void faceTowards(Vec3 spot) {
        float yaw = (float) (Mth.atan2(spot.z - this.getZ(), spot.x - this.getX()) * (180.0 / Math.PI)) - 90.0F;
        this.setYRot(yaw);
        this.setYBodyRot(yaw);
        this.setYHeadRot(yaw);
    }

    /** SERVER: get off any mount and drop combat poses, e.g. before a scene or the pearl throw. */
    private void leaveCompanionPose() {
        if (this.isPassenger()) {
            this.stopRiding();
        }
        this.noPhysics = false;
        this.setNoGravity(false);
        this.setAttackMode(0);
        if (this.isCompanionFree() && !this.isDowned()) {
            this.setCurrentAction(Action.NULL);
        }
    }

    /**
     * SERVER: the pearl throw home. {@code throwpearl} fires {@code pearl} twice: at the throw (sound)
     * and when the pearl lands, where she teleports home.
     */
    private void tickPearlThrow(int ticks) {
        int pearl = SceneTimings.occurrenceAt(this.animationFile(), String.valueOf(this.animationFor(Action.THROW_PEARL)), "pearl", ticks);
        this.getNavigation().stop();
        if (pearl == 0) {
            this.playSound(SoundEvents.ENDER_PEARL_THROW, 0.5F, 0.4F / (this.getRandom().nextFloat() * 0.4F + 0.8F));
        } else if (pearl == 1) {
            this.teleportHome();
        }
    }

    private void teleportHome() {
        Optional<BlockPos> home = this.getHome();
        if (home.isPresent() && this.hasReachableHome() && this.level() instanceof ServerLevel level) {
            BlockPos pos = home.get();
            level.getChunk(pos); // load it so she arrives in a loaded chunk and is saved with it
            this.portalParticles(level);
            this.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            this.portalParticles(level);
            this.playSound(SoundEvents.PLAYER_TELEPORT, 1.0F, 1.0F);
            this.onArriveHome();
        }
        this.setCurrentAction(Action.NULL);
    }

    protected void portalParticles(ServerLevel level) {
        level.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.0, this.getZ(), 32, 0.2, 0.6, 0.2, 0.5);
    }

    /** SERVER: 1.12.2's regeneration, every {@link #REGEN_INTERVAL} ticks while hurt. */
    protected void regenerate(ServerLevel level) {
        if (this.tickCount % REGEN_INTERVAL != 0 || this.getHealth() >= this.getMaxHealth()) {
            return;
        }
        if (this.getMaster() == null) {
            this.heal(1.0F);
            return;
        }
        boolean danger = !level.getEntitiesOfClass(Monster.class,
                this.getBoundingBox().inflate(7.0, 1.0, 7.0)).isEmpty();
        int amount = danger ? 1 : 4;
        this.heal(amount);
        level.sendParticles(ParticleTypes.HEART, this.getX(), this.getY() + 1.0 + this.getRandom().nextDouble(),
                this.getZ(), amount, 0.5, 0.5, 0.5, 0.0);
    }

    /** Lethal damage downs a girl with a master instead (1.12.2's {@code DownedGirlEvents}); /kill still kills. */
    @Override
    public void die(DamageSource source) {
        if (!this.level().isClientSide() && this.canBeDowned() && this.getMaster() != null && !this.isDowned()
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            this.setHealth(1.0F);
            if (this.isInScene()) {
                this.endScene();
            }
            this.leaveCompanionPose();
            this.setTarget(null);
            this.getNavigation().stop();
            this.setCurrentAction(Action.DOWNED);
            return;
        }
        super.die(source);
    }

    /** While downed only damage that bypasses invulnerability (the void, /kill) hurts her. */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (this.isDowned() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        return super.hurtServer(level, source, damage);
    }

    /** Back on her feet once fully healed. */
    @Override
    public void heal(float amount) {
        super.heal(amount);
        if (!this.level().isClientSide() && this.isDowned() && this.getHealth() >= this.getMaxHealth()) {
            this.setCurrentAction(Action.NULL);
        }
    }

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

    /** The player drawn as the {@code steve} body of her rig right now, whose own model is hidden. */
    public @Nullable Player riggedPlayer() {
        return this.getCurrentAction().hasPlayer ? this.getPartner() : null;
    }

    /** The player she is drawn on, e.g. a goblin on a shoulder; null for every girl that stands by herself. */
    public @Nullable Player attachedTo() {
        return null;
    }

    /** What she holds in her other hand (bone {@code offhand}), and its size. */
    public ItemStack shownOffhandItem() {
        return ItemStack.EMPTY;
    }

    public float offhandItemScale() {
        return 1.0F;
    }

    /** What she holds outside of fights. */
    public ItemStack shownItem() {
        return ItemStack.EMPTY;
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

    // ------------------------------------------------------------------ standing in for a transformed player

    /** The transformed player this girl stands in for during a scene, or -1 for a real girl. */
    private static final EntityDataAccessor<Integer> DATA_PLAYED_BY = SynchedEntityData.defineId(BaseGirlEntity.class, EntityDataSerializers.INT);

    public boolean isPlayedForm() {
        return this.entityData.get(DATA_PLAYED_BY) != -1;
    }

    public boolean isPlayedBy(Player player) {
        return this.entityData.get(DATA_PLAYED_BY) == player.getId();
    }

    public @Nullable Player playedBy() {
        return this.isPlayedForm() && this.level().getEntity(this.entityData.get(DATA_PLAYED_BY)) instanceof Player player ? player : null;
    }

    /** Not a custom name: that would float in front of the partner's camera. */
    @Override
    public Component getName() {
        Player owner = this.playedBy();
        return owner != null ? owner.getName() : super.getName();
    }

    /** SERVER: stand in for {@code owner} from here on. She is never saved and leaves when the scene ends. */
    public void playForm(ServerPlayer owner, boolean dressed) {
        this.entityData.set(DATA_PLAYED_BY, owner.getId());
        this.setDressed(dressed);
        this.setInvulnerable(true);
        this.snapTo(owner.getX(), owner.getY(), owner.getZ(), owner.getYRot(), 0.0F);
    }

    /**
     * SERVER: start {@code scene} with {@code partner} in a transformed player's name. Both have
     * agreed to exactly this one ({@code form.FormScenes}), so girls with a menu of their own along
     * the way skip it, and nothing is paid.
     */
    public void startFormScene(ServerPlayer partner, String scene) {
        this.startOption(partner, new GirlOption(scene, List.of(), true));
    }

    /** Keeps the owner, whose body is hidden meanwhile, where she is. False once it is over. */
    private boolean tickPlayedForm() {
        if (!(this.playedBy() instanceof ServerPlayer owner) || !owner.isAlive() || !this.isInScene()) {
            if (this.isInScene()) {
                this.endScene();
            }
            this.discard();
            return false;
        }
        this.anchor(owner);
        return true;
    }

    private void leaveForm() {
        if (this.playedBy() instanceof ServerPlayer owner) {
            PlayerForms.onSceneOver(owner, this.isDressed());
        }
        this.discard();
    }

    @Override
    public boolean shouldBeSaved() {
        return !this.isPlayedForm() && super.shouldBeSaved();
    }

    // ------------------------------------------------------------------ server-side validation

    /** Why a player may not use this girl right now, or {@code null} if they may. */
    public @Nullable Component refusalFor(Player player) {
        UUID master = this.getMaster();
        if (master != null && !master.equals(player.getUUID())) {
            return Component.translatable("message.sexmod.not_your_girl", this.getDisplayName());
        }
        if (this.isInScene()) {
            if (this.isPartner(player) && this.partnerMenuDuring(this.getCurrentAction())) {
                return this.distanceToSqr(player) > INTERACT_RANGE * INTERACT_RANGE
                        ? Component.translatable("message.sexmod.too_far") : null;
            }
            return Component.translatable("message.sexmod.busy", this.getDisplayName());
        }
        if (!this.isCompanionFree() || this.isDowned()) {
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
        if (COMPANION_COMMANDS.contains(option.id())) {
            this.runCompanionCommand(player, option.id());
            return;
        }
        if (!option.price().isEmpty() && !player.isCreative()) {
            if (!GirlOption.takePrice(player, option.price())) {
                player.sendOverlayMessage(Component.translatable("message.sexmod.cannot_afford", GirlOption.describe(option.price())));
                return;
            }
        }
        this.leaveCompanionPose();
        this.getNavigation().stop();
        this.getLookControl().setLookAt(player);
        this.startOption(player, option);
    }

    /** Entry point for {@code SceneInputPayload}, on the server thread. */
    public void handleSceneInput(ServerPlayer player, SceneInput input) {
        if (input == SceneInput.LEAVE && this.isPlayedBy(player)) {
            this.endScene();
            return;
        }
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
        this.sceneYaw = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
        this.holdSceneYaw(true);
        partner.teleportTo(partner.level(), partner.getX(), partner.getY(), partner.getZ(), Set.of(),
                this.sceneYaw + 180.0F, 0.0F, true);
        this.setPartner(partner);
        this.setCurrentAction(first);
        partner.sendOverlayMessage(Component.translatable("message.sexmod.scene_controls", Component.keybind("key.sexmod.leave_scene")));
    }

    /**
     * SERVER: start a bed scene. She takes {@code partner} as her partner, walks to the nearest
     * free {@code poses} spot at a bed, sits there with physics off and starts {@code onArrival}.
     * Returns false, changing nothing, when there is no bed in range.
     */
    protected boolean leadToBed(ServerPlayer partner, List<BedSearch.Pose> poses, Action onArrival) {
        Optional<BedSearch.Spot> spot = BedSearch.nearest(this.level(), this.position(), poses);
        if (spot.isEmpty()) {
            return false;
        }
        this.bedSpot = spot.get();
        this.bedArrival = onArrival;
        this.bedWalkTicks = 0;
        this.setPartner(partner);
        this.setCurrentAction(Action.NULL);
        partner.sendOverlayMessage(Component.translatable("message.sexmod.scene_controls", Component.keybind("key.sexmod.leave_scene")));
        return true;
    }

    /**
     * SERVER: turn the partner's view relative to her heading, e.g. when a bed scene starts with
     * the partner lying in her rig (1.12.2 set {@code rotationYaw} the same way).
     */
    protected void turnPartner(float yawFromHers, float pitch) {
        if (this.getPartner() instanceof ServerPlayer partner) {
            partner.teleportTo(partner.level(), partner.getX(), partner.getY(), partner.getZ(), Set.of(),
                    this.getYRot() + yawFromHers, pitch, true);
        }
    }

    /** SERVER: move her {@code blocks} along her heading, e.g. from the bed's edge onto it. */
    protected void stepForward(double blocks) {
        double yaw = Math.toRadians(this.getYRot());
        this.setPos(this.getX() - Math.sin(yaw) * blocks, this.getY(), this.getZ() + Math.cos(yaw) * blocks);
    }

    /** CLIENT: the size she is drawn at (Allie shrinks as she leaves). */
    public float renderScale(float partialTick) {
        return 1.0F;
    }

    /** Whether she is still walking to the bed for a bed scene. */
    public boolean isWalkingToBed() {
        return this.bedSpot != null;
    }

    /** Called when she cannot reach the bed in time; the scene then ends. */
    protected void onBedUnreachable() {
    }

    private void tickBedWalk() {
        BedSearch.Spot spot = this.bedSpot;
        if (spot == null) {
            return;
        }
        double dx = spot.pos().x - this.getX();
        double dz = spot.pos().z - this.getZ();
        if (dx * dx + dz * dz <= 1.0 && Math.abs(spot.pos().y - this.getY()) < 1.5) {
            this.bedSpot = null;
            this.getNavigation().stop();
            this.seated = true;
            this.noPhysics = true;
            this.setNoGravity(true);
            this.setDeltaMovement(Vec3.ZERO);
            this.setPos(spot.pos());
            this.sceneYaw = spot.yaw();
            this.holdSceneYaw(true);
            this.setCurrentAction(this.bedArrival);
            return;
        }
        if (++this.bedWalkTicks > BED_WALK_TIMEOUT) {
            this.onBedUnreachable();
            this.endScene();
            return;
        }
        if (dx * dx + dz * dz <= 4.0) {
            // The path ends at the block next to the bed; walk the last stretch straight
            // (1.12.2's tickPathVelocity did the same).
            this.getNavigation().stop();
            this.getMoveControl().setWantedPosition(spot.pos().x, spot.pos().y, spot.pos().z, 0.7);
        } else if (this.bedWalkTicks % 20 == 1 || this.getNavigation().isDone()) {
            this.getNavigation().moveTo(spot.pos().x, spot.pos().y, spot.pos().z, 0.7);
        }
    }

    public void endScene() {
        Player partner = this.getPartner();
        boolean placed = this.getCurrentAction().hasPlayer;
        boolean wasSeated = this.seated;
        this.setPartner(null);
        this.setCurrentAction(Action.NULL);
        this.setSceneId("");
        this.bedSpot = null;
        if (this.seated) {
            this.seated = false;
            this.noPhysics = false;
            this.setNoGravity(false);
        }
        if (placed && partner instanceof ServerPlayer player && player.isAlive()) {
            // Step the partner out of her: one block in front of her, or behind her at a bed,
            // where the bed is in front.
            double yaw = Math.toRadians(this.getYRot());
            double step = wasSeated ? -0.8 : 1.2;
            player.teleportTo(this.getX() - Math.sin(yaw) * step, this.getY(), this.getZ() + Math.cos(yaw) * step);
        }
        if (this.isPlayedForm()) {
            this.leaveForm();
        }
    }

    /** Keeps her body (and, while the partner is in her rig, her head) on the scene heading. */
    private void holdSceneYaw(boolean head) {
        this.setYRot(this.sceneYaw);
        this.setYBodyRot(this.sceneYaw);
        if (head) {
            this.setYHeadRot(this.sceneYaw);
        }
    }

    /**
     * During a scene the partner's body is the {@code steve} bone of her rig, so the real player
     * is kept where the rig is (her position) and hidden by the client. Corrects drift only.
     */
    private void anchor(Player player) {
        if (player instanceof ServerPlayer serverPlayer && player.distanceToSqr(this.getX(), this.getY(), this.getZ()) > 0.09) {
            serverPlayer.teleportTo(this.getX(), this.getY(), this.getZ());
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel level)) {
            this.clientTick();
            return;
        }
        if (this.isPlayedForm() && !this.tickPlayedForm()) {
            return;
        }
        if (this.getHome().isEmpty()) {
            this.setHome(this.blockPosition()); // 1.12.2: home defaults to where she first stood
        }
        this.regenerate(level);
        if (this.isDowned()) {
            if (this.getMaster() == null) {
                this.setCurrentAction(Action.NULL);
            } else {
                this.getNavigation().stop();
                this.setDeltaMovement(this.getDeltaMovement().multiply(0.0, 1.0, 0.0));
            }
        }

        if (this.isInScene()) {
            Player partner = this.getPartner();
            if (partner == null || !partner.isAlive() || this.distanceToSqr(partner) > SCENE_LEASH * SCENE_LEASH) {
                this.endScene();
                return;
            }
            if (this.bedSpot != null) {
                this.tickBedWalk();
                return;
            }
            this.getNavigation().stop();
            this.holdSceneYaw(this.getCurrentAction().hasPlayer);
            if (this.getCurrentAction().hasPlayer) {
                this.anchor(partner);
            } else {
                this.getLookControl().setLookAt(partner);
            }
        }

        Action action = this.getCurrentAction();
        if (action == Action.NULL) {
            return;
        }
        int ticks = this.actionTicks++;
        if (action == Action.THROW_PEARL) {
            this.tickPearlThrow(ticks);
        } else {
            this.onActionTick(action, ticks);
        }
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

    /** CLIENT: the action the local partner's menu was last opened for. */
    private Action menuOpenedFor = Action.NULL;

    private void clientTick() {
        Action action = this.getCurrentAction();
        if (action != this.menuOpenedFor) {
            this.menuOpenedFor = Action.NULL;
            if (this.partnerMenuDuring(action) && this.isLocalPartner()) {
                this.menuOpenedFor = action;
                openActionScreen.accept(this);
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

    /**
     * Whether {@code ticks} is the last tick of {@code action} before its timeline ends, i.e. the
     * moment to act instead of {@link #nextAfter} (which would then not run).
     */
    protected boolean isLastTick(Action action, int ticks) {
        OptionalInt length = this.actionLength(action);
        return length.isPresent() && ticks + 1 >= length.getAsInt();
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
            this.level().playLocalSound(this.getX(), this.getY(), this.getZ(), sound, SoundSource.NEUTRAL, volume, this.voicePitch(), false);
        }
    }

    /**
     * The translation key for a companion line ({@code followme}, {@code stopfollowme},
     * {@code gohome}). Jenny's keys are the defaults; girls with their own lines override this.
     */
    protected String companionDialogue(String line) {
        String girl = this.animationFile().substring(0, this.animationFile().indexOf('/'));
        return girl + ".dialogue." + switch (line) {
            case "stopfollowme" -> "bye";
            case "gohome" -> "bye2";
            default -> line;
        };
    }

    /** SERVER: a sound to go with a companion line (1.12.2 played some per girl). */
    protected void companionSound(String line) {
    }

    /** SERVER: after the pearl lands her at home. */
    protected void onArriveHome() {
    }

    /** SERVER: play {@code group[index]} at her position for everyone nearby. */
    protected void serverSound(String group, int index, float volume) {
        SoundEvent sound = ModSounds.get(group, index);
        if (sound != null && !this.level().isClientSide()) {
            this.level().playSound(null, this.getX(), this.getY(), this.getZ(), sound, SoundSource.NEUTRAL, volume, this.voicePitch());
        }
    }

    /**
     * SERVER: {@code <girl> text} in the chat of every player within {@link #CHAT_RANGE}, for lines
     * that follow a server decision (the client never learns on its own that a command went through).
     */
    protected void speak(String key, Object... args) {
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        Component line = this.chatLine(Component.translatable(key, args));
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(this) <= CHAT_RANGE * CHAT_RANGE) {
                player.sendSystemMessage(line);
            }
        }
    }

    /** How a line of hers shows in chat: {@code <girl> text}. */
    protected Component chatLine(Component text) {
        return Component.literal("<").append(this.getName()).append("> ").append(text);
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
        if (this.getNavigation() instanceof GroundPathNavigation ground) {
            ground.setCanOpenDoors(true);
        }
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new CompanionGoal(this));
        if (this.getNavigation() instanceof GroundPathNavigation) {
            this.goalSelector.addGoal(2, new OpenDoorGoal(this, true)); // flying girls cannot use doors
        }
        this.goalSelector.addGoal(3, new TemptGoal(this, 0.67,
                stack -> stack.is(Items.EMERALD) || stack.is(Items.DIAMOND)
                        || stack.is(Items.GOLD_INGOT) || stack.is(Items.ENDER_PEARL), false) {
            @Override
            public boolean canUse() {
                return BaseGirlEntity.this.isIdle() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return BaseGirlEntity.this.isIdle() && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.6) {
            @Override
            public boolean canUse() {
                return BaseGirlEntity.this.isIdle() && BaseGirlEntity.this.getMasterPlayer() == null && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return BaseGirlEntity.this.isIdle() && BaseGirlEntity.this.getMasterPlayer() == null && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F) {
            @Override
            public boolean canUse() {
                return !BaseGirlEntity.this.isDowned() && super.canUse();
            }
        });
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this) {
            @Override
            public boolean canUse() {
                return BaseGirlEntity.this.isIdle() && super.canUse();
            }
        });
    }

    /** No scene and no action at all: free to wander, look around or be tempted. */
    private boolean isIdle() {
        return this.getCurrentAction() == Action.NULL && !this.isInScene();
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
        this.getHome().ifPresent(home -> output.putLong("Home", home.asLong()));
        if (this.homeDimension != null) {
            output.putString("HomeDimension", this.homeDimension.identifier().toString());
        }
        output.putBoolean("Downed", this.isDowned());
        output.putString("Parts", this.entityData.get(DATA_PARTS));
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.entityData.set(DATA_DRESSED, input.getBooleanOr("Dressed", true));
        this.entityData.set(DATA_MASTER, input.getStringOr("Master", ""));
        input.getLong("Home").ifPresent(home -> this.entityData.set(DATA_HOME, Optional.of(BlockPos.of(home))));
        this.homeDimension = input.getString("HomeDimension")
                .map(Identifier::tryParse)
                .map(id -> ResourceKey.create(Registries.DIMENSION, id))
                .orElse(this.getHome().isPresent() ? Level.OVERWORLD : null);
        List<Identifier> parts = GirlDesign.parseParts(input.getStringOr("Parts", ""));
        this.setParts(parts == null ? List.of() : parts);
        if (input.getBooleanOr("Downed", false) && this.getMaster() != null) {
            this.entityData.set(DATA_ACTION, Action.DOWNED.ordinal()); // the one action that is saved
        }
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
