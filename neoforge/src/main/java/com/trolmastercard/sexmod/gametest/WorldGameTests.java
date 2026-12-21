package com.trolmastercard.sexmod.gametest;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.entity.BeeGirlEntity;
import com.trolmastercard.sexmod.entity.GalathEntity;
import com.trolmastercard.sexmod.entity.KoboldEntity;
import com.trolmastercard.sexmod.registry.ModEntities;
import com.trolmastercard.sexmod.tribe.Tribe;
import com.trolmastercard.sexmod.tribe.Tribes;
import com.trolmastercard.sexmod.world.GirlHousePiece;
import com.trolmastercard.sexmod.world.NaturalSpawns;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static com.trolmastercard.sexmod.gametest.ModGameTests.await;
import static com.trolmastercard.sexmod.gametest.ModGameTests.done;
import static com.trolmastercard.sexmod.gametest.ModGameTests.player;

/** Girl houses, natural spawns, and the monsters that go for owned kobolds. */
final class WorldGameTests {
    private static final Map<String, Vec3> HOUSES = Map.of("jenny", new Vec3(2.6, 1, 3.8), "ellie", new Vec3(17.45, 9, 10.08),
            "bia", new Vec3(3.5, 1, 11.5), "luna", new Vec3(1.33, 1, 6.09));

    private WorldGameTests() {
    }

    static void addAll() {
        HOUSES.keySet().stream().sorted().forEach(girl -> {
            String name = "house_of_" + girl + "_is_built";
            ModGameTests.test(name, 60, name, helper -> house(helper, girl));
        });
        ModGameTests.test("houses_find_their_places", 20, WorldGameTests::places);
        ModGameTests.test("girls_spawn_in_their_biomes", 20, WorldGameTests::biomes);
        ModGameTests.test("bee_keeps_her_distance", 40, "bee_spawns", WorldGameTests::beeDistance);
        ModGameTests.test("galath_replaces_a_nether_monster", 60, "galath_spawns", WorldGameTests::galath);
        ModGameTests.test("monsters_hunt_owned_kobolds", 400, "monsters_hunt_owned_kobolds", WorldGameTests::hunted);
    }

