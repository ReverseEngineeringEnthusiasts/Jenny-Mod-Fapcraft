package com.trolmastercard.sexmod.gametest;

import com.trolmastercard.sexmod.entity.Action;
import com.trolmastercard.sexmod.entity.GirlOption;
import com.trolmastercard.sexmod.entity.SceneInput;
import com.trolmastercard.sexmod.entity.SlimeGirlEntity;
import com.trolmastercard.sexmod.registry.ModEntities;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.function.Supplier;

import static com.trolmastercard.sexmod.gametest.ModGameTests.await;
import static com.trolmastercard.sexmod.gametest.ModGameTests.done;
import static com.trolmastercard.sexmod.gametest.ModGameTests.player;
import static com.trolmastercard.sexmod.gametest.ModGameTests.test;

/** The slime girl's request paths: her scenes start from the menu only. */
final class SlimeGirlGameTests {
    private SlimeGirlGameTests() {
    }

    static void addAll() {
        test("slime_girl_hops", 900, "slime_girl_hops", SlimeGirlGameTests::hops);
        test("slime_options_and_no_companion", 20, SlimeGirlGameTests::options);
        test("slime_nothing_starts_by_walking_close", 60, SlimeGirlGameTests::nothingByProximity);
        test("slime_blowjob_runs_on_server", 400, SlimeGirlGameTests::blowjob);
        test("slime_doggy_waits_for_partner", 300, SlimeGirlGameTests::doggy);
        test("slime_strip_and_dress_up", 200, SlimeGirlGameTests::stripAndDressUp);
    }

    private static SlimeGirlEntity slime(GameTestHelper helper) {
        SlimeGirlEntity slime = helper.spawn(ModEntities.SLIME_GIRL.get(), new Vec3(0.5, 1, 0.5));
        slime.setNoAi(true);
        return slime;
    }

    private static boolean offers(SlimeGirlEntity slime, ServerPlayer player, String id) {
        return slime.options(player).stream().map(GirlOption::id).anyMatch(id::equals);
    }

    private static Supplier<String> state(SlimeGirlEntity slime) {
        return () -> slime.getCurrentAction() + ", scene " + slime.isInScene() + ", dressed " + slime.isDressed();
    }

    private static void options(GameTestHelper helper) {
        SlimeGirlEntity slime = slime(helper);
        ServerPlayer player = player(helper, 1.5);
        helper.assertTrue(offers(slime, player, SlimeGirlEntity.BLOWJOB) && offers(slime, player, SlimeGirlEntity.DOGGY)
                && offers(slime, player, SlimeGirlEntity.STRIP), "blowjob, doggy, strip");
        helper.assertFalse(offers(slime, player, "followme") || offers(slime, player, "equipment"), "no companion commands");
        slime.handleActionRequest(player, "followme");
        helper.assertTrue(slime.getMaster() == null, "follow me is not on offer");
        slime.setDressed(false);
        helper.assertTrue(offers(slime, player, SlimeGirlEntity.DRESS_UP) && !offers(slime, player, SlimeGirlEntity.STRIP), "nude: dress up");
        done(helper, player);
    }

    /** 1.12.2 locked a player who came within a block into a scene; the port does not. */
    private static void nothingByProximity(GameTestHelper helper) {
        SlimeGirlEntity slime = helper.spawn(ModEntities.SLIME_GIRL.get(), new Vec3(0.5, 1, 0.5));
        ServerPlayer player = player(helper, 0.5);
        helper.runAfterDelay(40, () -> {
            helper.assertFalse(slime.isInScene(), "standing next to her starts nothing");
            helper.assertTrue(slime.getCurrentAction() == Action.NULL, "she does nothing on her own");
            done(helper, player);
        });
    }

    private static void blowjob(GameTestHelper helper) {
        SlimeGirlEntity slime = slime(helper);
        ServerPlayer player = player(helper, 1.5);
        ServerPlayer stranger = player(helper, -1.5);
        slime.handleActionRequest(player, SlimeGirlEntity.BLOWJOB);
        helper.assertTrue(slime.getCurrentAction() == Action.UNDRESS && slime.isPartner(player), "dressed: she undresses first");
        await(helper, 40, "SUCKBLOWJOB", state(slime), () -> slime.getCurrentAction() == Action.SUCKBLOWJOB, () -> {
            helper.assertFalse(slime.isDressed(), "undressed");
            slime.handleSceneInput(stranger, SceneInput.FINISH);
            helper.assertTrue(slime.getCurrentAction() == Action.SUCKBLOWJOB, "strangers cannot drive it");
            slime.handleSceneInput(player, SceneInput.FASTER);
            helper.assertTrue(slime.getCurrentAction() == Action.THRUSTBLOWJOB, "sneak: thrust");
            await(helper, 60, "back to suck", state(slime), () -> slime.getCurrentAction() == Action.SUCKBLOWJOB, () -> {
                slime.handleSceneInput(player, SceneInput.FINISH);
                helper.assertTrue(slime.getCurrentAction() == Action.CUMBLOWJOB, "jump: finish");
                await(helper, 230, "the end", state(slime), () -> !slime.isInScene(), () -> {
                    helper.assertTrue(slime.getCurrentAction() == Action.NULL, "bjcDone ends it");
                    done(helper, player, stranger);
                });
            });
        });
    }

