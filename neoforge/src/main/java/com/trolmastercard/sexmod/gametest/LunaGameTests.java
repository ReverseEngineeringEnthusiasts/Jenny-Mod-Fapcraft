package com.trolmastercard.sexmod.gametest;

import com.trolmastercard.sexmod.entity.Action;
import com.trolmastercard.sexmod.entity.GirlOption;
import com.trolmastercard.sexmod.entity.LunaEntity;
import com.trolmastercard.sexmod.entity.SceneInput;
import com.trolmastercard.sexmod.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.function.Supplier;

import static com.trolmastercard.sexmod.gametest.ModGameTests.await;
import static com.trolmastercard.sexmod.gametest.ModGameTests.bed;
import static com.trolmastercard.sexmod.gametest.ModGameTests.done;
import static com.trolmastercard.sexmod.gametest.ModGameTests.doneWithBed;
import static com.trolmastercard.sexmod.gametest.ModGameTests.player;
import static com.trolmastercard.sexmod.gametest.ModGameTests.test;

/** Luna's request paths: the fish prices, touching, head pat and the bed scene. */
final class LunaGameTests {
    private LunaGameTests() {
    }

    static void addAll() {
        test("luna_fish_prices", 20, LunaGameTests::fishPrices);
        test("luna_touch_boobs", 900, LunaGameTests::touchBoobs);
        test("luna_head_pat", 200, LunaGameTests::headPat);
        test("luna_sex_needs_a_bed", 260, LunaGameTests::needsABed);
        test("luna_sex_at_bed", 800, EllieGameTests.BEDS, LunaGameTests::sexAtBed);
        test("luna_creepers_avoid_her", 20, LunaGameTests::creepersAvoidHer);
    }

    private static LunaEntity luna(GameTestHelper helper, boolean ai) {
        LunaEntity luna = helper.spawn(ModEntities.LUNA.get(), new Vec3(0.5, 1, 0.5));
        luna.setNoAi(!ai);
        return luna;
    }

    private static GirlOption option(LunaEntity luna, ServerPlayer player, String id) {
        return luna.options(player).stream().filter(o -> o.id().equals(id)).findFirst().orElseThrow();
    }

    private static Supplier<String> state(GameTestHelper helper, LunaEntity luna) {
        return () -> luna.getCurrentAction() + " at " + helper.relativeVec(luna.position()) + ", scene " + luna.isInScene();
    }

    /**
     * Sex costs 3 raw cod, touching 2 raw salmon, head pats nothing. The mock player is always
     * creative (and pays nothing), so the price lists are checked against a survival inventory
     * with {@link GirlOption#takePrice}, the same check the server runs.
     */
    private static void fishPrices(GameTestHelper helper) {
        LunaEntity luna = luna(helper, false);
        ServerPlayer player = player(helper, 1.5);
        GirlOption sex = option(luna, player, LunaEntity.SEX);
        GirlOption touch = option(luna, player, LunaEntity.TOUCH_BOOBS);
        helper.assertTrue(sex.price().size() == 1 && ItemStack.matches(sex.price().getFirst(), new ItemStack(Items.COD, 3)), "sex: 3 cod");
        helper.assertTrue(touch.price().size() == 1 && ItemStack.matches(touch.price().getFirst(), new ItemStack(Items.SALMON, 2)), "touch: 2 salmon");
        helper.assertTrue(option(luna, player, LunaEntity.HEAD_PAT).price().isEmpty(), "head pat: free");
        player.getInventory().add(new ItemStack(Items.SALMON, 1));
        player.getInventory().add(new ItemStack(Items.COD, 5));
        helper.assertFalse(GirlOption.takePrice(player, touch.price()), "one salmon is not enough, cod does not count");
        player.getInventory().add(new ItemStack(Items.SALMON, 2));
        helper.assertTrue(GirlOption.takePrice(player, touch.price()), "three salmon are");
        helper.assertTrue(player.getInventory().countItem(Items.SALMON) == 1 && player.getInventory().countItem(Items.COD) == 5,
                "exactly two salmon are taken");
        luna.handleActionRequest(player, LunaEntity.TOUCH_BOOBS);
        helper.assertTrue(luna.getCurrentAction() == Action.PAYMENT && luna.isPartner(player), "she eats the fish first");
        done(helper, player);
    }

    private static void touchBoobs(GameTestHelper helper) {
        LunaEntity luna = luna(helper, false);
        ServerPlayer player = player(helper, 1.5);
        player.getInventory().add(new ItemStack(Items.SALMON, 2));
        luna.handleActionRequest(player, LunaEntity.TOUCH_BOOBS);
        await(helper, 200, "TOUCH_BOOBS_INTRO", state(helper, luna), () -> luna.getCurrentAction() == Action.TOUCH_BOOBS_INTRO, () -> {
            helper.assertFalse(luna.isDressed(), "she undresses for it");
            luna.handleSceneInput(player, SceneInput.FINISH);
            helper.assertTrue(luna.getCurrentAction() == Action.TOUCH_BOOBS_INTRO, "no finishing during the intro");
            await(helper, 230, "TOUCH_BOOBS_SLOW", state(helper, luna), () -> luna.getCurrentAction() == Action.TOUCH_BOOBS_SLOW, () -> {
                // the slow loop keeps going on its own, re-rolling its variant each cycle
                helper.runAfterDelay(170, () -> {
                    helper.assertTrue(luna.getCurrentAction() == Action.TOUCH_BOOBS_SLOW, "the slow loop waits for input");
                    luna.handleSceneInput(player, SceneInput.FASTER);
                    helper.assertTrue(luna.getCurrentAction() == Action.TOUCH_BOOBS_FAST, "sneak: fast");
                    int fast = luna.actionLength(Action.TOUCH_BOOBS_FAST).orElseThrow();
                    helper.runAfterDelay(fast + 2, () -> {
                        helper.assertTrue(luna.getCurrentAction() == Action.TOUCH_BOOBS_SLOW, "released: back to slow");
                        luna.handleSceneInput(player, SceneInput.FINISH);
                        helper.assertTrue(luna.getCurrentAction() == Action.TOUCH_BOOBS_CUM, "jump: finish");
                        await(helper, 120, "the end", state(helper, luna), () -> !luna.isInScene(), () -> {
                            helper.assertTrue(luna.getCurrentAction() == Action.NULL, "touch_boobs_cumDone ends it");
                            done(helper, player);
                        });
                    });
                });
            });
        });
    }

