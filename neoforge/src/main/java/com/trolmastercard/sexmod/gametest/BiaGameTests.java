package com.trolmastercard.sexmod.gametest;

import com.trolmastercard.sexmod.entity.Action;
import com.trolmastercard.sexmod.entity.BiaEntity;
import com.trolmastercard.sexmod.entity.GirlOption;
import com.trolmastercard.sexmod.entity.SceneInput;
import com.trolmastercard.sexmod.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.function.Supplier;

import static com.trolmastercard.sexmod.gametest.ModGameTests.await;
import static com.trolmastercard.sexmod.gametest.ModGameTests.bed;
import static com.trolmastercard.sexmod.gametest.ModGameTests.done;
import static com.trolmastercard.sexmod.gametest.ModGameTests.doneWithBed;
import static com.trolmastercard.sexmod.gametest.ModGameTests.player;
import static com.trolmastercard.sexmod.gametest.ModGameTests.test;

/** Bia's request paths: the talk and its follow-up menu, both bed scenes, head pat, strip. */
final class BiaGameTests {
    private BiaGameTests() {
    }

    static void addAll() {
        test("bia_options_follow_outfit", 20, BiaGameTests::optionsFollowOutfit);
        test("bia_talk_opens_choice_for_partner_only", 200, BiaGameTests::talkOpensChoice);
        test("bia_head_pat", 200, BiaGameTests::headPat);
        test("bia_strip", 140, BiaGameTests::strip);
        test("bia_bed_scene_needs_a_bed", 200, BiaGameTests::needsABed);
        test("bia_anal_at_bed", 600, EllieGameTests.BEDS, BiaGameTests::analAtBed);
        test("bia_prone_doggy_at_bed", 600, EllieGameTests.BEDS, BiaGameTests::doggyAtBed);
    }

    private static BiaEntity bia(GameTestHelper helper, boolean ai) {
        BiaEntity bia = helper.spawn(ModEntities.BIA.get(), new Vec3(0.5, 1, 0.5));
        bia.setNoAi(!ai);
        return bia;
    }

    private static boolean offers(BiaEntity bia, ServerPlayer player, String id) {
        return bia.options(player).stream().map(GirlOption::id).anyMatch(id::equals);
    }

    private static Supplier<String> state(GameTestHelper helper, BiaEntity bia) {
        return () -> bia.getCurrentAction() + " at " + helper.relativeVec(bia.position()) + ", scene " + bia.isInScene();
    }

    private static void optionsFollowOutfit(GameTestHelper helper) {
        BiaEntity bia = bia(helper, false);
        ServerPlayer player = player(helper, 1.5);
        helper.assertTrue(offers(bia, player, BiaEntity.STRIP) && offers(bia, player, BiaEntity.TALK)
                && offers(bia, player, BiaEntity.HEAD_PAT), "dressed: strip, talk, head pat");
        helper.assertFalse(offers(bia, player, BiaEntity.ANAL) || offers(bia, player, BiaEntity.DOGGY),
                "the bed scenes are only offered after the talk");
        bia.handleActionRequest(player, BiaEntity.ANAL);
        helper.assertFalse(bia.isInScene() || bia.getCurrentAction() != Action.NULL, "asking for anal straight away is ignored");
        bia.setDressed(false);
        helper.assertTrue(offers(bia, player, BiaEntity.DRESS_UP) && !offers(bia, player, BiaEntity.STRIP), "nude: dress up");
        done(helper, player);
    }

    /** Talk, then the menu step: only the partner may choose, only then, and only anal or doggy. */
    private static void talkOpensChoice(GameTestHelper helper) {
        BiaEntity bia = bia(helper, false);
        ServerPlayer player = player(helper, 1.5);
        ServerPlayer stranger = player(helper, -1.5);
        bia.handleActionRequest(player, BiaEntity.TALK);
        helper.assertTrue(bia.getCurrentAction() == Action.TALK_HORNY && bia.isPartner(player), "talk starts TALK_HORNY");
        helper.assertTrue(bia.refusalFor(player) != null, "no choosing while she talks");
        bia.handleActionRequest(player, BiaEntity.DOGGY);
        helper.assertTrue(bia.getCurrentAction() == Action.TALK_HORNY, "an early choice is refused");
        await(helper, 80, "TALK_IDLE", state(helper, bia), () -> bia.getCurrentAction() == Action.TALK_IDLE, () -> {
            helper.assertTrue(bia.refusalFor(player) == null, "now the partner may choose");
            helper.assertTrue(offers(bia, player, BiaEntity.ANAL) && offers(bia, player, BiaEntity.DOGGY), "anal or doggy");
            helper.assertFalse(offers(bia, player, BiaEntity.TALK) || offers(bia, player, "followme"), "and nothing else");
            helper.assertTrue(bia.refusalFor(stranger) != null && bia.options(stranger).isEmpty(), "others are refused");
            bia.handleActionRequest(stranger, BiaEntity.ANAL);
            helper.assertTrue(bia.getCurrentAction() == Action.TALK_IDLE, "a stranger's choice is ignored");
            bia.handleActionRequest(player, BiaEntity.TALK);
            helper.assertTrue(bia.getCurrentAction() == Action.TALK_IDLE, "an option not on offer is ignored");
            bia.handleSceneInput(player, SceneInput.LEAVE);
            helper.assertFalse(bia.isInScene(), "the partner can leave instead of choosing");
            done(helper, player, stranger);
        });
    }