    private static <T> net.minecraft.core.Holder.Reference<T> get(ServerLevel level, ResourceKey<? extends net.minecraft.core.Registry<T>> registry, String id) {
        return level.registryAccess().lookupOrThrow(registry).getOrThrow(ResourceKey.create(registry, Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, id)));
    }

    // ------------------------------------------------------------------ houses

    /** Builds a house chunk by chunk, as world generation does, from a piece that was saved and loaded. */
    private static void house(GameTestHelper helper, String girl) {
        ServerLevel level = helper.getLevel();
        BlockPos corner = helper.absolutePos(new BlockPos(-12, 4, -12));
        EntityType<?> type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, girl));
        boolean onWater = girl.equals("luna");
        GirlHousePiece made = new GirlHousePiece(level.getStructureManager(), Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, girl), corner, type, HOUSES.get(girl), onWater);
        CompoundTag tag = made.createTag(StructurePieceSerializationContext.fromLevel(level));
        GirlHousePiece piece = new GirlHousePiece(level.getStructureManager(), tag);
        BoundingBox box = piece.getBoundingBox();
        for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
            for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
                ChunkPos chunk = new ChunkPos(x, z);
                level.getChunk(x, z);
                piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), RandomSource.create(1),
                        new BoundingBox(chunk.getMinBlockX(), level.getMinY(), chunk.getMinBlockZ(), chunk.getMaxBlockX(), level.getMaxY(), chunk.getMaxBlockZ()), chunk, corner);
            }
        }
        long beds = BlockPos.betweenClosedStream(box).filter(pos -> level.getBlockState(pos).getBlock() instanceof BedBlock).count();
        long earth = BlockPos.betweenClosedStream(box.minX(), corner.getY() - 1, box.minZ(), box.maxX(), corner.getY() - 1, box.maxZ())
                .filter(pos -> level.getBlockState(pos).is(Blocks.DIRT) || level.getBlockState(pos).is(Blocks.GRASS_BLOCK)).count();
        AABB area = AABB.of(box).inflate(2.0);
        await(helper, 40, "the girl", () -> level.getEntitiesOfClass(Mob.class, area).toString(), () -> level.getEntitiesOfClass(BaseGirlEntity.class, area).size() == 1, () -> {
            BaseGirlEntity owner = level.getEntitiesOfClass(BaseGirlEntity.class, area).getFirst();
            helper.assertTrue(owner.getType() == type, "it is " + girl);
            helper.assertTrue(level.noCollision(owner), girl + " does not stand in a wall, at " + owner.position().subtract(Vec3.atLowerCornerOf(corner)));
            helper.assertTrue(owner.getHome().filter(BlockPos.containing(owner.position())::equals).isPresent() || owner.getHome().isPresent() && owner.getHome().get().closerThan(corner, 32), "she lives there");
            helper.assertTrue(level.getEntitiesOfClass(Mob.class, area).size() == 1, "nobody else came with the template");
            helper.assertTrue(beds >= 2, "there is a bed, " + beds);
            helper.assertTrue(onWater ? earth == 0 : earth == (long) box.getXSpan() * box.getZSpan(), "the ground is filled up, " + earth);
            owner.discard();
            BlockPos.betweenClosedStream(box.minX(), helper.absolutePos(BlockPos.ZERO).getY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())
                    .forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16));
            level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, area).forEach(net.minecraft.world.entity.Entity::discard);
            helper.succeed();
        });
    }

    /** Chunks around 0, 0 that are searched for houses. */
    private static final int SCAN = 120;

    /** Asks the real overworld generator where the houses go. */
    private static void places(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var access = level.registryAccess();
        long seed = 4242L;
        MultiNoiseBiomeSource biomes = MultiNoiseBiomeSource.createFromPreset(
                access.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
        NoiseBasedChunkGenerator generator = new NoiseBasedChunkGenerator(biomes, access.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD));
        RandomState random = RandomState.create(access, NoiseGeneratorSettings.OVERWORLD, seed);
        Map<String, Long> found = new TreeMap<>();
        for (String girl : HOUSES.keySet()) {
            var set = get(level, Registries.STRUCTURE_SET, girl + "_houses").value();
            RandomSpreadStructurePlacement placement = (RandomSpreadStructurePlacement) set.placement();
            var structure = set.structures().getFirst().structure();
            List<ChunkPos> candidates = new ArrayList<>();
            for (int x = -SCAN; x < SCAN; x += placement.spacing()) {
                for (int z = -SCAN; z < SCAN; z += placement.spacing()) {
                    candidates.add(placement.getPotentialStructureChunk(seed, x, z));
                }
            }
            // side by side, as the game's own world generation workers do
            found.put(girl, candidates.parallelStream().filter(chunk -> structure.value().generate(structure, Level.OVERWORLD, access, generator, biomes, random,
                    level.getStructureManager(), seed, chunk, 0, level, structure.value().biomes()::contains).isValid()).count());
        }
        Fapcraft.LOGGER.info("[houses] within {} chunks: {}", SCAN, found);
        helper.assertTrue(!found.containsValue(0L), "every house finds a place: " + found);
        helper.succeed();
    }

    // ------------------------------------------------------------------ spawns

    private static boolean spawnsIn(GameTestHelper helper, ResourceKey<Biome> biome, EntityType<?> type) {
        return helper.getLevel().registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(biome).value().getMobSettings()
                .getMobs(MobCategory.CREATURE).unwrap().stream().anyMatch(entry -> entry.value().type() == type);
    }

    private static void biomes(GameTestHelper helper) {
        helper.assertTrue(spawnsIn(helper, Biomes.SWAMP, ModEntities.SLIME_GIRL.get()), "slime girls in swamps");
        helper.assertTrue(spawnsIn(helper, Biomes.FOREST, ModEntities.BEE.get()), "bees in forests");
        helper.assertFalse(spawnsIn(helper, Biomes.DESERT, ModEntities.BEE.get()) || spawnsIn(helper, Biomes.PLAINS, ModEntities.SLIME_GIRL.get()), "not elsewhere");
        helper.succeed();
    }

    private static void beeDistance(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        level.getEntities(ModEntities.BEE.get(), bee -> true).forEach(BeeGirlEntity::discard);
        helper.setBlock(new BlockPos(2, 0, 0), Blocks.GRASS_BLOCK.defaultBlockState());
        helper.setBlock(new BlockPos(3, 0, 0), Blocks.STONE.defaultBlockState());
        BlockPos grass = helper.absolutePos(new BlockPos(2, 1, 0));
        // the reason skips only the light check, which depends on the time of day here
        helper.assertTrue(NaturalSpawns.canSpawn(ModEntities.BEE.get(), level, EntitySpawnReason.TRIAL_SPAWNER, grass, level.getRandom()), "on grass");
        helper.assertFalse(NaturalSpawns.canSpawn(ModEntities.BEE.get(), level, EntitySpawnReason.TRIAL_SPAWNER, grass.east(), level.getRandom()), "not on stone");
        BeeGirlEntity bee = helper.spawn(ModEntities.BEE.get(), new BlockPos(2, 1, 4));
        helper.runAfterDelay(2, () -> {
            helper.assertFalse(NaturalSpawns.canSpawn(ModEntities.BEE.get(), level, EntitySpawnReason.TRIAL_SPAWNER, grass, level.getRandom()), "not next to another");
            helper.assertTrue(NaturalSpawns.canSpawn(ModEntities.SLIME_GIRL.get(), level, EntitySpawnReason.TRIAL_SPAWNER, grass, level.getRandom()), "a slime girl may");
            bee.discard();
            helper.succeed();
        });
    }

    private static boolean finalizeSkeleton(GameTestHelper helper, EntitySpawnReason reason) {
        ServerLevel level = helper.getLevel();
        Mob skeleton = EntityType.WITHER_SKELETON.create(level, reason);
        BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 2));
        skeleton.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        EventHooks.finalizeMobSpawn(skeleton, level, level.getCurrentDifficultyAt(pos), reason, null);
        return skeleton.isSpawnCancelled();
    }

    private static void galath(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        level.getEntities(ModEntities.GALATH.get(), galath -> true).forEach(GalathEntity::discard);
        BlockPos pos = helper.absolutePos(new BlockPos(2, 1, 2));
        NaturalSpawns.forgetGalath(level, pos);
        helper.setBlock(new BlockPos(2, 0, 2), Blocks.STONE.defaultBlockState());
        helper.setBlock(new BlockPos(2, 9, 2), Blocks.STONE.defaultBlockState());
        helper.assertFalse(finalizeSkeleton(helper, EntitySpawnReason.NATURAL), "she needs room above");
        helper.setBlock(new BlockPos(2, 9, 2), Blocks.AIR.defaultBlockState());
        helper.assertFalse(finalizeSkeleton(helper, EntitySpawnReason.SPAWNER), "spawners stay as they are");
        helper.assertTrue(finalizeSkeleton(helper, EntitySpawnReason.NATURAL), "she takes a skeleton's place");
        await(helper, 20, "her", () -> "none", () -> level.getEntities(ModEntities.GALATH.get(), galath -> true).size() == 1, () -> {
            helper.assertFalse(finalizeSkeleton(helper, EntitySpawnReason.NATURAL), "only one of her");
            level.getEntities(ModEntities.GALATH.get(), galath -> true).forEach(GalathEntity::discard);
            helper.runAfterDelay(2, () -> {
                helper.assertFalse(finalizeSkeleton(helper, EntitySpawnReason.NATURAL), "not here again");
                NaturalSpawns.forgetGalath(level, pos);
                helper.succeed();
            });
        });
    }

    private static void hunted(GameTestHelper helper) {
        for (int x = -10; x <= 10; x++) {
            for (int z = -10; z <= 10; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE.defaultBlockState());
            }
        }
        ServerPlayer player = player(helper, 1.0); // creative, so no target themselves
        List<KoboldEntity> kobolds = Tribes.spawn(helper.getLevel(), helper.absoluteVec(new Vec3(0.5, 1, 0.5)), EntitySpawnReason.COMMAND);
        while (kobolds.size() > 1) {
            kobolds.removeLast().discard();
        }
        Mob husk = helper.spawn(EntityType.HUSK, new BlockPos(6, 1, 0));
        KoboldEntity kobold = kobolds.getFirst();
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(husk.getTarget() == null, "wild kobolds are left alone, not " + husk.getTarget());
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(com.trolmastercard.sexmod.registry.ModItems.DRAGON_STAFF.get()));
            // both have wandered for 100 ticks, maybe off the floor or behind the runner's barrier
            Vec3 prey = helper.absoluteVec(new Vec3(3.5, 1, 4.5)), hunter = helper.absoluteVec(new Vec3(7.5, 1, 4.5));
            kobold.snapTo(prey.x, prey.y, prey.z);
            husk.snapTo(hunter.x, hunter.y, hunter.z);
            player.setPos(prey);
            helper.assertTrue(Tribe.claim(player, kobold, "Prey"), "she can be claimed");
            await(helper, 250, "the husk to notice her", () -> "target " + husk.getTarget(), () -> husk.getTarget() == kobold, () -> {
                husk.discard();
                kobold.discard();
                done(helper, player);
            });
        });
    }
}
