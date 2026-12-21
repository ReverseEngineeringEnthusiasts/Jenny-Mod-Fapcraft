package com.trolmastercard.sexmod.gametest;

import com.trolmastercard.sexmod.entity.Action;
import com.trolmastercard.sexmod.entity.GirlOption;
import com.trolmastercard.sexmod.entity.KoboldEntity;
import com.trolmastercard.sexmod.entity.KoboldLook;
import com.trolmastercard.sexmod.registry.ModEntities;
import com.trolmastercard.sexmod.registry.ModFeatures;
import com.trolmastercard.sexmod.registry.ModItems;
import com.trolmastercard.sexmod.tribe.Tribe;
import com.trolmastercard.sexmod.tribe.Tribes;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static com.trolmastercard.sexmod.gametest.ModGameTests.await;
import static com.trolmastercard.sexmod.gametest.ModGameTests.done;
import static com.trolmastercard.sexmod.gametest.ModGameTests.player;

/** Tribes: claiming, the staff's commands, work, fights, sleep. Rival tribes fight, so every test has a batch of its own. */
final class KoboldGameTests {
    private KoboldGameTests() {
    }

    private static void test(String name, int ticks, Consumer<GameTestHelper> body) {
        ModGameTests.test(name, ticks, name, body);
    }

    static void addAll() {
        test("kobold_tribe_is_claimed", 60, KoboldGameTests::claimed);
        test("kobold_claim_is_checked", 60, KoboldGameTests::claimChecked);
        test("kobold_staff_marks_and_orders", 60, KoboldGameTests::orders);
        test("kobold_staff_needs_a_tribe", 40, KoboldGameTests::strangers);
        test("kobold_tribe_fells_a_tree", 1600, KoboldGameTests::fells);
        test("kobold_tribe_digs_and_stores", 2400, KoboldGameTests::digs);
        test("kobold_tribe_follows", 400, KoboldGameTests::follows);
        test("kobold_tribe_defends_itself", 600, KoboldGameTests::defends);
        test("kobold_rival_tribes_fight", 260, KoboldGameTests::rivals);
        test("kobold_sleeps_in_a_bed", 400, KoboldGameTests::sleeps);
        test("kobold_wild_tribe_camps", 400, KoboldGameTests::camps);
        test("kobold_dies_and_drops_her_bag", 60, KoboldGameTests::dies);
        test("kobold_offers_no_scenes", 40, KoboldGameTests::noScenes);
        test("kobold_is_saved", 40, KoboldGameTests::saved);
        test("kobold_tribe_generates", 40, KoboldGameTests::generates);
    }

    // ------------------------------------------------------------------ helpers