    private static void headPat(GameTestHelper helper) {
        BiaEntity bia = bia(helper, false);
        ServerPlayer player = player(helper, 1.5);
        bia.handleActionRequest(player, BiaEntity.HEAD_PAT);
        helper.assertTrue(bia.getCurrentAction() == Action.HEAD_PAT && bia.isPartner(player), "head pat is a scene with the player");
        await(helper, 170, "the head pat to end", state(helper, bia), () -> !bia.isInScene(), () -> {
            helper.assertTrue(bia.getCurrentAction() == Action.NULL, "headpatDone ends it");
            helper.assertTrue(bia.isDressed(), "she stays dressed");
            done(helper, player);
        });
    }

    private static void strip(GameTestHelper helper) {
        BiaEntity bia = bia(helper, false);
        ServerPlayer player = player(helper, 1.5);
        bia.handleActionRequest(player, BiaEntity.STRIP);
        helper.assertTrue(bia.getCurrentAction() == Action.STRIP && !bia.isInScene(), "strip needs no partner");
        await(helper, 120, "the strip to end", state(helper, bia), () -> bia.getCurrentAction() == Action.NULL, () -> {
            helper.assertFalse(bia.isDressed(), "becomeNude undresses her");
            done(helper, player);
        });
    }

    /** Talk, choose anal and keep going: she answers, then finds no bed and ends the scene. */
    private static void needsABed(GameTestHelper helper) {
        BiaEntity bia = bia(helper, false);
        bia.setNoGravity(true);
        Vec3 high = helper.absoluteVec(new Vec3(0.5, 61, 0.5));
        bia.teleportTo(high.x, high.y, high.z);
        ServerPlayer player = player(helper, 1.5);
        player.teleportTo(high.x + 1.5, high.y, high.z);
        bia.handleActionRequest(player, BiaEntity.TALK);
        await(helper, 80, "TALK_IDLE", state(helper, bia), () -> bia.getCurrentAction() == Action.TALK_IDLE, () -> {
            bia.handleActionRequest(player, BiaEntity.ANAL);
            helper.assertTrue(bia.getCurrentAction() == Action.TALK_RESPONSE, "she answers first");
            await(helper, 90, "the scene to end", state(helper, bia), () -> !bia.isInScene(), () -> {
                helper.assertFalse(bia.isWalkingToBed(), "no bed: she goes nowhere");
                helper.assertTrue(bia.getCurrentAction() == Action.NULL, "and starts nothing");
                done(helper, player);
            });
        });
    }

    /** Talk and choose {@code option}, then wait for her to get ready at the bed. */
    private static void toBed(GameTestHelper helper, BiaEntity bia, ServerPlayer player, String option, Action ready, Runnable then) {
        bia.handleActionRequest(player, BiaEntity.TALK);
        await(helper, 80, "TALK_IDLE", state(helper, bia), () -> bia.getCurrentAction() == Action.TALK_IDLE, () -> {
            bia.handleActionRequest(player, option);
            await(helper, 90, "the walk to the bed", state(helper, bia), bia::isWalkingToBed, () ->
                    await(helper, 350, ready.toString(), state(helper, bia), () -> bia.getCurrentAction() == ready, then));
        });
    }

