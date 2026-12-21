package com.trolmastercard.sexmod.gametest;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.entity.Action;
import com.trolmastercard.sexmod.entity.GirlOption;
import com.trolmastercard.sexmod.entity.JennyEntity;
import com.trolmastercard.sexmod.entity.SceneInput;
import com.trolmastercard.sexmod.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.function.Consumer;

/**
 * Server-side tests for the scene logic and request validation. Registered only when the
 * {@code sexmod.gametests} system property is set (the {@code gameTestServer} run sets it),
 * so normal players never get these registry entries.
 */
public final class ModGameTests {
    private static final DeferredRegister<Consumer<GameTestHelper>> FUNCTIONS =
            DeferredRegister.create(Registries.TEST_FUNCTION, Fapcraft.MOD_ID);
    private static final List<Test> TESTS = new ArrayList<>();

    static {
        test("dressup_runs_on_server", 200, ModGameTests::dressupRunsOnServer);
        test("paid_scene_runs_payment_then_strip", 400, ModGameTests::paidSceneRunsPaymentThenStrip);
        test("stranger_cannot_hijack_scene", 40, ModGameTests::strangerCannotHijackScene);
        test("far_player_is_refused", 20, ModGameTests::farPlayerIsRefused);
        test("unknown_option_is_ignored", 20, ModGameTests::unknownOptionIsIgnored);
        test("owned_girl_refuses_others", 20, ModGameTests::ownedGirlRefusesOthers);
        test("price_is_all_or_nothing", 20, ModGameTests::priceIsAllOrNothing);
        test("scene_input_drives_loops", 1800, ModGameTests::sceneInputDrivesLoops);
        CompanionGameTests.addAll();
        EllieGameTests.addAll();
        BiaGameTests.addAll();
        SlimeGirlGameTests.addAll();
        BeeGirlGameTests.addAll();
        LunaGameTests.addAll();
        AllieGameTests.addAll();
        GalathGameTests.addAll();
        GoblinGameTests.addAll();
        KoboldGameTests.addAll();
        LootGameTests.addAll();
        WorldGameTests.addAll();
        JennyGameTests.addAll();
        FormGameTests.addAll();
        WandGameTests.addAll();
    }

    private ModGameTests() {
    }

    public static void register(IEventBus modBus) {
        if (!Boolean.getBoolean("sexmod.gametests")) {
            return;
        }
        FUNCTIONS.register(modBus);
        modBus.addListener(ModGameTests::registerTests);
    }

    static void test(String name, int maxTicks, Consumer<GameTestHelper> body) {
        test(name, maxTicks, DEFAULT_BATCH, body);
    }

    /**
     * A test in its own batch: tests of one batch run side by side, batches one after another.
     * Tests that place blocks other tests could react to (beds) use a batch of their own.
     */
    static void test(String name, int maxTicks, String batch, Consumer<GameTestHelper> body) {
        FUNCTIONS.register(name, () -> helper -> {
            forceArena(helper);
            body.accept(helper);
        });
        TESTS.add(new Test(name, maxTicks, batch));
    }

    static final String DEFAULT_BATCH = "default";

    /**
     * Force-loads the chunks around the test. The runner only force-loads the chunks the
     * (one-block) structure touches, so a test placed next to a chunk border had entities one
     * or two blocks away in a chunk that never ticked. The runner unforces all chunks after
     * each batch.
     */
    private static void forceArena(GameTestHelper helper) {
        ChunkPos min = ChunkPos.containing(helper.absolutePos(new BlockPos(-ARENA, 0, -ARENA)));
        ChunkPos max = ChunkPos.containing(helper.absolutePos(new BlockPos(ARENA, 0, ARENA)));
        for (int x = Math.min(min.x(), max.x()); x <= Math.max(min.x(), max.x()); x++) {
            for (int z = Math.min(min.z(), max.z()); z <= Math.max(min.z(), max.z()); z++) {
                helper.getLevel().setChunkForced(x, z, true);
            }
        }
    }

    /** Blocks around the test origin, in every direction, whose chunks are kept ticking. */
    private static final int ARENA = 16;

