package com.trolmastercard.sexmod.gametest;

import com.trolmastercard.sexmod.entity.Action;
import com.trolmastercard.sexmod.entity.GirlOption;
import com.trolmastercard.sexmod.entity.GoblinEntity;
import com.trolmastercard.sexmod.entity.GoblinEntity.Role;
import com.trolmastercard.sexmod.entity.GoblinLook;
import com.trolmastercard.sexmod.entity.SceneInput;
import com.trolmastercard.sexmod.registry.ModCommands;
import com.trolmastercard.sexmod.registry.ModEntities;
import com.trolmastercard.sexmod.registry.ModFeatures;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Supplier;

import static com.trolmastercard.sexmod.gametest.ModGameTests.await;
import static com.trolmastercard.sexmod.gametest.ModGameTests.done;
import static com.trolmastercard.sexmod.gametest.ModGameTests.player;
import static com.trolmastercard.sexmod.gametest.ModGameTests.test;

/** Thieves, the queen and her guards, carrying and throwing, the lair. */
final class GoblinGameTests {
    /** Thefts look for players 100 blocks around: every theft test has a batch of its own. */
    private static final String BATCH = "goblin", LAIR = "goblin_lair";

    private GoblinGameTests() {
    }

    static void addAll() {
        test("goblin_queen_sends_a_thief", 60, "goblin_theft", GoblinGameTests::theft);
        test("goblin_queen_wants_only_gold", 60, "goblin_no_theft", GoblinGameTests::noTheft);
        test("goblin_thief_gives_the_item_back", 420, BATCH, GoblinGameTests::givesBack);
        test("goblin_thief_escapes_if_let_go", 60, BATCH, GoblinGameTests::letGo);
        test("goblin_thief_drops_the_item", 40, BATCH, GoblinGameTests::dropsItem);
        test("goblin_thief_is_saved", 20, BATCH, GoblinGameTests::saved);
        test("goblin_is_carried_and_thrown", 300, BATCH, GoblinGameTests::carried);
        test("goblin_carrying_refuses_others", 100, BATCH, GoblinGameTests::refusals);
        test("goblin_offers_no_scenes", 40, BATCH, GoblinGameTests::noScenes);
        test("goblin_queen_takes_tribute", 60, "goblin_tribute", GoblinGameTests::tribute);
        test("goblin_lair_needs_an_opening", 260, LAIR, GoblinGameTests::lair);
    }

