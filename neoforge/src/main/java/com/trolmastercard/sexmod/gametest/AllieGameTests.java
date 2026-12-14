package com.trolmastercard.sexmod.gametest;

import com.trolmastercard.sexmod.entity.Action;
import com.trolmastercard.sexmod.entity.AllieEntity;
import com.trolmastercard.sexmod.entity.GirlOption;
import com.trolmastercard.sexmod.entity.SceneInput;
import com.trolmastercard.sexmod.item.AlliesLampItem;
import com.trolmastercard.sexmod.registry.ModDataComponents;
import com.trolmastercard.sexmod.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.function.Supplier;

import static com.trolmastercard.sexmod.gametest.ModGameTests.await;
import static com.trolmastercard.sexmod.gametest.ModGameTests.done;
import static com.trolmastercard.sexmod.gametest.ModGameTests.player;
import static com.trolmastercard.sexmod.gametest.ModGameTests.test;

/** Allie's lamp and her request paths: the summon, the menu step, both wishes and both scenes. */
final class AllieGameTests {
    private AllieGameTests() {
    }

    static void addAll() {
        test("allie_lamp_summons_her", 300, AllieGameTests::lampSummonsHer);
        test("allie_lamp_limits", 40, AllieGameTests::lampLimits);
        test("allie_rich_wish", 260, AllieGameTests::richWish);
        test("allie_deepthroat", 400, AllieGameTests::deepthroat);
        test("allie_reverse_cowgirl", 400, AllieGameTests::reverseCowgirl);
        test("allie_leave_while_waiting", 200, AllieGameTests::leaveWhileWaiting);
        test("allie_sand_phobia", 300, AllieGameTests::sandPhobia);
    }

    private static ItemStack lamp(int uses) {
        ItemStack lamp = new ItemStack(ModItems.ALLIES_LAMP.get());
        lamp.set(ModDataComponents.LAMP_USES.get(), uses);
        return lamp;
    }

    private static boolean offers(AllieEntity allie, ServerPlayer player, String id) {
        return allie.options(player).stream().map(GirlOption::id).anyMatch(id::equals);
    }

    private static Supplier<String> state(GameTestHelper helper, AllieEntity allie) {
        return () -> allie.getCurrentAction() + " at " + helper.relativeVec(allie.position()) + ", scene " + allie.isInScene()
                + ", alive " + allie.isAlive();
    }

    /** Summons her for {@code player} with a lamp used {@code uses} times before, as the rub's end does. */
    private static AllieEntity summon(GameTestHelper helper, ServerPlayer player, int uses) {
        ItemStack lamp = lamp(uses);
        player.setItemInHand(InteractionHand.MAIN_HAND, lamp);
        lamp.finishUsingItem(helper.getLevel(), player);
        AllieEntity allie = AllieEntity.summonedFor(player);
        helper.assertTrue(allie != null, "the lamp summons her");
        helper.assertTrue(lamp.get(ModDataComponents.LAMP_USES.get()) == uses + 1, "and uses a wish");
        return allie;
    }

    /** Wait for the menu after the short (second or third wish) summon. */
    private static void afterSummon(GameTestHelper helper, AllieEntity allie, Runnable then) {
        await(helper, 140, "SUMMON_NORMAL_WAIT", state(helper, allie), () -> allie.getCurrentAction() == Action.SUMMON_NORMAL_WAIT, then);
    }

    private static void lampSummonsHer(GameTestHelper helper) {
        ServerPlayer player = player(helper, 0.0);
        ServerPlayer stranger = player(helper, 1.5);
        AllieEntity allie = summon(helper, player, 0);
        Vec3 spot = AllieEntity.summonSpot(player);
        helper.assertTrue(Math.abs(spot.distanceTo(player.position()) - AllieEntity.SUMMON_DISTANCE) < 0.01, "the spot is two blocks away");
        helper.assertTrue(allie.position().distanceTo(spot) < 0.01, "two blocks in front of the player, " + helper.relativeVec(allie.position()));
        helper.assertTrue(allie.isPartner(player) && allie.isFirstWish() && allie.getCurrentAction() == Action.SUMMON,
                "the long summon for the lamp's first wish, with the player");
        helper.assertTrue(allie.refusalFor(player) != null, "no choosing while she introduces herself");
        allie.handleActionRequest(player, AllieEntity.RICH);
        helper.assertTrue(allie.getCurrentAction() == Action.SUMMON, "an early wish is ignored");
        await(helper, 260, "SUMMON_WAIT", state(helper, allie), () -> allie.getCurrentAction() == Action.SUMMON_WAIT, () -> {
            helper.assertTrue(allie.refusalFor(player) == null, "now the player may wish");
            helper.assertTrue(offers(allie, player, AllieEntity.RICH) && offers(allie, player, AllieEntity.DEEPTHROAT)
                    && offers(allie, player, AllieEntity.REVERSE_COWGIRL), "three choices");
            helper.assertFalse(offers(allie, player, "followme"), "and no companion commands");
            helper.assertTrue(allie.refusalFor(stranger) != null && allie.options(stranger).isEmpty(), "others are refused");
            allie.handleActionRequest(stranger, AllieEntity.RICH);
            helper.assertTrue(allie.getCurrentAction() == Action.SUMMON_WAIT, "a stranger's wish is ignored");
            done(helper, player, stranger);
        });
    }