    private static void analAtBed(GameTestHelper helper) {
        bed(helper, new BlockPos(1, 1, 4));
        BiaEntity bia = bia(helper, true);
        ServerPlayer player = player(helper, 3.0);
        toBed(helper, bia, player, BiaEntity.ANAL, Action.ANAL_WAIT, () -> {
            Vec3 spot = helper.absoluteVec(new Vec3(1.5, 1, 3.5));
            helper.assertTrue(bia.position().distanceTo(spot) < 0.01, "at the edge of the bed, " + helper.relativeVec(bia.position()));
            helper.assertTrue(Math.abs(bia.getYRot()) < 0.01F, "facing the bed (yaw " + bia.getYRot() + ")");
            helper.assertFalse(bia.isDressed(), "she undressed on arrival");
            Vec3 close = helper.absoluteVec(new Vec3(1.5, 1, 2.9));
            player.teleportTo(close.x, close.y, close.z);
            helper.runAfterDelay(BiaEntity.JOIN_DELAY - 4, () -> {
                helper.assertTrue(bia.getCurrentAction() == Action.ANAL_WAIT, "the partner has to stay close for a moment");
                await(helper, 10, "ANAL_START", state(helper, bia), () -> bia.getCurrentAction() == Action.ANAL_START, () ->
                        await(helper, 70, "ANAL_SLOW", state(helper, bia), () -> bia.getCurrentAction() == Action.ANAL_SLOW, () -> {
                            bia.handleSceneInput(player, SceneInput.FASTER);
                            helper.assertTrue(bia.getCurrentAction() == Action.ANAL_FAST, "sneak: fast");
                            bia.handleSceneInput(player, SceneInput.FINISH);
                            helper.assertTrue(bia.getCurrentAction() == Action.ANAL_CUM, "jump: finish");
                            await(helper, 90, "the end", state(helper, bia), () -> !bia.isInScene(), () -> {
                                helper.assertFalse(bia.noPhysics || bia.isNoGravity(), "physics restored");
                                doneWithBed(helper, player);
                            });
                        }));
            });
        });
    }

    private static void doggyAtBed(GameTestHelper helper) {
        bed(helper, new BlockPos(1, 1, 4));
        BiaEntity bia = bia(helper, true);
        ServerPlayer player = player(helper, 3.0);
        toBed(helper, bia, player, BiaEntity.DOGGY, Action.SITDOWNIDLE, () -> {
            helper.assertTrue(bia.isDressed(), "still dressed while she waits");
            Vec3 close = helper.absoluteVec(new Vec3(1.5, 1, 2.9));
            player.teleportTo(close.x, close.y, close.z);
            await(helper, BiaEntity.JOIN_DELAY + 4, "PRONE_DOGGY_INTRO", state(helper, bia),
                    () -> bia.getCurrentAction() == Action.PRONE_DOGGY_INTRO, () -> {
                helper.assertFalse(bia.isDressed(), "she undresses for it");
                Vec3 onBed = helper.absoluteVec(new Vec3(1.5, 1, 4.5));
                helper.assertTrue(bia.position().distanceTo(onBed) < 0.01, "she lies on the bed, " + helper.relativeVec(bia.position()));
                helper.runAfterDelay(40, () -> {
                    helper.assertTrue(bia.getCurrentAction() == Action.PRONE_DOGGY_INTRO, "the intro waits for the partner");
                    bia.handleSceneInput(player, SceneInput.FINISH);
                    helper.assertTrue(bia.getCurrentAction() == Action.PRONE_DOGGY_INTRO, "no finishing yet");
                    bia.handleSceneInput(player, SceneInput.FASTER);
                    helper.assertTrue(bia.getCurrentAction() == Action.PRONE_DOGGY_INSERT, "sneak: insert");
                    helper.runAfterDelay(Action.PRONE_DOGGY_INSERT.length + 1, () -> {
                        helper.assertTrue(bia.getCurrentAction() == Action.PRONE_DOGGY_SOFT, "then soft");
                        int variant = bia.getVariant();
                        bia.handleSceneInput(player, SceneInput.FASTER);
                        helper.runAfterDelay(1, () -> {
                            helper.assertTrue(bia.getCurrentAction() == Action.PRONE_DOGGY_HARD, "sneak: hard");
                            helper.assertTrue(bia.getVariant() != variant, "a new hard variant");
                            bia.handleSceneInput(player, SceneInput.FINISH);
                            helper.assertTrue(bia.getCurrentAction() == Action.PRONE_DOGGY_CUM, "jump: finish");
                            bia.handleSceneInput(player, SceneInput.LEAVE);
                            helper.assertFalse(bia.isInScene() || bia.noPhysics, "leave ends it and restores physics");
                            doneWithBed(helper, player);
                        });
                    });
                });
            });
        });
    }
}