    private static void doggy(GameTestHelper helper) {
        SlimeGirlEntity slime = slime(helper);
        slime.setDressed(false);
        ServerPlayer player = player(helper, 3.0);
        slime.handleActionRequest(player, SlimeGirlEntity.DOGGY);
        helper.assertTrue(slime.getCurrentAction() == Action.STARTDOGGY, "nude: straight onto her slime bed");
        await(helper, 40, "WAITDOGGY", state(slime), () -> slime.getCurrentAction() == Action.WAITDOGGY, () ->
                helper.runAfterDelay(20, () -> {
                    helper.assertTrue(slime.getCurrentAction() == Action.WAITDOGGY, "she waits while the partner keeps away");
                    Vec3 close = helper.absoluteVec(new Vec3(0.5, 1, 1.2));
                    player.teleportTo(close.x, close.y, close.z);
                    await(helper, 3, "DOGGYSTART", state(slime), () -> slime.getCurrentAction() == Action.DOGGYSTART, () -> {
                        slime.handleSceneInput(player, SceneInput.FINISH);
                        helper.assertTrue(slime.getCurrentAction() == Action.DOGGYSTART, "no finishing during the start");
                        await(helper, 200, "DOGGYSLOW", state(slime), () -> slime.getCurrentAction() == Action.DOGGYSLOW, () -> {
                            slime.handleSceneInput(player, SceneInput.FASTER);
                            helper.assertTrue(slime.getCurrentAction() == Action.DOGGYFAST, "sneak: fast");
                            slime.handleSceneInput(player, SceneInput.FINISH);
                            helper.assertTrue(slime.getCurrentAction() == Action.DOGGYCUM, "jump: finish");
                            slime.handleSceneInput(player, SceneInput.LEAVE);
                            helper.assertFalse(slime.isInScene(), "the partner can leave");
                            done(helper, player);
                        });
                    });
                }));
    }

    private static void stripAndDressUp(GameTestHelper helper) {
        SlimeGirlEntity slime = slime(helper);
        ServerPlayer player = player(helper, 1.5);
        slime.handleActionRequest(player, SlimeGirlEntity.STRIP);
        helper.assertTrue(slime.getCurrentAction() == Action.STRIP && !slime.isInScene(), "strip needs no partner");
        await(helper, 120, "the strip to end", state(slime), () -> slime.getCurrentAction() == Action.NULL, () -> {
            helper.assertFalse(slime.isDressed(), "becomeNude");
            slime.handleActionRequest(player, SlimeGirlEntity.DRESS_UP);
            helper.assertTrue(slime.getCurrentAction() == Action.DRESS, "dress up");
            await(helper, 40, "the dress to end", state(slime), () -> slime.getCurrentAction() == Action.NULL, () -> {
                helper.assertTrue(slime.isDressed(), "dressed again");
                done(helper, player);
            });
        });
    }

    private static void hops(GameTestHelper helper) {
        for (int x = -9; x <= 9; x++) {
            for (int z = -9; z <= 9; z++) {
                helper.setBlock(new net.minecraft.core.BlockPos(x, 0, z), net.minecraft.world.level.block.Blocks.STONE);
            }
        }
        SlimeGirlEntity slime = helper.spawn(ModEntities.SLIME_GIRL.get(), new net.minecraft.world.phys.Vec3(2.5, 1, 2.5));
        net.minecraft.world.phys.Vec3 start = slime.position();
        ModGameTests.await(helper, 800, "a hop", () -> "variant " + slime.getVariant(), () -> !slime.onGround() && slime.getVariant() == 2, () ->
                ModGameTests.await(helper, 60, "her landing", () -> "at " + helper.relativeVec(slime.position()), () -> slime.onGround() && slime.getVariant() == 3, () -> {
                    double distance = slime.position().distanceTo(start);
                    helper.assertTrue(distance > 1.5 && distance < 8.0, "a hop goes some blocks, not " + distance);
                    slime.discard();
                    helper.succeed();
                }));
    }
}