    private static void lampLimits(GameTestHelper helper) {
        ServerPlayer player = player(helper, 0.0);
        ItemStack empty = lamp(AlliesLampItem.WISHES);
        player.setItemInHand(InteractionHand.MAIN_HAND, empty);
        helper.assertTrue(empty.use(helper.getLevel(), player, InteractionHand.MAIN_HAND) == InteractionResult.FAIL, "no wishes left: no rub");
        helper.assertFalse(player.isUsingItem(), "and nothing is being rubbed");
        empty.finishUsingItem(helper.getLevel(), player);
        helper.assertTrue(AllieEntity.summonedFor(player) == null, "an empty lamp summons nobody");

        AllieEntity allie = summon(helper, player, 1);
        ItemStack second = lamp(0);
        player.setItemInHand(InteractionHand.MAIN_HAND, second);
        helper.assertTrue(second.use(helper.getLevel(), player, InteractionHand.MAIN_HAND) == InteractionResult.FAIL, "she is already here");
        second.finishUsingItem(helper.getLevel(), player);
        helper.assertTrue(second.getOrDefault(ModDataComponents.LAMP_USES.get(), 0) == 0, "no wish used for a second summon");
        helper.assertTrue(AllieEntity.summonedFor(player) == allie, "only one Allie per player");

        ItemStack fresh = lamp(0);
        player.setItemInHand(InteractionHand.MAIN_HAND, fresh);
        allie.discard();
        helper.assertTrue(fresh.use(helper.getLevel(), player, InteractionHand.MAIN_HAND) == InteractionResult.CONSUME && player.isUsingItem(),
                "a lamp with wishes starts the rub");
        helper.assertTrue(player.getTicksUsingItem() == 0 && fresh.getUseDuration(player) == AlliesLampItem.RUB_TICKS, "which takes 95 ticks");
        player.stopUsingItem();
        done(helper, player);
    }