    private static void registerTests(RegisterGameTestsEvent event) {
        java.util.Map<String, Holder<TestEnvironmentDefinition<?>>> environments = new java.util.HashMap<>();
        for (Test test : TESTS) {
            Holder<TestEnvironmentDefinition<?>> environment = environments.computeIfAbsent(test.batch, batch -> event.registerEnvironment(
                    Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, batch), new TestEnvironmentDefinition.AllOf(List.of())));
            Identifier id = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, test.name);
            event.registerTest(id, new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, id),
                    new TestData<>(environment, Identifier.withDefaultNamespace("empty"), test.maxTicks, 1, true)));
        }
    }

    // ------------------------------------------------------------------ tests

    private static void dressupRunsOnServer(GameTestHelper helper) {
        JennyEntity jenny = jenny(helper);
        jenny.setDressed(false);
        ServerPlayer player = player(helper, 1.5);

        jenny.handleActionRequest(player, "dressup");
        helper.assertTrue(jenny.getCurrentAction() == Action.STRIP, "dressup should start STRIP");
        helper.assertFalse(jenny.isInScene(), "dressup needs no partner");

        helper.runAfterDelay(65, () -> helper.assertTrue(jenny.isDressed(), "becomeNude keyframe (3.0 s) should dress her"));
        helper.runAfterDelay(110, () -> {
            helper.assertTrue(jenny.getCurrentAction() == Action.NULL, "stripDone (5.0 s) should end the action");
            done(helper, player);
        });
    }

    private static void paidSceneRunsPaymentThenStrip(GameTestHelper helper) {
        JennyEntity jenny = jenny(helper);
        ServerPlayer player = player(helper, 1.5);

        jenny.handleActionRequest(player, "strip");
        helper.assertTrue(jenny.getCurrentAction() == Action.PAYMENT, "strip should start with PAYMENT");
        helper.assertTrue(jenny.isPartner(player), "the requesting player becomes the partner");

        helper.runAfterDelay(190, () -> helper.assertTrue(jenny.getCurrentAction() == Action.STRIP, "paymentDone (9.16 s) -> STRIP"));
        helper.runAfterDelay(190 + 65, () -> helper.assertFalse(jenny.isDressed(), "she is nude after becomeNude"));
        helper.runAfterDelay(190 + 110, () -> {
            helper.assertTrue(jenny.getCurrentAction() == Action.NULL, "scene ends after STRIP");
            helper.assertFalse(jenny.isInScene(), "partner released when the scene ends");
            done(helper, player);
        });
    }

    private static void strangerCannotHijackScene(GameTestHelper helper) {
        JennyEntity jenny = jenny(helper);
        ServerPlayer owner = player(helper, 1.5);
        ServerPlayer stranger = player(helper, -1.5);

        jenny.handleActionRequest(owner, "blowjob");
        jenny.handleActionRequest(stranger, "doggy");
        jenny.handleSceneInput(stranger, SceneInput.LEAVE);
        jenny.handleSceneInput(stranger, SceneInput.FINISH);
        helper.assertTrue(jenny.isPartner(owner), "a stranger must not take over the scene");
        helper.assertTrue(jenny.getCurrentAction() == Action.PAYMENT, "a stranger must not change the action");

        jenny.handleSceneInput(owner, SceneInput.LEAVE);
        helper.assertFalse(jenny.isInScene(), "the partner can leave");
        done(helper, owner, stranger);
    }

    private static void farPlayerIsRefused(GameTestHelper helper) {
        JennyEntity jenny = jenny(helper);
        ServerPlayer player = player(helper, 20.0);
        jenny.handleActionRequest(player, "blowjob");
        helper.assertTrue(jenny.getCurrentAction() == Action.NULL, "requests from 20 blocks away are refused");
        done(helper, player);
    }

    private static void unknownOptionIsIgnored(GameTestHelper helper) {
        JennyEntity jenny = jenny(helper);
        ServerPlayer player = player(helper, 1.5);
        jenny.handleActionRequest(player, "makemerichallie");
        jenny.handleActionRequest(player, "");
        helper.assertTrue(jenny.getCurrentAction() == Action.NULL, "options Jenny does not offer do nothing");
        done(helper, player);
    }

    private static void ownedGirlRefusesOthers(GameTestHelper helper) {
        JennyEntity jenny = jenny(helper);
        jenny.setMaster(UUID.randomUUID());
        ServerPlayer player = player(helper, 1.5);
        jenny.handleActionRequest(player, "dressup");
        helper.assertTrue(jenny.getCurrentAction() == Action.NULL, "someone else's girl refuses");
        done(helper, player);
    }

    private static void priceIsAllOrNothing(GameTestHelper helper) {
        ServerPlayer player = player(helper, 1.5);
        player.getInventory().clearContent();
        player.getInventory().add(new ItemStack(Items.EMERALD, 2));
        List<ItemStack> price = List.of(new ItemStack(Items.EMERALD, 3));

        helper.assertFalse(GirlOption.takePrice(player, price), "2 emeralds cannot pay 3");
        helper.assertTrue(player.getInventory().countItem(Items.EMERALD) == 2, "a failed payment takes nothing");

        player.getInventory().add(new ItemStack(Items.EMERALD, 3));
        helper.assertTrue(GirlOption.takePrice(player, price), "5 emeralds can pay 3");
        helper.assertTrue(player.getInventory().countItem(Items.EMERALD) == 2, "exactly the price is taken");
        done(helper, player);
    }

    private static void sceneInputDrivesLoops(GameTestHelper helper) {
        JennyEntity jenny = jenny(helper);
        ServerPlayer player = player(helper, 1.5);
        jenny.handleActionRequest(player, "blowjob");

        // PAYMENT (183) + STARTBLOWJOB (985) then SUCKBLOWJOB loops until input.
        helper.runAfterDelay(183 + 985 + 10, () -> {
            helper.assertTrue(jenny.getCurrentAction() == Action.SUCKBLOWJOB, "intro hands over to the slow loop");
            jenny.handleSceneInput(player, SceneInput.FASTER);
            helper.assertTrue(jenny.getCurrentAction() == Action.THRUSTBLOWJOB, "sneak -> fast loop");
            jenny.handleSceneInput(player, SceneInput.FASTER);
            helper.assertTrue(jenny.getCurrentAction() == Action.THRUSTBLOWJOB, "holding sneak keeps the fast loop");
            int thrust = jenny.actionLength(Action.THRUSTBLOWJOB).orElseThrow();
            // Without more FASTER input she finishes the requested cycle plus one, then slows down.
            helper.runAfterDelay(2 * thrust + 5, () -> {
                helper.assertTrue(jenny.getCurrentAction() == Action.SUCKBLOWJOB, "released sneak -> back to the slow loop");
                jenny.handleSceneInput(player, SceneInput.FINISH);
                helper.assertTrue(jenny.getCurrentAction() == Action.CUMBLOWJOB, "jump -> finish");
                done(helper, player);
            });
        });
    }

    // ------------------------------------------------------------------ helpers

    static JennyEntity jenny(GameTestHelper helper) {
        JennyEntity jenny = helper.spawn(ModEntities.JENNY.get(), new Vec3(0.5, 1, 0.5));
        jenny.setNoAi(true); // keep her in place; scene logic does not depend on goals
        return jenny;
    }

    @SuppressWarnings("removal")
    static ServerPlayer player(GameTestHelper helper, double xOffset) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 pos = helper.absoluteVec(new Vec3(0.5 + xOffset, 1, 0.5));
        player.setPos(pos.x, pos.y, pos.z);
        return player;
    }

    static void done(GameTestHelper helper, ServerPlayer... players) {
        for (ServerPlayer player : players) {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }

    /**
     * A bed with its foot at {@code foot} and its head one block south, on a stone floor. The
     * test structure is a single block with nothing around it, so walking needs a floor. Tests
     * with beds run in a batch of their own (beds are found up to 22 blocks away).
     */
    static void bed(GameTestHelper helper, BlockPos foot) {
        for (int x = -2; x <= 5; x++) {
            for (int z = -2; z <= 8; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE.defaultBlockState());
            }
        }
        BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
        helper.setBlock(foot, bed.setValue(BedBlock.PART, BedPart.FOOT));
        helper.setBlock(foot.south(), bed.setValue(BedBlock.PART, BedPart.HEAD));
    }

    /** Removes the floor and bed again, then passes the test. */
    static void doneWithBed(GameTestHelper helper, ServerPlayer... players) {
        for (int x = -2; x <= 5; x++) {
            for (int z = -2; z <= 8; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.AIR.defaultBlockState());
                helper.setBlock(new BlockPos(x, 0, z), Blocks.AIR.defaultBlockState());
            }
        }
        done(helper, players);
    }

    /**
     * Checks {@code condition} every tick; once it holds, runs {@code then}. Fails with
     * {@code what} and {@code state} if it does not hold within {@code timeout} ticks.
     */
    static void await(GameTestHelper helper, int timeout, String what, Supplier<String> state, BooleanSupplier condition, Runnable then) {
        if (condition.getAsBoolean()) {
            then.run();
        } else if (timeout <= 0) {
            helper.fail("timed out waiting for " + what + " (" + state.get() + ")");
        } else {
            helper.runAfterDelay(1, () -> await(helper, timeout - 1, what, state, condition, then));
        }
    }

    private record Test(String name, int maxTicks, String batch) {
    }
}