    private static void floor(GameTestHelper helper) {
        for (int x = -8; x <= 8; x++) {
            for (int z = -8; z <= 8; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE.defaultBlockState());
            }
        }
    }

    private static GoblinEntity goblin(GameTestHelper helper, double x, double z) {
        return helper.spawn(ModEntities.GOBLIN.get(), new Vec3(x, 1, z));
    }

    private static GoblinEntity thief(GameTestHelper helper, double x, double z) {
        GoblinEntity thief = goblin(helper, x, z);
        thief.runWith(new ItemStack(Items.GOLD_INGOT, 7));
        return thief;
    }

    private static GoblinEntity queen(GameTestHelper helper) {
        GoblinEntity queen = goblin(helper, 0.5, 0.5);
        queen.enthrone(helper.absoluteVec(new Vec3(0.5, 2, 0.5)), 0.0F);
        return queen;
    }

    private static List<GoblinEntity> goblins(GameTestHelper helper, Role role) {
        return helper.getLevel().getEntitiesOfClass(GoblinEntity.class, new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(30.0),
                goblin -> goblin.getRole() == role && goblin.isAlive());
    }

    private static Supplier<String> state(GameTestHelper helper, GoblinEntity goblin) {
        return () -> goblin.getRole() + " " + goblin.getCurrentAction() + " at " + helper.relativeVec(goblin.position())
                + ", ground " + goblin.onGround() + ", stolen " + goblin.getStolen() + ", removed " + goblin.isRemoved() + ", age " + goblin.tickCount
                + ", moving " + goblin.getDeltaMovement() + ", ticking " + helper.getLevel().isPositionEntityTicking(goblin.blockPosition());
    }

    private static boolean offers(GoblinEntity goblin, ServerPlayer player, String id) {
        return goblin.options(player).stream().map(GirlOption::id).anyMatch(id::equals);
    }

    /** For tests that share a batch: their neighbours have goblins too. */
    private static void clear(GameTestHelper helper, List<GoblinEntity> goblins, ServerPlayer... players) {
        goblins.forEach(GoblinEntity::discard);
        done(helper, players);
    }

    private static void clear(GameTestHelper helper, ServerPlayer... players) {
        for (Role role : Role.values()) {
            goblins(helper, role).forEach(GoblinEntity::discard);
        }
        done(helper, players);
    }

    // ------------------------------------------------------------------ thieves

    private static void theft(GameTestHelper helper) {
        floor(helper);
        GoblinEntity queen = queen(helper);
        ServerPlayer player = player(helper, 5.0);
        player.setOnGround(true);
        player.getInventory().setItem(3, new ItemStack(Items.GOLD_INGOT, 5));
        player.getInventory().setItem(4, new ItemStack(Items.DIAMOND, 5));
        queen.setRobTicks(GoblinEntity.ROB_INTERVAL);
        await(helper, 50, "the theft", state(helper, queen), () -> !goblins(helper, Role.THIEF).isEmpty(), () -> {
            GoblinEntity thief = goblins(helper, Role.THIEF).getFirst();
            helper.assertTrue(thief.getStolen().is(Items.GOLD_INGOT) && thief.getStolen().getCount() == 5, "she has the gold");
            helper.assertTrue(player.getInventory().getItem(3).isEmpty(), "and the player does not");
            helper.assertTrue(player.getInventory().getItem(4).getCount() == 5, "nothing else is missing");
            helper.assertTrue(thief.getCurrentAction() == Action.RUN, "she runs");
            helper.assertTrue(goblins(helper, Role.GUARD).size() == 2, "the queen has two guards");
            helper.assertTrue(goblins(helper, Role.GUARD).stream().allMatch(g -> g.getLook().skinColor() == queen.getLook().skinColor()), "of her colour");
            clear(helper, player);
        });
    }

    private static void noTheft(GameTestHelper helper) {
        floor(helper);
        GoblinEntity queen = queen(helper);
        ServerPlayer player = player(helper, 5.0);
        player.setOnGround(true);
        player.getInventory().setItem(3, new ItemStack(Items.DIAMOND, 5));
        queen.setRobTicks(GoblinEntity.ROB_INTERVAL);
        helper.runAfterDelay(45, () -> {
            helper.assertTrue(goblins(helper, Role.THIEF).isEmpty(), "no gold, no thief");
            helper.assertTrue(queen.getCurrentAction() == Action.SIT, "the queen keeps sitting");
            clear(helper, player);
        });
    }

    private static void givesBack(GameTestHelper helper) {
        floor(helper);
        GoblinEntity thief = thief(helper, 5.5, 0.5);
        ServerPlayer player = player(helper, 0.0);
        thief.tryCatch(player);
        helper.assertTrue(thief.getCurrentAction() == Action.RUN && !thief.isInScene(), "too far to catch her");
        Vec3 near = helper.absoluteVec(new Vec3(2.0, 1, 0.5));
        thief.setPos(near);
        thief.tryCatch(player);
        helper.assertTrue(thief.getCurrentAction() == Action.CATCH && thief.isPartner(player), "caught");
        helper.assertTrue(thief.options(player).isEmpty(), "she offers nothing");
        await(helper, 200, "the item", state(helper, thief), () -> player.getInventory().countItem(Items.GOLD_INGOT) == 7, () -> {
            helper.assertTrue(thief.getStolen().isEmpty() && !thief.isInScene(), "she let go of it");
            await(helper, 200, "her leaving", state(helper, thief), thief::isRemoved, () -> {
                helper.assertTrue(player.getInventory().countItem(Items.GOLD_INGOT) == 7, "given back once");
                clear(helper, List.of(thief), player);
            });
        });
    }

    private static void letGo(GameTestHelper helper) {
        floor(helper);
        GoblinEntity thief = thief(helper, 1.5, 0.5);
        ServerPlayer player = player(helper, 0.0);
        thief.tryCatch(player);
        helper.runAfterDelay(20, () -> {
            thief.handleSceneInput(player, SceneInput.LEAVE);
            helper.assertTrue(thief.getCurrentAction() == Action.RUN && !thief.isInScene(), "she runs on");
            helper.assertTrue(thief.getStolen().getCount() == 7 && player.getInventory().countItem(Items.GOLD_INGOT) == 0, "with the item");
            clear(helper, List.of(thief), player);
        });
    }

    private static void dropsItem(GameTestHelper helper) {
        floor(helper);
        GoblinEntity thief = thief(helper, 1.5, 0.5);
        thief.hurtServer(helper.getLevel(), helper.getLevel().damageSources().generic(), 1000.0F);
        List<ItemEntity> drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, thief.getBoundingBox().inflate(3.0), item -> item.getItem().is(Items.GOLD_INGOT));
        helper.assertTrue(drops.size() == 1 && drops.getFirst().getItem().getCount() == 7, "a dead thief drops what she took");
        drops.forEach(ItemEntity::discard);
        clear(helper, List.of(thief));
    }

    private static void saved(GameTestHelper helper) {
        GoblinEntity thief = thief(helper, 1.5, 0.5);
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
        thief.saveWithoutId(output);
        GoblinEntity loaded = goblin(helper, 3.5, 0.5);
        loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), output.buildResult()));
        helper.assertTrue(loaded.getRole() == Role.THIEF && loaded.getCurrentAction() == Action.RUN, "still a thief on the run");
        helper.assertTrue(loaded.getStolen().getCount() == 7, "with her loot");
        helper.assertTrue(loaded.getVariant() == thief.getVariant(), "looking the same");
        helper.assertTrue(GoblinLook.unpack(thief.getVariant()).pack() == thief.getVariant(), "a look survives packing");
        clear(helper, List.of(thief, loaded));
    }

    // ------------------------------------------------------------------ carrying

    private static void carried(GameTestHelper helper) {
        floor(helper);
        GoblinEntity goblin = goblin(helper, 1.5, 0.5);
        ServerPlayer player = player(helper, 0.0);
        goblin.handleActionRequest(player, GoblinEntity.PICK_UP);
        helper.assertTrue(goblin.getCurrentAction() == Action.PICK_UP && player.getUUID().equals(goblin.getMaster()), "picked up and tamed");
        await(helper, 60, "her shoulder seat", state(helper, goblin), () -> goblin.getCurrentAction() == Action.SHOULDER_IDLE, () -> {
            Vec3 elsewhere = helper.absoluteVec(new Vec3(-4.5, 1, 0.5));
            player.setPos(elsewhere.x, elsewhere.y, elsewhere.z);
            helper.runAfterDelay(3, () -> {
                helper.assertTrue(goblin.distanceTo(player) < 0.1F, "she goes where the player goes");
                player.setYRot(0.0F);
                player.setYHeadRot(0.0F);
                player.setXRot(-65.0F); // steep: chunks further out may not tick yet
                goblin.handleActionRequest(player, GoblinEntity.THROW);
                await(helper, 30, "the throw", state(helper, goblin), () -> goblin.getCurrentAction() == Action.THROWN, () -> {
                    helper.assertFalse(goblin.isCarried(), "she let go");
                    await(helper, 150, "her standing up", state(helper, goblin), () -> goblin.getCurrentAction() == Action.NULL, () -> {
                        helper.assertTrue(goblin.isAlive() && goblin.getHealth() == goblin.getMaxHealth(), "unharmed");
                        helper.assertTrue(goblin.distanceTo(player) > 2.0F, "some way off");
                        helper.assertTrue(player.getUUID().equals(goblin.getMaster()), "still tame");
                        clear(helper, List.of(goblin), player);
                    });
                });
            });
        });
    }

    private static void refusals(GameTestHelper helper) {
        floor(helper);
        GoblinEntity goblin = goblin(helper, 1.5, 0.5);
        GoblinEntity second = goblin(helper, -1.5, 0.5);
        ServerPlayer player = player(helper, 0.0);
        ServerPlayer stranger = player(helper, 1.0);
        goblin.handleActionRequest(player, GoblinEntity.PICK_UP);
        await(helper, 60, "her shoulder seat", state(helper, goblin), () -> goblin.getCurrentAction() == Action.SHOULDER_IDLE, () -> {
            second.handleActionRequest(player, GoblinEntity.PICK_UP);
            helper.assertTrue(second.getCurrentAction() == Action.NULL && !second.isCarried(), "one goblin at a time");
            goblin.handleActionRequest(stranger, GoblinEntity.THROW);
            goblin.handleActionRequest(stranger, GoblinEntity.PUT_DOWN);
            helper.assertTrue(goblin.getCarrier() == player && goblin.getCurrentAction() == Action.SHOULDER_IDLE, "strangers cannot take her");
            goblin.handleActionRequest(player, GoblinEntity.PUT_DOWN);
            helper.assertTrue(!goblin.isCarried() && goblin.getCurrentAction() == Action.NULL, "put down");
            goblin.handleActionRequest(stranger, GoblinEntity.PICK_UP);
            helper.assertFalse(goblin.isCarried(), "she is someone's goblin now");
            goblin.handleActionRequest(player, GoblinEntity.PICK_UP);
            helper.getLevel().getServer().getPlayerList().remove(player);
            helper.runAfterDelay(3, () -> {
                helper.assertTrue(!goblin.isCarried() && !goblin.isNoGravity() && goblin.getCurrentAction() == Action.NULL, "she stays when her player leaves");
                clear(helper, List.of(goblin, second), stranger);
            });
        });
    }

    private static void noScenes(GameTestHelper helper) {
        floor(helper);
        GoblinEntity goblin = goblin(helper, 1.5, 0.5);
        ServerPlayer player = player(helper, 0.0);
        helper.assertTrue(goblin.options(player).stream().map(GirlOption::id).toList().equals(List.of(GoblinEntity.PICK_UP)), "only picking her up");
        for (String option : List.of("anal", "paizuri", "use her", "nelson", "breeding", "followme", GoblinEntity.THROW, GoblinEntity.TRIBUTE)) {
            goblin.handleActionRequest(player, option);
        }
        helper.assertTrue(goblin.getCurrentAction() == Action.NULL && !goblin.isInScene(), "anything else is ignored");
        clear(helper, List.of(goblin), player);
    }

    // ------------------------------------------------------------------ queen and lair

    private static void tribute(GameTestHelper helper) {
        floor(helper);
        GoblinEntity queen = queen(helper);
        ServerPlayer player = player(helper, 2.0);
        await(helper, 20, "the guards", state(helper, queen), () -> queen.guards().size() == 2, () -> {
            GoblinEntity guard = queen.guards().getFirst();
            helper.assertTrue(guard.refusalFor(player) != null, "guards do not leave their post");
            guard.handleActionRequest(player, GoblinEntity.PICK_UP);
            queen.handleActionRequest(player, GoblinEntity.PICK_UP);
            helper.assertTrue(!guard.isCarried() && !queen.isCarried(), "nobody carries off the queen or a guard");
            GirlOption option = queen.options(player).getFirst();
            helper.assertTrue(option.id().equals(GoblinEntity.TRIBUTE) && option.price().getFirst().is(Items.GOLD_BLOCK), "she takes gold");
            queen.handleActionRequest(player, GoblinEntity.TRIBUTE);
            helper.assertTrue(goblins(helper, Role.FREE).size() == 1 && queen.guards().size() == 1, "one guard goes with the giver");
            helper.assertTrue(player.getUUID().equals(goblins(helper, Role.FREE).getFirst().getMaster()), "and is theirs");
            helper.runAfterDelay(2, () -> {
                helper.assertTrue(queen.getCurrentAction() == Action.SIT, "the queen sits on");
                clear(helper, player);
            });
        });
    }

    /** A block of stone with a corridor on one side: the room is dug towards it. */
    private static void lair(GameTestHelper helper) {
        for (int x = -6; x <= 14; x++) {
            for (int y = 0; y <= 9; y++) {
                for (int z = -2; z <= 15; z++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.STONE.defaultBlockState());
                }
            }
        }
        BlockPos origin = helper.absolutePos(new BlockPos(-3, 2, -3)); // the room's inside starts at 0, 2, 0
        RandomSource random = RandomSource.create(1);
        var level = helper.getLevel();
        helper.assertFalse(ModFeatures.GOBLIN_LAIR.get().place(NoneFeatureConfiguration.INSTANCE, level, level.getChunkSource().getGenerator(), random, origin),
                "no lair without an opening");
        for (int x = -6; x <= 0; x++) {
            helper.setBlock(new BlockPos(x, 2, 5), Blocks.AIR.defaultBlockState());
            helper.setBlock(new BlockPos(x, 3, 5), Blocks.AIR.defaultBlockState());
        }
        helper.assertTrue(ModFeatures.GOBLIN_LAIR.get().place(NoneFeatureConfiguration.INSTANCE, level, level.getChunkSource().getGenerator(), random, origin),
                "a corridor from the west is enough");
        helper.assertBlockPresent(Blocks.RED_CARPET, new BlockPos(9, 3, 5));
        helper.assertBlockPresent(Blocks.FIRE, new BlockPos(3, 2, 5));
        helper.assertBlockPresent(Blocks.AIR, new BlockPos(0, 2, 5));
        await(helper, 20, "the queen", () -> "none", () -> !goblins(helper, Role.QUEEN).isEmpty(), () -> {
            GoblinEntity queen = goblins(helper, Role.QUEEN).getFirst();
            helper.assertTrue(queen.position().distanceTo(helper.absoluteVec(new Vec3(9.5, 3, 5.5))) < 0.1, "she sits on the carpet, at " + helper.relativeVec(queen.position()));
            await(helper, 220, "her guards", state(helper, queen), () -> queen.guards().size() == 2, () -> {
                helper.assertTrue(queen.guards().stream().allMatch(g -> level.noCollision(g)), "they do not stand in the walls");
                ServerPlayer player = player(helper, 2.0);
                level.getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), ModCommands.LOCATE_LAIR);
                for (int x = -6; x <= 14; x++) {
                    for (int y = 0; y <= 9; y++) {
                        for (int z = -2; z <= 15; z++) {
                            helper.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                        }
                    }
                }
                clear(helper, player);
            });
        });
    }
}