    private static void headPat(GameTestHelper helper) {
        LunaEntity luna = luna(helper, false);
        ServerPlayer player = player(helper, 1.5);
        luna.handleActionRequest(player, LunaEntity.HEAD_PAT);
        helper.assertTrue(luna.getCurrentAction() == Action.HEAD_PAT && luna.isPartner(player), "a free head pat with the player");
        await(helper, 180, "the head pat to end", state(helper, luna), () -> !luna.isInScene(), () -> {
            helper.assertTrue(luna.getCurrentAction() == Action.NULL && luna.isDressed(), "it ends, she stays dressed");
            done(helper, player);
        });
    }

    /** No bed in range: she eats the fish (as in 1.12.2), says so and ends the scene. */
    private static void needsABed(GameTestHelper helper) {
        LunaEntity luna = luna(helper, false);
        luna.setNoGravity(true);
        Vec3 high = helper.absoluteVec(new Vec3(0.5, 61, 0.5));
        luna.teleportTo(high.x, high.y, high.z);
        ServerPlayer player = player(helper, 1.5);
        player.teleportTo(high.x + 1.5, high.y, high.z);
        player.getInventory().add(new ItemStack(Items.COD, 3));
        luna.handleActionRequest(player, LunaEntity.SEX);
        helper.assertTrue(luna.getCurrentAction() == Action.PAYMENT, "payment first");
        await(helper, 200, "the scene to end", state(helper, luna), () -> !luna.isInScene(), () -> {
            helper.assertFalse(luna.isWalkingToBed(), "no bed: she goes nowhere");
            helper.assertTrue(luna.getCurrentAction() == Action.NULL, "and starts nothing");
            done(helper, player);
        });
    }

    private static void sexAtBed(GameTestHelper helper) {
        bed(helper, new BlockPos(1, 1, 4));
        LunaEntity luna = luna(helper, true);
        ServerPlayer player = player(helper, 3.0);
        player.getInventory().add(new ItemStack(Items.COD, 3));
        luna.handleActionRequest(player, LunaEntity.SEX);
        await(helper, 200, "the walk to the bed", state(helper, luna), luna::isWalkingToBed, () ->
                await(helper, 350, "WAIT_CAT", state(helper, luna), () -> luna.getCurrentAction() == Action.WAIT_CAT, () -> {
                    Vec3 spot = helper.absoluteVec(new Vec3(1.5, 1, 3.5));
                    helper.assertTrue(luna.position().distanceTo(spot) < 0.01, "at the edge of the bed, " + helper.relativeVec(luna.position()));
                    helper.assertTrue(Math.abs(luna.getYRot()) < 0.01F, "facing the bed (yaw " + luna.getYRot() + ")");
                    Vec3 close = helper.absoluteVec(new Vec3(1.5, 1, 2.6));
                    player.teleportTo(close.x, close.y, close.z);
                    helper.runAfterDelay(LunaEntity.JOIN_DELAY - 4, () -> {
                        helper.assertTrue(luna.getCurrentAction() == Action.WAIT_CAT, "the partner has to stay close for a moment");
                        await(helper, 10, "COWGIRL_SITTING_INTRO", state(helper, luna),
                                () -> luna.getCurrentAction() == Action.COWGIRL_SITTING_INTRO, () -> {
                            helper.assertFalse(luna.isDressed(), "she undresses for it");
                            await(helper, 130, "COWGIRL_SITTING_SLOW", state(helper, luna),
                                    () -> luna.getCurrentAction() == Action.COWGIRL_SITTING_SLOW, () -> {
                                luna.handleSceneInput(player, SceneInput.FASTER);
                                helper.assertTrue(luna.getCurrentAction() == Action.COWGIRL_SITTING_FAST, "sneak: fast");
                                luna.handleSceneInput(player, SceneInput.FINISH);
                                helper.assertTrue(luna.getCurrentAction() == Action.COWGIRL_SITTING_CUM, "jump: finish");
                                luna.handleSceneInput(player, SceneInput.LEAVE);
                                helper.assertFalse(luna.isInScene() || luna.noPhysics || luna.isNoGravity(), "leave ends it and restores physics");
                                doneWithBed(helper, player);
                            });
                        });
                    });
                }));
    }

    private static void creepersAvoidHer(GameTestHelper helper) {
        Creeper creeper = helper.spawn(EntityType.CREEPER, new Vec3(2.5, 1, 0.5));
        boolean avoids = creeper.goalSelector.getAvailableGoals().stream().anyMatch(goal -> goal.getGoal() instanceof LunaEntity.CreeperAvoidsLuna);
        creeper.discard();
        helper.assertTrue(avoids, "a new creeper gets a goal to avoid Luna");
        helper.succeed();
    }
}