    private static void richWish(GameTestHelper helper) {
        ServerPlayer player = player(helper, 0.0);
        AllieEntity allie = summon(helper, player, 1);
        helper.assertTrue(!allie.isFirstWish() && allie.getCurrentAction() == Action.SUMMON_NORMAL, "the short summon for later wishes");
        afterSummon(helper, allie, () -> {
            allie.handleActionRequest(player, AllieEntity.RICH);
            helper.assertTrue(allie.getCurrentAction() == Action.RICH_NORMAL, "the rich wish");
            await(helper, 30, "the riches", state(helper, allie), () -> !helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                    allie.getBoundingBox().inflate(2.0), item -> item.getItem().is(Items.DIAMOND)).isEmpty(), () -> {
                for (var item : new net.minecraft.world.item.Item[] {Items.DIAMOND, Items.GOLD_INGOT, Items.EMERALD}) {
                    int count = helper.getLevel().getEntitiesOfClass(ItemEntity.class, allie.getBoundingBox().inflate(2.0),
                            entity -> entity.getItem().is(item)).stream().mapToInt(entity -> entity.getItem().getCount()).sum();
                    helper.assertTrue(count >= 1 && count <= 2, "1-2 of " + item + ", got " + count);
                }
                await(helper, 120, "her to leave", state(helper, allie), () -> !allie.isAlive(), () -> {
                    helper.getLevel().getEntitiesOfClass(ItemEntity.class, allie.getBoundingBox().inflate(3.0)).forEach(ItemEntity::discard);
                    done(helper, player);
                });
            });
        });
    }

    private static void deepthroat(GameTestHelper helper) {
        ServerPlayer player = player(helper, 0.0);
        AllieEntity allie = summon(helper, player, 1);
        afterSummon(helper, allie, () -> {
            allie.handleActionRequest(player, AllieEntity.DEEPTHROAT);
            helper.assertTrue(allie.getCurrentAction() == Action.ALLIE_PREPARE_NORMAL, "she gets ready");
            await(helper, 40, "DEEPTHROAT_START", state(helper, allie), () -> allie.getCurrentAction() == Action.DEEPTHROAT_START, () ->
                    await(helper, 70, "DEEPTHROAT_SLOW", state(helper, allie), () -> allie.getCurrentAction() == Action.DEEPTHROAT_SLOW, () -> {
                        helper.runAfterDelay(80, () -> {
                            helper.assertTrue(allie.getCurrentAction() == Action.DEEPTHROAT_SLOW, "the slow loop waits for input");
                            allie.handleSceneInput(player, SceneInput.FASTER);
                            helper.assertTrue(allie.getCurrentAction() == Action.DEEPTHROAT_FAST, "sneak: fast");
                            allie.handleSceneInput(player, SceneInput.FINISH);
                            helper.assertTrue(allie.getCurrentAction() == Action.DEEPTHROAT_CUM, "jump: finish");
                            await(helper, 60, "her to leave", state(helper, allie), () -> !allie.isAlive(), () -> {
                                helper.assertFalse(allie.isInScene(), "the scene ended");
                                done(helper, player);
                            });
                        });
                    }));
        });
    }

    private static void reverseCowgirl(GameTestHelper helper) {
        ServerPlayer player = player(helper, 0.0);
        AllieEntity allie = summon(helper, player, 1);
        afterSummon(helper, allie, () -> {
            allie.handleActionRequest(player, AllieEntity.REVERSE_COWGIRL);
            await(helper, 40, "REVERSE_COWGIRL_START", state(helper, allie), () -> allie.getCurrentAction() == Action.REVERSE_COWGIRL_START, () ->
                    await(helper, 95, "REVERSE_COWGIRL_SLOW", state(helper, allie), () -> allie.getCurrentAction() == Action.REVERSE_COWGIRL_SLOW, () -> {
                        int variant = allie.getVariant();
                        int slow = allie.actionLength(Action.REVERSE_COWGIRL_SLOW).orElseThrow();
                        helper.runAfterDelay(slow + 2, () -> {
                            helper.assertTrue(allie.getCurrentAction() == Action.REVERSE_COWGIRL_SLOW, "the slow loop waits for input");
                            helper.assertTrue(allie.getVariant() != variant, "with a new variant each cycle");
                            allie.handleSceneInput(player, SceneInput.FASTER);
                            helper.assertTrue(allie.getCurrentAction() == Action.REVERSE_COWGIRL_FAST_START, "sneak: fast");
                            allie.handleSceneInput(player, SceneInput.FASTER);
                            await(helper, Action.REVERSE_COWGIRL_FAST_START.length + 2, "REVERSE_COWGIRL_FAST_CONTINUES", state(helper, allie),
                                    () -> allie.getCurrentAction() == Action.REVERSE_COWGIRL_FAST_CONTINUES, () -> {
                                // without more sneak she falls back to slow after one cycle
                                helper.runAfterDelay(Action.REVERSE_COWGIRL_FAST_CONTINUES.length + 2, () -> {
                                    helper.assertTrue(allie.getCurrentAction() == Action.REVERSE_COWGIRL_SLOW, "released: back to slow");
                                    allie.handleSceneInput(player, SceneInput.FINISH);
                                    helper.assertTrue(allie.getCurrentAction() == Action.REVERSE_COWGIRL_CUM, "jump: finish");
                                    allie.handleSceneInput(player, SceneInput.LEAVE);
                                    helper.runAfterDelay(2, () -> {
                                        helper.assertFalse(allie.isAlive(), "leaving ends it and she leaves");
                                        done(helper, player);
                                    });
                                });
                            });
                        });
                    }));
        });
    }

    private static void leaveWhileWaiting(GameTestHelper helper) {
        ServerPlayer player = player(helper, 0.0);
        AllieEntity allie = summon(helper, player, 2);
        afterSummon(helper, allie, () -> {
            helper.assertTrue(allie.getLampUses() == 3, "her last wish");
            allie.handleSceneInput(player, SceneInput.LEAVE);
            helper.runAfterDelay(2, () -> {
                helper.assertFalse(allie.isAlive(), "the player can send her away instead of wishing");
                done(helper, player);
            });
        });
    }

    private static void sandPhobia(GameTestHelper helper) {
        ServerPlayer player = player(helper, 0.0);
        helper.setBlock(new BlockPos(0, 0, 2), Blocks.SAND.defaultBlockState());
        AllieEntity allie = summon(helper, player, 0);
        helper.assertTrue(allie.getCurrentAction() == Action.SUMMON_SAND, "over sand she panics");
        helper.assertTrue(allie.options(player).isEmpty(), "and grants nothing");
        await(helper, 260, "her to leave", state(helper, allie), () -> !allie.isAlive(), () -> {
            helper.setBlock(new BlockPos(0, 0, 2), Blocks.AIR.defaultBlockState());
            done(helper, player);
        });
    }
}
