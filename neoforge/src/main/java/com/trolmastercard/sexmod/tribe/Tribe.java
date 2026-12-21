package com.trolmastercard.sexmod.tribe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trolmastercard.sexmod.entity.KoboldEntity;
import com.trolmastercard.sexmod.entity.KoboldLook;
import com.trolmastercard.sexmod.item.DragonStaffItem;
import com.trolmastercard.sexmod.network.TribeInfoPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.event.EventHooks;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * One kobold tribe: who belongs to it, who leads it, whom it follows, its beds, chests, jobs and
 * enemies. Members can be unloaded; the tribe remembers them. The server owns all of it.
 */
public final class Tribe {
    static final Codec<Tribe> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(tribe -> tribe.id),
            Codec.INT.fieldOf("color").forGetter(tribe -> tribe.color),
            Codec.STRING.optionalFieldOf("name", "").forGetter(tribe -> tribe.name),
            UUIDUtil.CODEC.optionalFieldOf("master").forGetter(tribe -> Optional.ofNullable(tribe.master)),
            UUIDUtil.CODEC.optionalFieldOf("leader").forGetter(tribe -> Optional.ofNullable(tribe.leader)),
            Codec.BOOL.optionalFieldOf("following", false).forGetter(tribe -> tribe.following),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, BlockPos.CODEC).fieldOf("members").forGetter(tribe -> tribe.members),
            BlockPos.CODEC.listOf().optionalFieldOf("beds", List.of()).forGetter(tribe -> List.copyOf(tribe.beds)),
            BlockPos.CODEC.listOf().optionalFieldOf("chests", List.of()).forGetter(tribe -> List.copyOf(tribe.chests)),
            TribeTask.CODEC.listOf().optionalFieldOf("tasks", List.of()).forGetter(tribe -> tribe.tasks),
            BlockPos.CODEC.optionalFieldOf("camp").forGetter(tribe -> Optional.ofNullable(tribe.camp))
    ).apply(instance, Tribe::new));

    public static final int MAX_NAME = 15;
    /** Enemies further than this from the leader are let go; rival tribes this close are attacked. */
    public static final double FIGHT_RANGE = 30.0;
    private static final int MAX_TASKS = 16, MAX_MARKS = 256;

    public final UUID id;
    private final int color;
    private String name;
    private @Nullable UUID master;
    private @Nullable UUID leader;
    private boolean following;
    private final Map<UUID, BlockPos> members = new LinkedHashMap<>();
    /** The foot block of each marked bed. */
    private final Set<BlockPos> beds = new LinkedHashSet<>();
    private final Set<BlockPos> chests = new LinkedHashSet<>();
    private final List<TribeTask> tasks = new ArrayList<>();
    /** A wild tribe's campfire for the night, taken away again in the morning. */
    private @Nullable BlockPos camp;

    private final Set<LivingEntity> enemies = new HashSet<>();
    /** A wild tribe's next stop. */
    private @Nullable BlockPos destination;
    private boolean resting;
    private @Nullable Boolean restingOverride;

    private Tribe(UUID id, int color, String name, Optional<UUID> master, Optional<UUID> leader, boolean following, Map<UUID, BlockPos> members,
                  List<BlockPos> beds, List<BlockPos> chests, List<TribeTask> tasks, Optional<BlockPos> camp) {
        this.id = id;
        this.color = color;
        this.name = name;
        this.master = master.orElse(null);
        this.leader = leader.orElse(null);
        this.following = following;
        this.members.putAll(members);
        this.beds.addAll(beds);
        this.chests.addAll(chests);
        this.tasks.addAll(tasks);
        this.camp = camp.orElse(null);
    }

    Tribe(UUID id, KoboldEntity founder) {
        this(id, founder.getLook().body(), founder.getTribeName(), Optional.ofNullable(founder.getMaster()), Optional.empty(), false,
                Map.of(), List.of(), List.of(), List.of(), Optional.empty());
    }

    // ------------------------------------------------------------------ members

    public String name() {
        return this.name;
    }

    public int color() {
        return this.color;
    }

    public @Nullable UUID master() {
        return this.master;
    }

    public boolean isFollowing() {
        return this.following;
    }

    /** Everyone, loaded or not. */
    public int size() {
        return this.members.size();
    }

    public boolean isLeader(KoboldEntity kobold) {
        return kobold.getUUID().equals(this.leader);
    }

    void add(KoboldEntity kobold) {
        this.members.put(kobold.getUUID(), kobold.blockPosition());
        if (this.leader == null && kobold.wantsToLead()) {
            this.leader = kobold.getUUID();
        }
    }

    public List<KoboldEntity> loaded(ServerLevel level) {
        List<KoboldEntity> loaded = new ArrayList<>();
        for (UUID id : this.members.keySet()) {
            if (level.getEntity(id) instanceof KoboldEntity kobold && kobold.isAlive()) {
                loaded.add(kobold);
            }
        }
        return loaded;
    }

    public @Nullable KoboldEntity leader(ServerLevel level) {
        return this.leader != null && level.getEntity(this.leader) instanceof KoboldEntity kobold && kobold.isAlive() ? kobold : null;
    }

    /** SERVER: she is dead or removed for good. */
    public void lose(ServerLevel level, KoboldEntity kobold) {
        if (this.members.remove(kobold.getUUID()) == null) {
            return;
        }
        this.tasks.forEach(task -> task.release(kobold.getUUID()));
        if (kobold.getUUID().equals(this.leader)) {
            this.leader = null;
        }
        if (this.members.isEmpty()) {
            this.breakCamp(level);
            this.tellMaster(level, Component.translatable("message.sexmod.tribe_eradicated").withStyle(ChatFormatting.RED), false);
            Tribes.of(level).remove(this);
        }
    }

    private void tellMaster(ServerLevel level, Component text, boolean overlay) {
        ServerPlayer player = this.master == null ? null : level.getServer().getPlayerList().getPlayer(this.master);
        if (player != null) {
            if (overlay) {
                player.sendOverlayMessage(text);
            } else {
                player.sendSystemMessage(text);
            }
        }
    }

    public void tellMaster(ServerLevel level, Component text) {
        this.tellMaster(level, text, false);
    }

    // ------------------------------------------------------------------ claiming and commands (validated requests)

    /** SERVER: {@code player} names the wild tribe {@code kobold} belongs to and becomes its master. */
    public static boolean claim(ServerPlayer player, KoboldEntity kobold, String requestedName) {
        ServerLevel level = player.level();
        Tribe tribe = kobold.getTribe();
        String name = StringUtil.filterText(requestedName).strip();
        if (tribe == null || tribe.master != null || !DragonStaffItem.isHeldBy(player) || !kobold.isAlive() || player.isSpectator()
                || kobold.distanceToSqr(player) > com.trolmastercard.sexmod.entity.BaseGirlEntity.INTERACT_RANGE * com.trolmastercard.sexmod.entity.BaseGirlEntity.INTERACT_RANGE
                || tribe.enemies.contains(player) || name.isEmpty() || name.length() > MAX_NAME) {
            return false;
        }
        if (Tribes.of(level).ownedBy(player) != null) {
            player.sendOverlayMessage(Component.translatable("message.sexmod.tribe_already"));
            return false;
        }
        tribe.master = player.getUUID();
        tribe.name = name;
        tribe.following = true;
        tribe.destination = null;
        tribe.tasks.clear();
        tribe.breakCamp(level);
        tribe.syncMembers(level);
        level.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("message.sexmod.tribe_formed", player.getDisplayName(),
                Component.literal(name).withStyle(KoboldLook.chatColor(tribe.color))), false);
        return true;
    }

    /** Commands of the Dragon Staff. The server works out what the player looks at by itself. */
    public enum Command {
        FOLLOW, MARK, WORK;

        public static @Nullable Command byId(String id) {
            for (Command command : values()) {
                if (command.id().equals(id)) {
                    return command;
                }
            }
            return null;
        }

        public String id() {
            return this.name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** SERVER: run a staff command for the player who holds the staff. */
    public static void command(ServerPlayer player, Command command) {
        if (!DragonStaffItem.isHeldBy(player) || player.isSpectator()) {
            return;
        }
        ServerLevel level = player.level();
        Tribe tribe = Tribes.of(level).ownedBy(player);
        if (tribe == null) {
            player.sendOverlayMessage(Component.translatable("message.sexmod.tribe_none"));
            return;
        }
        if (command == Command.FOLLOW) {
            tribe.setFollowing(level, !tribe.following);
            player.sendOverlayMessage(Component.translatable(tribe.following ? "message.sexmod.tribe_follows" : "message.sexmod.tribe_stays"));
        } else {
            HitResult hit = player.pick(player.blockInteractionRange(), 1.0F, false);
            if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK) {
                if (command == Command.MARK) {
                    tribe.toggleMark(player, block.getBlockPos());
                } else {
                    tribe.toggleWork(player, block.getBlockPos(), block.getDirection().getOpposite());
                }
            }
        }
        Tribes.of(level).setDirty();
        Tribes.sendInfo(player, tribe);
    }

    /** SERVER. */
    public void setFollowing(ServerLevel level, boolean following) {
        this.following = following;
        this.syncMembers(level);
    }

    /** A bed for the tribe to sleep in, or a chest for what it digs up. */
    void toggleMark(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.level();
        BlockState state = level.getBlockState(pos);
        Set<BlockPos> marks;
        if (state.getBlock() instanceof BedBlock) {
            marks = this.beds;
            pos = bedFoot(state, pos);
        } else if (state.getBlock() instanceof ChestBlock) {
            marks = this.chests;
        } else {
            return;
        }
        if (!marks.remove(pos) && marks.size() < MAX_MARKS && level.mayInteract(player, pos)) {
            marks.add(pos.immutable());
        }
    }

    private static BlockPos bedFoot(BlockState bed, BlockPos pos) {
        return bed.getValue(BedBlock.PART) == BedPart.FOOT ? pos : pos.relative(bed.getValue(BedBlock.FACING).getOpposite());
    }

    /** Fell the tree or dig into the wall the player looks at; a job that is already there is called off. */
    void toggleWork(ServerPlayer player, BlockPos pos, Direction facing) {
        ServerLevel level = player.level();
        for (TribeTask task : List.copyOf(this.tasks)) {
            if (task.contains(pos)) {
                this.cancel(level, task);
                return;
            }
        }
        BlockState state = level.getBlockState(pos);
        TribeTask task;
        if (TribeTask.isLog(state)) {
            task = TribeTask.fell(level, pos);
        } else {
            BlockPos start = TribeTask.isDiggable(state) ? corridorStart(player, pos, facing) : null;
            if (start == null) {
                player.sendOverlayMessage(Component.translatable("message.sexmod.tribe_no_work"));
                return;
            }
            task = TribeTask.mine(start, facing);
        }
        if (this.beds.size() < this.members.size()) {
            player.sendSystemMessage(Component.translatable("message.sexmod.tribe_needs_beds", this.beds.size(), this.members.size()));
            return;
        }
        if (this.tasks.size() >= MAX_TASKS) {
            player.sendOverlayMessage(Component.translatable("message.sexmod.tribe_busy"));
            return;
        }
        for (BlockPos cell : task.area()) {
            if (level.isLoaded(cell) && level.getBlockState(cell).getDestroySpeed(level, cell) < 0.0F) {
                player.sendOverlayMessage(Component.translatable("message.sexmod.tribe_bedrock"));
                return;
            }
            if (!player.mayBuild() || !level.mayInteract(player, cell)) {
                player.sendOverlayMessage(Component.translatable("message.sexmod.tribe_not_allowed"));
                return;
            }
        }
        this.tasks.add(task);
    }

    /** 1.12.2: the corridor starts on the floor in front of the wall, at most three blocks below the block picked. */
    private static @Nullable BlockPos corridorStart(ServerPlayer player, BlockPos pos, Direction facing) {
        if (facing.getAxis().isVertical() || pos.getY() < Math.floor(player.getY())) {
            return null;
        }
        BlockPos start = pos;
        while (player.level().isEmptyBlock(start.relative(facing.getOpposite()).below())) {
            start = start.below();
            if (pos.getY() - start.getY() > 3) {
                return null;
            }
        }
        return start;
    }

    // ------------------------------------------------------------------ jobs

    public List<TribeTask> tasks() {
        return List.copyOf(this.tasks);
    }

    public @Nullable TribeTask taskOf(KoboldEntity kobold) {
        for (TribeTask task : this.tasks) {
            if (task.hasWorker(kobold.getUUID())) {
                return task;
            }
        }
        return null;
    }

    public void release(KoboldEntity kobold) {
        this.tasks.forEach(task -> task.release(kobold.getUUID()));
    }

    public void cancel(ServerLevel level, TribeTask task) {
        this.tasks.remove(task);
        for (KoboldEntity kobold : this.loaded(level)) {
            if (task.hasWorker(kobold.getUUID())) {
                kobold.stopWorking();
            }
        }
    }

    private void updateTasks(ServerLevel level, List<KoboldEntity> loaded) {
        for (TribeTask task : List.copyOf(this.tasks)) {
            if (task.isLoaded(level) && task.remaining(level).isEmpty()
                    && loaded.stream().noneMatch(kobold -> task.hasWorker(kobold.getUUID()) && kobold.isWorking())) {
                task.finish(level);
                this.cancel(level, task);
            }
        }
        if (this.following && this.master != null || this.resting || !this.enemies.isEmpty()) {
            this.tasks.forEach(TribeTask::releaseAll);
            return;
        }
        for (TribeTask task : this.tasks) {
            while (!task.isFull()) {
                KoboldEntity worker = loaded.stream()
                        .filter(kobold -> this.taskOf(kobold) == null && kobold.canWork())
                        .min(Comparator.comparingDouble(kobold -> kobold.distanceToSqr(task.start.getCenter()))).orElse(null);
                if (worker == null) {
                    return;
                }
                task.add(worker.getUUID());
                worker.announce(task.type == TribeTask.Type.FELL ? "kobold.dialogue.fell" : "kobold.dialogue.mine");
            }
        }
    }

    // ------------------------------------------------------------------ beds and chests

    public Collection<BlockPos> beds() {
        return List.copyOf(this.beds);
    }

    public Collection<BlockPos> chests() {
        return List.copyOf(this.chests);
    }

    /** The nearest marked bed nobody sleeps in. */
    public @Nullable BlockPos freeBed(ServerLevel level, KoboldEntity kobold) {
        Set<BlockPos> taken = new HashSet<>();
        for (KoboldEntity other : this.loaded(level)) {
            if (other != kobold && other.getBedFoot() != null) {
                taken.add(other.getBedFoot());
            }
        }
        return this.beds.stream()
                .filter(bed -> !taken.contains(bed) && level.isLoaded(bed) && level.getBlockState(bed).getBlock() instanceof BedBlock
                        && !level.getBlockState(bed).getValue(BedBlock.OCCUPIED))
                .min(Comparator.comparingDouble(bed -> bed.distToCenterSqr(kobold.position()))).orElse(null);
    }

    // ------------------------------------------------------------------ enemies

    /** SERVER: someone hurt a member. */
    public void attackedBy(ServerLevel level, LivingEntity attacker) {
        if (attacker instanceof Player player && (player.isCreative() || player.getUUID().equals(this.master))
                || attacker instanceof KoboldEntity kobold && kobold.getTribe() == this) {
            return;
        }
        this.enemies.add(attacker);
        this.tellMaster(level, Component.translatable("message.sexmod.tribe_attacked").withStyle(ChatFormatting.RED), true);
    }

    public Set<LivingEntity> enemies() {
        return Set.copyOf(this.enemies);
    }

    public @Nullable LivingEntity nearestEnemy(KoboldEntity kobold) {
        return this.enemies.stream().filter(LivingEntity::isAlive).min(Comparator.comparingDouble(kobold::distanceToSqr)).orElse(null);
    }

    private void updateEnemies(ServerLevel level, @Nullable KoboldEntity leader, List<KoboldEntity> loaded) {
        this.enemies.removeIf(enemy -> !enemy.isAlive() || enemy.isRemoved() || enemy.level() != level
                || enemy instanceof Player player && (player.isCreative() || player.isSpectator())
                || loaded.stream().allMatch(kobold -> kobold.distanceToSqr(enemy) > FIGHT_RANGE * FIGHT_RANGE));
        if (leader == null) {
            return;
        }
        // Rival tribes fight on sight, unless both follow somebody.
        for (KoboldEntity other : level.getEntitiesOfClass(KoboldEntity.class, leader.getBoundingBox().inflate(FIGHT_RANGE))) {
            Tribe rival = other.getTribe();
            if (rival != null && rival != this && (this.master == null || rival.master == null) && leader.getSensing().hasLineOfSight(other)) {
                this.enemies.add(other);
            }
        }
    }

    // ------------------------------------------------------------------ a wild tribe's day

    public boolean isResting() {
        return this.resting;
    }

    /** For tests, which cannot wait for the night. */
    public void setRestingOverride(@Nullable Boolean resting) {
        this.restingOverride = resting;
    }

    public @Nullable BlockPos camp() {
        return this.camp;
    }

    public @Nullable BlockPos destination() {
        return this.destination;
    }

    private void updateRest(ServerLevel level, @Nullable KoboldEntity leader) {
        boolean rest = this.restingOverride != null ? this.restingOverride : level.isDarkOutside();
        if (rest != this.resting) {
            this.resting = rest;
            this.destination = null;
            if (rest && leader != null) {
                leader.announce("kobold.dialogue.rest");
            }
        }
        if (!rest || this.master != null) {
            this.breakCamp(level);
        } else if (this.camp == null && leader != null && leader.onGround() && this.enemies.isEmpty()) {
            this.makeCamp(level, leader);
        }
    }

    /** 1.12.2 lit netherrack in the ground; a campfire leaves the ground alone. */
    private void makeCamp(ServerLevel level, KoboldEntity leader) {
        if (!EventHooks.canEntityGrief(level, leader)) {
            return;
        }
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos pos = leader.blockPosition().relative(side);
            if (level.isEmptyBlock(pos) && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
                level.setBlockAndUpdate(pos, Blocks.CAMPFIRE.defaultBlockState());
                this.camp = pos;
                return;
            }
        }
    }

    private void breakCamp(ServerLevel level) {
        if (this.camp != null && level.isLoaded(this.camp)) {
            if (level.getBlockState(this.camp).is(Blocks.CAMPFIRE)) {
                level.destroyBlock(this.camp, false);
            }
            this.camp = null;
        }
    }

    /** A wild tribe goes from place to place and fells trees there. */
    private void updateJourney(ServerLevel level, KoboldEntity leader) {
        if (this.destination == null) {
            if (this.tasks.isEmpty()) {
                this.destination = pickDestination(level, leader);
                if (this.destination != null) {
                    leader.announce("kobold.dialogue.leave");
                }
            }
        } else if (leader.blockPosition().distManhattan(this.destination) < 6) {
            this.destination = null;
            leader.announce("kobold.dialogue.work");
            if (EventHooks.canEntityGrief(level, leader)) {
                this.findTrees(level, leader.blockPosition());
            }
        }
    }

    public void giveUpDestination() {
        this.destination = null;
    }

    private static @Nullable BlockPos pickDestination(ServerLevel level, KoboldEntity leader) {
        for (int i = 0; i < 20; i++) {
            int x = leader.getBlockX() + (50 + leader.getRandom().nextInt(50)) * (leader.getRandom().nextBoolean() ? 1 : -1);
            int z = leader.getBlockZ() + (50 + leader.getRandom().nextInt(50)) * (leader.getRandom().nextBoolean() ? 1 : -1);
            BlockPos column = new BlockPos(x, leader.getBlockY(), z);
            if (level.isPositionEntityTicking(column)) {
                BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
                if (level.getFluidState(pos.below()).isEmpty()) {
                    return pos;
                }
            }
        }
        return null;
    }

    /** SERVER: one tree for each member, up to 30 blocks away. */
    void findTrees(ServerLevel level, BlockPos center) {
        for (BlockPos pos : BlockPos.withinManhattan(center, 24, 4, 24)) {
            if (this.tasks.size() >= Math.min(this.members.size(), MAX_TASKS)) {
                return;
            }
            if (level.isLoaded(pos) && TribeTask.isLog(level.getBlockState(pos)) && !TribeTask.isLog(level.getBlockState(pos.below()))
                    && level.getBlockState(pos.below()).is(net.minecraft.tags.BlockTags.DIRT) && this.tasks.stream().noneMatch(task -> task.contains(pos))) {
                this.tasks.add(TribeTask.fell(level, pos));
            }
        }
    }

    // ------------------------------------------------------------------ ticking

    void tick(ServerLevel level, Tribes tribes) {
        List<KoboldEntity> loaded = this.loaded(level);
        this.beds.removeIf(bed -> level.isLoaded(bed) && !(level.getBlockState(bed).getBlock() instanceof BedBlock));
        this.chests.removeIf(chest -> level.isLoaded(chest) && !(level.getBlockState(chest).getBlock() instanceof ChestBlock));
        if (loaded.isEmpty()) {
            return;
        }
        for (KoboldEntity kobold : loaded) {
            this.members.put(kobold.getUUID(), kobold.blockPosition());
        }
        if (this.leader == null || !this.members.containsKey(this.leader)) {
            this.leader = loaded.stream().max(Comparator.comparingInt(kobold -> kobold.getLook().size())).orElseThrow().getUUID();
        }
        KoboldEntity leader = this.leader(level);
        this.updateEnemies(level, leader, loaded);
        this.updateRest(level, leader);
        this.updateTasks(level, loaded);
        if (this.master == null && leader != null && !this.resting && this.enemies.isEmpty()) {
            this.updateJourney(level, leader);
        }
        this.syncMembers(level);
    }

    private void syncMembers(ServerLevel level) {
        for (KoboldEntity kobold : this.loaded(level)) {
            kobold.syncTribe(this);
        }
    }

    TribeInfoPayload info(ServerLevel level) {
        List<BlockPos> targets = new ArrayList<>();
        this.tasks.forEach(task -> targets.addAll(task.remaining(level)));
        return new TribeInfoPayload(this.color, this.following, limited(this.members.values()), limited(this.beds), limited(this.chests), limited(targets));
    }

    private static List<BlockPos> limited(Collection<BlockPos> blocks) {
        return blocks.stream().limit(TribeInfoPayload.MAX_BLOCKS).toList();
    }
}
