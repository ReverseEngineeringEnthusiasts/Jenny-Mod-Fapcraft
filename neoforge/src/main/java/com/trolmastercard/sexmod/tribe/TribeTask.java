package com.trolmastercard.sexmod.tribe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trolmastercard.sexmod.entity.KoboldEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.EventHooks;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * One job of a tribe: felling a tree (one worker) or digging a corridor (three). What is left to do is
 * read from the world each time, so nothing has to be kept in step with it.
 */
public final class TribeTask {
    public enum Type implements StringRepresentable {
        FELL("fell", 1), MINE("mine", 3);

        static final Codec<Type> CODEC = StringRepresentable.fromEnum(Type::values);
        private final String name;
        final int workers;

        Type(String name, int workers) {
            this.name = name;
            this.workers = workers;
        }

        @Override
        public String getSerializedName() {
            return this.name;
        }
    }

    static final Codec<TribeTask> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Type.CODEC.fieldOf("type").forGetter(task -> task.type),
            BlockPos.CODEC.fieldOf("start").forGetter(task -> task.start),
            Direction.CODEC.optionalFieldOf("facing", Direction.NORTH).forGetter(task -> task.facing),
            BlockPos.CODEC.listOf().optionalFieldOf("logs", List.of()).forGetter(task -> task.logs)
    ).apply(instance, TribeTask::new));

    /** 1.12.2's corridor: 30 long, 3 wide, 3 high. */
    public static final int LENGTH = 30;
    private static final int MAX_LOGS = 256;

    public final Type type;
    /** The middle block of the corridor's first row, or the foot of the trunk. */
    public final BlockPos start;
    public final Direction facing;
    private final List<BlockPos> logs;
    /** Blocks the workers may not or cannot break; the corridor goes around them. */
    private final Set<BlockPos> skipped = new HashSet<>();
    private final Set<UUID> workers = new LinkedHashSet<>();
    private @Nullable Block sapling;

    private TribeTask(Type type, BlockPos start, Direction facing, List<BlockPos> logs) {
        this.type = type;
        this.start = start;
        this.facing = facing.getAxis().isHorizontal() ? facing : Direction.NORTH;
        this.logs = List.copyOf(logs);
    }

    public static TribeTask mine(BlockPos start, Direction facing) {
        return new TribeTask(Type.MINE, start.immutable(), facing, List.of());
    }

    /** The tree {@code log} belongs to: all logs touching each other, the way 1.12.2 followed them. */
    public static TribeTask fell(ServerLevel level, BlockPos log) {
        Set<BlockPos> logs = new LinkedHashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(List.of(log.immutable()));
        BlockPos foot = log.immutable();
        while (!queue.isEmpty() && logs.size() < MAX_LOGS) {
            BlockPos pos = queue.poll();
            if (!logs.add(pos)) {
                continue;
            }
            if (pos.getY() < foot.getY()) {
                foot = pos;
            }
            for (BlockPos next : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
                if (!logs.contains(next) && level.isLoaded(next) && isLog(level.getBlockState(next))) {
                    queue.add(next.immutable());
                }
            }
        }
        return new TribeTask(Type.FELL, foot, Direction.NORTH, List.copyOf(logs));
    }

    public static boolean isLog(BlockState state) {
        return state.is(BlockTags.LOGS);
    }

    /** 1.12.2: clay, rock, sand and ground. */
    public static boolean isDiggable(BlockState state) {
        return state.is(BlockTags.MINEABLE_WITH_PICKAXE) || state.is(BlockTags.MINEABLE_WITH_SHOVEL);
    }

    // ------------------------------------------------------------------ workers

    boolean isFull() {
        return this.workers.size() >= this.type.workers;
    }

    void add(UUID kobold) {
        this.workers.add(kobold);
    }

    void release(UUID kobold) {
        this.workers.remove(kobold);
    }

    void releaseAll() {
        this.workers.clear();
    }

    public boolean hasWorker(UUID kobold) {
        return this.workers.contains(kobold);
    }

    // ------------------------------------------------------------------ what is left

    private BlockPos cell(int row, int lane, int height) {
        return this.start.relative(this.facing, row).relative(this.facing.getClockWise(), lane).above(height);
    }

    /** Every block the job may break, for checks before it starts. */
    List<BlockPos> area() {
        if (this.type == Type.FELL) {
            return this.logs;
        }
        List<BlockPos> cells = new ArrayList<>();
        for (int row = 0; row < LENGTH; row++) {
            cells.addAll(this.row(row));
        }
        return cells;
    }

    private List<BlockPos> row(int row) {
        List<BlockPos> cells = new ArrayList<>(9);
        for (int height = 0; height < 3; height++) {
            for (int lane = -1; lane <= 1; lane++) {
                cells.add(this.cell(row, lane, height));
            }
        }
        return cells;
    }

    boolean contains(BlockPos pos) {
        return this.area().contains(pos);
    }

    private boolean needs(ServerLevel level, BlockPos pos) {
        if (this.skipped.contains(pos) || !level.isLoaded(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        return this.type == Type.FELL ? isLog(state) : !state.isAir() && !(state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock);
    }

    /** Blocks still to break; also what the staff marks for the master. */
    public List<BlockPos> remaining(ServerLevel level) {
        return this.area().stream().filter(pos -> this.needs(level, pos)).toList();
    }

    /** Whether the area is loaded, i.e. whether {@link #remaining} can be trusted. */
    boolean isLoaded(ServerLevel level) {
        return level.isLoaded(this.start) && (this.type == Type.FELL || level.isLoaded(this.cell(LENGTH - 1, 0, 0)));
    }

    /** The next block for this worker: in the first row with work left, workers keep to their own lane. */
    public @Nullable BlockPos next(ServerLevel level, KoboldEntity worker) {
        if (this.type == Type.FELL) {
            BlockPos trunk = null;
            for (BlockPos log : this.logs) {
                if (this.needs(level, log)) {
                    if (log.getX() != this.start.getX() || log.getZ() != this.start.getZ()) {
                        return log; // branches first, the trunk comes down last
                    }
                    trunk = trunk == null || log.getY() < trunk.getY() ? log : trunk;
                }
            }
            return trunk;
        }
        int lane = List.copyOf(this.workers).indexOf(worker.getUUID()) - 1;
        for (int row = 0; row < LENGTH; row++) {
            this.secure(level, row);
            BlockPos other = null;
            for (int height = 2; height >= 0; height--) {
                for (int side = -1; side <= 1; side++) {
                    BlockPos pos = this.cell(row, side, height);
                    if (this.needs(level, pos)) {
                        if (side == lane) {
                            return pos;
                        }
                        other = pos;
                    }
                }
            }
            if (other != null) {
                return other;
            }
        }
        return null;
    }

    /** 1.12.2: cobblestone plugs liquids around the row and holes in its floor. */
    private void secure(ServerLevel level, int row) {
        for (int height = -1; height <= 3; height++) {
            for (int lane = -2; lane <= 2; lane++) {
                BlockPos pos = this.cell(row, lane, height);
                if (!level.isLoaded(pos)) {
                    return;
                }
                BlockState state = level.getBlockState(pos);
                boolean hole = height == -1 && Math.abs(lane) <= 1 && state.canBeReplaced();
                if (hole || state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) {
                    level.setBlockAndUpdate(pos, Blocks.COBBLESTONE.defaultBlockState());
                }
            }
        }
    }

    /** Where to stand to break {@code target}; empty if a tree cannot be reached. */
    public Optional<BlockPos> standFor(ServerLevel level, KoboldEntity worker, BlockPos target) {
        if (this.type == Type.MINE) {
            BlockPos flat = target.relative(this.facing.getOpposite());
            return Optional.of(new BlockPos(flat.getX(), this.start.getY(), flat.getZ()));
        }
        return Direction.Plane.HORIZONTAL.stream().map(this.start::relative)
                .filter(pos -> level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                        && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty())
                .min(java.util.Comparator.comparingDouble(pos -> pos.distToCenterSqr(worker.position())));
    }

    // ------------------------------------------------------------------ the work

    /** The worker's tool hits {@code target}. */
    public void strike(ServerLevel level, KoboldEntity worker, BlockPos target) {
        if (!this.needs(level, target)) {
            return;
        }
        BlockState state = level.getBlockState(target);
        if (state.hasBlockEntity() || state.getDestroySpeed(level, target) < 0.0F || !EventHooks.canEntityGrief(level, worker)
                || !net.neoforged.neoforge.common.CommonHooks.canEntityDestroy(level, target, worker)) {
            this.skipped.add(target);
            return;
        }
        ItemStack tool = new ItemStack(this.type == Type.FELL ? Items.IRON_AXE : Items.IRON_PICKAXE);
        if (!state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state)) {
            Block.getDrops(state, level, target, null, worker, tool).forEach(worker::store);
        }
        level.destroyBlock(target, false, worker);
        if (this.type == Type.FELL) {
            this.sapling = this.sapling == null ? saplingFor(state) : this.sapling;
            if (target.equals(this.start)) {
                this.dropTrunk(level);
            }
        }
    }

    /** With its foot gone the trunk drops by one block. */
    private void dropTrunk(ServerLevel level) {
        for (BlockPos pos = this.start.above(); this.logs.contains(pos) && isLog(level.getBlockState(pos)); pos = pos.above()) {
            FallingBlockEntity.fall(level, pos, level.getBlockState(pos));
        }
    }

    /** The tree is down: put a sapling where it stood. */
    void finish(ServerLevel level) {
        if (this.sapling != null && level.isEmptyBlock(this.start)) {
            BlockState state = this.sapling.defaultBlockState();
            if (state.canSurvive(level, this.start)) {
                level.setBlockAndUpdate(this.start, state);
            }
        }
    }

    /** {@code oak_log} grows from {@code oak_sapling}, and so on. */
    private static @Nullable Block saplingFor(BlockState log) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(log.getBlock());
        String wood = id.getPath().replace("stripped_", "").replaceAll("_(log|wood|stem|hyphae)$", "");
        for (String suffix : new String[] {"_sapling", "_propagule", "_fungus"}) {
            Optional<Block> block = BuiltInRegistries.BLOCK.getOptional(id.withPath(wood + suffix));
            if (block.isPresent()) {
                return block.get();
            }
        }
        return null;
    }
}
