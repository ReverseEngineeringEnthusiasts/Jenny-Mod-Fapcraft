package com.trolmastercard.sexmod.world;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.entity.GalathEntity;
import com.trolmastercard.sexmod.entity.KoboldEntity;
import com.trolmastercard.sexmod.registry.ModEntities;
import com.trolmastercard.sexmod.tribe.Tribe;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.skeleton.WitherSkeleton;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.zombie.ZombifiedPiglin;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Who appears in the world by themselves: the slime girl in swamps and the bee in forests (where and
 * how often: {@code data/sexmod/neoforge/biome_modifier}), Galath in place of a wither skeleton or
 * blaze, and the monsters that go for owned kobolds.
 */
public final class NaturalSpawns {
    /** Girls never despawn and do not count for the mob cap, so they keep their distance instead. */
    public static final double SAME_GIRL_DISTANCE = 96.0;
    /** 1.12.2: one Galath within this distance, ever. */
    public static final double GALATH_DISTANCE = 1000.0;
    /** 1.12.2: air she needs above her, and how far below there must be no lava. */
    public static final int GALATH_AIR = 15, GALATH_DRY = 5;

    private NaturalSpawns() {
    }

    public static void registerPlacements(RegisterSpawnPlacementsEvent event) {
        event.register(ModEntities.SLIME_GIRL.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                NaturalSpawns::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        event.register(ModEntities.BEE.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                NaturalSpawns::canSpawn, RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }

    /** By day on grass, like animals, and only one of her kind around. */
    public static boolean canSpawn(EntityType<? extends Mob> type, ServerLevelAccessor level, EntitySpawnReason reason, BlockPos pos, RandomSource random) {
        return level.getBlockState(pos.below()).is(BlockTags.ANIMALS_SPAWNABLE_ON)
                && (EntitySpawnReason.ignoresLightRequirements(reason) || level.getRawBrightness(pos, 0) > 8)
                && level.getEntitiesOfClass(Mob.class, new AABB(pos).inflate(SAME_GIRL_DISTANCE), mob -> mob.getType() == type).isEmpty();
    }

    // ------------------------------------------------------------------ Galath

    /** 1.12.2 {@code GalathLifecycleEvents.canSpawn}. */
    public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        if (event.getSpawnType() == EntitySpawnReason.NATURAL && !event.isSpawnCancelled()
                && (event.getEntity() instanceof WitherSkeleton || event.getEntity() instanceof Blaze)
                && event.getLevel() instanceof ServerLevel level
                && spawnGalath(level, event.getEntity().blockPosition())) {
            event.setSpawnCancelled(true);
        }
    }

    /** @return whether a wild Galath now is at {@code pos}. */
    public static boolean spawnGalath(ServerLevel level, BlockPos pos) {
        Sightings sightings = level.getDataStorage().computeIfAbsent(Sightings.TYPE);
        if (sightings.isNear(pos) || !hasRoom(level, pos)
                || !level.getEntities(ModEntities.GALATH.get(), galath -> galath.distanceToSqr(Vec3.atCenterOf(pos)) < GALATH_DISTANCE * GALATH_DISTANCE).isEmpty()) {
            return false;
        }
        GalathEntity galath = ModEntities.GALATH.get().create(level, EntitySpawnReason.NATURAL);
        if (galath == null) {
            return false;
        }
        galath.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.getRandom().nextFloat() * 360.0F, 0.0F);
        galath.setYHeadRot(galath.getYRot());
        galath.setYBodyRot(galath.getYRot());
        if (!level.addFreshEntity(galath)) {
            return false;
        }
        sightings.add(pos);
        return true;
    }

    /** Lets one appear near {@code pos} again. */
    public static void forgetGalath(ServerLevel level, BlockPos pos) {
        Sightings sightings = level.getDataStorage().computeIfAbsent(Sightings.TYPE);
        if (sightings.positions.removeIf(other -> other.closerThan(pos, GALATH_DISTANCE))) {
            sightings.setDirty();
        }
    }

    private static boolean hasRoom(ServerLevel level, BlockPos pos) {
        for (int y = 0; y < GALATH_AIR; y++) {
            if (!level.isEmptyBlock(pos.above(y))) {
                return false;
            }
        }
        for (int y = 1; y <= GALATH_DRY; y++) {
            if (!level.getFluidState(pos.below(y)).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** Where wild Galaths appeared in this dimension. */
    public static final class Sightings extends SavedData {
        static final SavedDataType<Sightings> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "galath_sightings"),
                () -> new Sightings(List.of()), BlockPos.CODEC.listOf().xmap(Sightings::new, s -> s.positions));
        private final List<BlockPos> positions;

        private Sightings(List<BlockPos> positions) {
            this.positions = new ArrayList<>(positions);
        }

        boolean isNear(BlockPos pos) {
            return this.positions.stream().anyMatch(other -> other.closerThan(pos, GALATH_DISTANCE));
        }

        void add(BlockPos pos) {
            this.positions.add(pos.immutable());
            this.setDirty();
        }
    }

    // ------------------------------------------------------------------ monsters and kobolds

    /** 1.12.2 gave zombies, skeletons and spiders a goal to attack kobolds that have a master. */
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide()
                && ((event.getEntity() instanceof Zombie && !(event.getEntity() instanceof ZombifiedPiglin)) || event.getEntity() instanceof AbstractSkeleton || event.getEntity() instanceof Spider)) {
            Monster monster = (Monster) event.getEntity();
            monster.targetSelector.addGoal(3, new HuntsOwnedKobolds(monster));
        }
    }

    public static final class HuntsOwnedKobolds extends NearestAttackableTargetGoal<KoboldEntity> {
        HuntsOwnedKobolds(Monster monster) {
            super(monster, KoboldEntity.class, 10, true, false, (target, level) -> {
                Tribe tribe = target instanceof KoboldEntity kobold ? kobold.getTribe() : null;
                return tribe != null && tribe.master() != null;
            });
        }

        /** Spiders are calm in the light, as with players. */
        @Override
        public boolean canUse() {
            return !(this.mob instanceof Spider && this.mob.getLightLevelDependentMagicValue() >= 0.5F) && super.canUse();
        }
    }
}