    private static void floor(GameTestHelper helper) {
        for (int x = -10; x <= 10; x++) {
            for (int z = -10; z <= 10; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE.defaultBlockState());
            }
        }
    }

    private static List<KoboldEntity> wild(GameTestHelper helper, double x, double z) {
        return Tribes.spawn(helper.getLevel(), helper.absoluteVec(new Vec3(x, 1, z)), EntitySpawnReason.COMMAND);
    }

    private static ServerPlayer staffHolder(GameTestHelper helper, double x) {
        ServerPlayer player = player(helper, x);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.DRAGON_STAFF.get()));
        return player;
    }

    /** Runs {@code then} with a tribe of {@code size} that {@code player} leads and that stays where it is. */
    private static void owned(GameTestHelper helper, ServerPlayer player, int size, Consumer<List<KoboldEntity>> then) {
        List<KoboldEntity> kobolds = new java.util.ArrayList<>(wild(helper, 0.5, 0.5));
        helper.runAfterDelay(3, () -> {
            while (kobolds.size() > size) {
                kobolds.removeLast().discard();
            }
            helper.assertTrue(Tribe.claim(player, kobolds.getFirst(), "Testers"), "she can be claimed");
            Tribe tribe = kobolds.getFirst().getTribe();
            tribe.setRestingOverride(false);
            tribe.setFollowing(helper.getLevel(), false);
            then.accept(kobolds);
        });
    }

    private static void bed(GameTestHelper helper, int x, int z) {
        BlockState foot = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
        BlockPos at = helper.absolutePos(new BlockPos(x, 1, z));
        helper.getLevel().setBlock(at, foot, 2 | 16);
        helper.getLevel().setBlock(at.south(), foot.setValue(BedBlock.PART, BedPart.HEAD), 2 | 16);
    }

    private static void lookAt(GameTestHelper helper, ServerPlayer player, Vec3 from, Vec3 at) {
        Vec3 spot = helper.absoluteVec(from);
        player.setPos(spot);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, helper.absoluteVec(at));
    }

    private static Supplier<String> state(GameTestHelper helper, List<KoboldEntity> kobolds) {
        return () -> {
            StringBuilder text = new StringBuilder();
            for (KoboldEntity kobold : kobolds) {
                Tribe tribe = kobold.getTribe();
                text.append(kobold.getCurrentAction()).append(" at ").append(helper.relativeVec(kobold.position())).append(" health ").append(kobold.getHealth())
                        .append(tribe == null ? " no tribe" : " task " + (tribe.taskOf(kobold) != null) + " enemies " + tribe.enemies().size()
                                + " tasks " + tribe.tasks().stream().map(task -> task.type + " left " + task.remaining(helper.getLevel()).size()).toList())
                        .append(" bed ").append(kobold.getBedFoot()).append("; ");
            }
            return text.toString();
        };
    }

    private static void clear(GameTestHelper helper, List<KoboldEntity> kobolds, ServerPlayer... players) {
        kobolds.forEach(KoboldEntity::discard);
        done(helper, players);
    }

    // ------------------------------------------------------------------ claiming

    private static void claimed(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = staffHolder(helper, 2.0);
        List<KoboldEntity> kobolds = wild(helper, 0.5, 0.5);
        helper.assertTrue(kobolds.size() == 4, "a tribe has four kobolds");
        helper.runAfterDelay(15, () -> {
            Tribe tribe = kobolds.getFirst().getTribe();
            helper.assertTrue(kobolds.stream().allMatch(k -> k.getTribe() == tribe) && tribe.size() == 4, "all in one tribe");
            helper.assertTrue(kobolds.stream().filter(KoboldEntity::isLeader).toList().equals(List.of(kobolds.getFirst())), "with one leader");
            helper.assertTrue(kobolds.stream().map(k -> k.getLook().body()).distinct().count() == 1, "of one colour");
            helper.assertTrue(Tribe.claim(player, kobolds.get(2), "  Snek  "), "any member will do");
            helper.assertTrue(tribe.name().equals("Snek") && player.getUUID().equals(tribe.master()), "named and owned");
            helper.assertTrue(kobolds.stream().allMatch(k -> player.getUUID().equals(k.getMaster())), "everyone has the master");
            clear(helper, kobolds, player);
        });
    }

    private static void claimChecked(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper, 2.0);
        ServerPlayer other = staffHolder(helper, -2.0);
        ServerPlayer far = staffHolder(helper, 9.0);
        List<KoboldEntity> kobolds = wild(helper, 0.5, 0.5);
        List<KoboldEntity> second = wild(helper, -3.5, 0.5);
        helper.runAfterDelay(3, () -> {
            KoboldEntity kobold = kobolds.getFirst();
            helper.assertFalse(Tribe.claim(player, kobold, "Mine"), "a staff is needed");
            helper.assertFalse(Tribe.claim(far, kobold, "Mine"), "9 blocks are too far");
            helper.assertFalse(Tribe.claim(other, kobold, "   "), "a name is needed");
            helper.assertFalse(Tribe.claim(other, kobold, "a name far too long"), "of at most 15 letters");
            helper.assertTrue(kobold.getTribe().master() == null, "still wild");
            helper.assertTrue(Tribe.claim(other, kobold, "Mine"), "now it works");
            helper.assertFalse(Tribe.claim(other, second.getFirst(), "More"), "one tribe for each player");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.DRAGON_STAFF.get()));
            helper.assertFalse(Tribe.claim(player, kobold, "Mine"), "a claimed tribe is taken");
            second.forEach(KoboldEntity::discard);
            clear(helper, kobolds, player, other, far);
        });
    }

    // ------------------------------------------------------------------ the staff

    private static void orders(GameTestHelper helper) {
        floor(helper);
        bed(helper, 5, 0);
        helper.setBlock(new BlockPos(5, 1, 4), Blocks.CHEST.defaultBlockState());
        helper.setBlock(new BlockPos(-5, 1, 3), Blocks.STONE.defaultBlockState());
        helper.setBlock(new BlockPos(-5, 1, 6), Blocks.BEDROCK.defaultBlockState());
        ServerPlayer player = staffHolder(helper, 2.0);
        owned(helper, player, 1, kobolds -> {
            Tribe tribe = kobolds.getFirst().getTribe();
            Tribe.command(player, Tribe.Command.FOLLOW);
            helper.assertTrue(tribe.isFollowing(), "follow");
            Tribe.command(player, Tribe.Command.FOLLOW);
            helper.assertFalse(tribe.isFollowing(), "stay");

            Vec3 stone = new Vec3(-4.5, 1.5, 3.0);
            lookAt(helper, player, new Vec3(-4.5, 1, 1.0), stone);
            Tribe.command(player, Tribe.Command.WORK);
            helper.assertTrue(tribe.tasks().isEmpty(), "no work without a bed for everyone");

            lookAt(helper, player, new Vec3(3.5, 1, 1.5), new Vec3(5.5, 1.3, 1.5));
            Tribe.command(player, Tribe.Command.WORK);
            Tribe.command(player, Tribe.Command.MARK);
            helper.assertTrue(tribe.beds().equals(List.of(helper.absolutePos(new BlockPos(5, 1, 0)))), "the bed counts once, by its foot: " + tribe.beds());
            lookAt(helper, player, new Vec3(3.5, 1, 4.5), new Vec3(5.5, 1.3, 4.5));
            Tribe.command(player, Tribe.Command.MARK);
            helper.assertTrue(tribe.chests().size() == 1, "the chest is marked");
            Tribe.command(player, Tribe.Command.MARK);
            helper.assertTrue(tribe.chests().isEmpty(), "and unmarked");

            lookAt(helper, player, new Vec3(-4.5, 1, 1.0), stone);
            Tribe.command(player, Tribe.Command.WORK);
            helper.assertTrue(tribe.tasks().isEmpty(), "bedrock in the way");
            helper.setBlock(new BlockPos(-5, 1, 6), Blocks.STONE.defaultBlockState());
            Tribe.command(player, Tribe.Command.WORK);
            helper.assertTrue(tribe.tasks().size() == 1 && tribe.tasks().getFirst().remaining(helper.getLevel()).size() == 2, "a tunnel");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            Tribe.command(player, Tribe.Command.WORK);
            helper.assertTrue(tribe.tasks().size() == 1, "orders need the staff in hand");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.DRAGON_STAFF.get()));
            Tribe.command(player, Tribe.Command.WORK);
            helper.assertTrue(tribe.tasks().isEmpty(), "asked again it is called off");
            clear(helper, kobolds, player);
        });
    }

    private static void strangers(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = staffHolder(helper, 2.0);
        ServerPlayer stranger = staffHolder(helper, -2.0);
        owned(helper, player, 4, kobolds -> {
            Tribe tribe = kobolds.getFirst().getTribe();
            Tribe.command(stranger, Tribe.Command.FOLLOW);
            kobolds.getFirst().handleActionRequest(stranger, KoboldEntity.FOLLOW_ME);
            kobolds.getFirst().handleActionRequest(stranger, KoboldEntity.BAG);
            helper.assertFalse(tribe.isFollowing(), "a stranger gives no orders");
            helper.assertTrue(stranger.containerMenu == stranger.inventoryMenu, "and sees no bag");
            kobolds.getFirst().handleActionRequest(player, KoboldEntity.FOLLOW_ME);
            helper.assertTrue(tribe.isFollowing(), "the master does");
            helper.assertTrue(Tribe.Command.byId("attack") == null, "unknown orders do not exist");
            clear(helper, kobolds, player, stranger);
        });
    }

    // ------------------------------------------------------------------ work

    private static void fells(GameTestHelper helper) {
        floor(helper);
        helper.setBlock(new BlockPos(5, 0, 5), Blocks.DIRT.defaultBlockState());
        for (int y = 1; y <= 4; y++) {
            helper.setBlock(new BlockPos(5, y, 5), Blocks.OAK_LOG.defaultBlockState());
        }
        helper.setBlock(new BlockPos(6, 4, 5), Blocks.OAK_LOG.defaultBlockState());
        bed(helper, -5, 0);
        ServerPlayer player = staffHolder(helper, 2.0);
        owned(helper, player, 1, kobolds -> {
            Tribe tribe = kobolds.getFirst().getTribe();
            lookAt(helper, player, new Vec3(-3.5, 1, 0.5), new Vec3(-4.5, 1.3, 0.5));
            Tribe.command(player, Tribe.Command.MARK);
            lookAt(helper, player, new Vec3(5.5, 1, 2.5), new Vec3(5.5, 2.5, 5.0));
            Tribe.command(player, Tribe.Command.WORK);
            helper.assertTrue(tribe.tasks().size() == 1 && tribe.tasks().getFirst().remaining(helper.getLevel()).size() == 5, "the whole tree: " + state(helper, kobolds).get());
            await(helper, 1500, "the tree to come down", state(helper, kobolds), () -> tribe.tasks().isEmpty(), () -> {
                helper.assertTrue(kobolds.getFirst().getBag().countItem(Items.OAK_LOG) == 5, "she keeps the logs: " + kobolds.getFirst().getBag().getItems());
                helper.assertBlockPresent(Blocks.OAK_SAPLING, new BlockPos(5, 1, 5));
                clear(helper, kobolds, player);
            });
        });
    }

    private static void digs(GameTestHelper helper) {
        floor(helper);
        for (int x = -1; x <= 1; x++) {
            for (int y = 1; y <= 3; y++) {
                for (int z = 6; z <= 7; z++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.STONE.defaultBlockState());
                }
            }
        }
        helper.setBlock(new BlockPos(0, 0, 7), Blocks.AIR.defaultBlockState());
        for (int i = 0; i < 3; i++) {
            bed(helper, -8 + i * 2, -4);
        }
        helper.setBlock(new BlockPos(5, 1, 0), Blocks.CHEST.defaultBlockState());
        ServerPlayer player = staffHolder(helper, 2.0);
        owned(helper, player, 3, kobolds -> {
            Tribe tribe = kobolds.getFirst().getTribe();
            for (int i = 0; i < 3; i++) {
                lookAt(helper, player, new Vec3(-7.5 + i * 2, 1, -6.0), new Vec3(-7.5 + i * 2, 1.3, -3.5));
                Tribe.command(player, Tribe.Command.MARK);
            }
            lookAt(helper, player, new Vec3(3.5, 1, 0.5), new Vec3(5.5, 1.3, 0.5));
            Tribe.command(player, Tribe.Command.MARK);
            lookAt(helper, player, new Vec3(0.5, 1, 3.5), new Vec3(0.5, 2.5, 6.0));
            Tribe.command(player, Tribe.Command.WORK);
            helper.assertTrue(tribe.tasks().size() == 1 && tribe.tasks().getFirst().remaining(helper.getLevel()).size() == 18, "18 blocks: " + state(helper, kobolds).get());
            await(helper, 1400, "the tunnel", state(helper, kobolds), () -> tribe.tasks().isEmpty(), () -> {
                helper.assertBlockPresent(Blocks.COBBLESTONE, new BlockPos(0, 0, 7));
                ChestBlockEntity chest = helper.getBlockEntity(new BlockPos(5, 1, 0), ChestBlockEntity.class);
                await(helper, 800, "the chest to fill", () -> state(helper, kobolds).get() + chest.countItem(Items.COBBLESTONE),
                        () -> chest.countItem(Items.COBBLESTONE) == 18, () -> clear(helper, kobolds, player));
            });
        });
    }

    private static void follows(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = staffHolder(helper, 2.0);
        owned(helper, player, 4, kobolds -> {
            Tribe.command(player, Tribe.Command.FOLLOW);
            player.setPos(helper.absoluteVec(new Vec3(8.5, 1, 8.5)));
            await(helper, 350, "the tribe", state(helper, kobolds), () -> kobolds.stream().allMatch(k -> k.distanceTo(player) < 4.0),
                    () -> clear(helper, kobolds, player));
        });
    }

    // ------------------------------------------------------------------ fights

    private static void defends(GameTestHelper helper) {
        floor(helper);
        List<KoboldEntity> kobolds = wild(helper, 0.5, 0.5);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new Vec3(4.5, 1, 0.5));
        zombie.setNoAi(true);
        helper.runAfterDelay(3, () -> {
            kobolds.getFirst().getTribe().setRestingOverride(false);
            kobolds.get(1).hurtServer(helper.getLevel(), zombie.damageSources().mobAttack(zombie), 1.0F);
            helper.assertTrue(kobolds.getFirst().getTribe().enemies().contains(zombie), "the whole tribe turns on the attacker");
            await(helper, 550, "the zombie to fall", () -> zombie.getHealth() + " " + state(helper, kobolds).get(), () -> !zombie.isAlive(), () ->
                    helper.runAfterDelay(15, () -> {
                        helper.assertTrue(kobolds.getFirst().getTribe().enemies().isEmpty(), "and it is over");
                        clear(helper, kobolds);
                    }));
        });
    }

    private static void rivals(GameTestHelper helper) {
        floor(helper);
        List<KoboldEntity> one = wild(helper, -4.5, 6.5), two = wild(helper, 4.5, 6.5); // the barrier at the origin would block their view
        await(helper, 180, "a feud", state(helper, one), () -> one.getFirst().getTribe() != null && two.getFirst().getTribe() != null
                && !one.getFirst().getTribe().enemies().isEmpty() && !two.getFirst().getTribe().enemies().isEmpty(), () -> {
            two.forEach(KoboldEntity::discard);
            clear(helper, one);
        });
    }

    // ------------------------------------------------------------------ rest

    private static void sleeps(GameTestHelper helper) {
        floor(helper);
        bed(helper, 4, 0);
        ServerPlayer player = staffHolder(helper, 2.0);
        owned(helper, player, 1, kobolds -> {
            KoboldEntity kobold = kobolds.getFirst();
            lookAt(helper, player, new Vec3(2.5, 1, 1.5), new Vec3(4.5, 1.3, 1.5));
            Tribe.command(player, Tribe.Command.MARK);
            kobold.getTribe().setRestingOverride(true);
            await(helper, 300, "her to lie down", state(helper, kobolds), () -> kobold.getCurrentAction() == Action.SLEEP, () -> helper.runAfterDelay(20, () -> {
                helper.assertTrue(kobold.distanceToSqr(helper.absoluteVec(new Vec3(4.5, 1.56, 1.0))) < 0.1, "in the bed: " + state(helper, kobolds).get());
                helper.assertTrue(player.startSleepInBed(helper.absolutePos(new BlockPos(4, 1, 1))).left().isPresent(), "a taken bed is taken");
                kobold.getTribe().setRestingOverride(false);
                await(helper, 30, "her to get up", state(helper, kobolds), () -> kobold.getCurrentAction() == Action.NULL && kobold.getBedFoot() == null,
                        () -> clear(helper, kobolds, player));
            }));
        });
    }

    private static void camps(GameTestHelper helper) {
        floor(helper);
        List<KoboldEntity> kobolds = wild(helper, 0.5, 0.5);
        helper.runAfterDelay(3, () -> {
            Tribe tribe = kobolds.getFirst().getTribe();
            tribe.setRestingOverride(true);
            await(helper, 300, "everyone to sit", state(helper, kobolds), () -> kobolds.stream().allMatch(k -> k.getCurrentAction() == Action.SIT), () -> {
                BlockPos camp = tribe.camp();
                helper.assertTrue(camp != null && helper.getLevel().getBlockState(camp).is(Blocks.CAMPFIRE), "round a campfire");
                tribe.setRestingOverride(false);
                await(helper, 30, "the fire to go out", state(helper, kobolds), () -> helper.getLevel().getBlockState(camp).isAir()
                        && kobolds.stream().allMatch(k -> k.getCurrentAction() == Action.NULL), () -> clear(helper, kobolds));
            });
        });
    }

    // ------------------------------------------------------------------ the rest

    private static void dies(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = staffHolder(helper, 2.0);
        owned(helper, player, 2, kobolds -> {
            KoboldEntity leader = kobolds.getFirst(), heir = kobolds.get(1);
            Tribe tribe = leader.getTribe();
            leader.store(new ItemStack(Items.DIAMOND, 3));
            leader.hurtServer(helper.getLevel(), leader.damageSources().generic(), 100.0F);
            helper.assertTrue(leader.isDeadOrDying(), "a kobold is not knocked down, she dies");
            helper.assertItemEntityCountIs(Items.DIAMOND, helper.relativePos(leader.blockPosition()), 3.0, 3);
            helper.runAfterDelay(15, () -> {
                helper.assertTrue(tribe.size() == 1 && tribe.isLeader(heir), "the other one leads now");
                heir.discard();
                helper.assertTrue(Tribes.of(helper.getLevel()).ownedBy(player) == null, "without members there is no tribe");
                clear(helper, kobolds, player);
            });
        });
    }

    private static void noScenes(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = staffHolder(helper, 2.0);
        ServerPlayer stranger = player(helper, -2.0);
        List<KoboldEntity> loner = List.of(helper.spawn(ModEntities.KOBOLD.get(), new Vec3(-1.5, 1, 6.5)));
        helper.assertTrue(loner.getFirst().options(player).isEmpty() && loner.getFirst().refusalFor(player) != null, "a wild one offers nothing");
        loner.forEach(KoboldEntity::discard);
        owned(helper, player, 1, kobolds -> {
            KoboldEntity kobold = kobolds.getFirst();
            helper.assertTrue(kobold.options(player).stream().map(GirlOption::id).toList().equals(List.of(KoboldEntity.FOLLOW_ME, KoboldEntity.BAG)), "only orders");
            helper.assertTrue(kobold.options(stranger).isEmpty(), "nothing for others");
            for (String id : List.of("anal", "blowjob", "matingpress", "mating_press", "breeding", "strip")) {
                kobold.handleActionRequest(player, id);
            }
            helper.assertTrue(!kobold.isInScene() && kobold.getCurrentAction() == Action.NULL && kobold.isDressed(), "no scene starts");
            clear(helper, kobolds, player, stranger);
        });
    }

    private static void saved(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = staffHolder(helper, 2.0);
        owned(helper, player, 2, kobolds -> {
            KoboldEntity kobold = kobolds.getFirst();
            kobold.store(new ItemStack(Items.COAL, 7));
            TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
            kobold.saveWithoutId(output);
            KoboldEntity copy = ModEntities.KOBOLD.get().create(helper.getLevel(), EntitySpawnReason.LOAD);
            copy.load(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), output.buildResult()));
            helper.assertTrue(copy.getLook().equals(kobold.getLook()) && copy.getTribeId().equals(kobold.getTribeId()), "look and tribe");
            helper.assertTrue(copy.isLeader() && copy.getTribeName().equals("Testers") && player.getUUID().equals(copy.getMaster()), "rank, name and master");
            helper.assertTrue(copy.getBag().countItem(Items.COAL) == 7, "bag");
            helper.assertTrue(KoboldLook.unpack(-1).pack32() == KoboldLook.unpack(KoboldLook.unpack(-1).pack32()).pack32(), "any look is valid");
            clear(helper, kobolds, player);
        });
    }

    private static void generates(GameTestHelper helper) {
        floor(helper);
        boolean placed = ModFeatures.KOBOLD_TRIBE.get().place(NoneFeatureConfiguration.INSTANCE, helper.getLevel(),
                helper.getLevel().getChunkSource().getGenerator(), RandomSource.create(1L), helper.absolutePos(new BlockPos(3, 1, 3)));
        helper.runAfterDelay(5, () -> {
            List<KoboldEntity> kobolds = helper.getLevel().getEntitiesOfClass(KoboldEntity.class, new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(6.0));
            helper.assertTrue(placed && kobolds.size() == 4, "four kobolds: " + placed + " " + kobolds.size());
            clear(helper, kobolds);
        });
    }
}
