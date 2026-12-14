package com.trolmastercard.sexmod.gametest;

import com.trolmastercard.sexmod.entity.Action;
import com.trolmastercard.sexmod.entity.JennyEntity;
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

/** Jenny's doggy scene: after the payment she walks to a bed, and it starts once the partner joins. */
final class JennyGameTests {
    private JennyGameTests() {
    }

    static void addAll() {
        test("jenny_doggy_needs_a_bed", 300, JennyGameTests::doggyNeedsABed);
        test("jenny_doggy_at_bed", 1400, EllieGameTests.BEDS, JennyGameTests::doggyAtBed);
    }

    private static Supplier<String> state(GameTestHelper helper, JennyEntity jenny) {
        return () -> jenny.getCurrentAction() + " at " + helper.relativeVec(jenny.position()) + ", scene " + jenny.isInScene();
    }

    /** No bed in range: after the payment she says so and the scene ends where it is. */
    private static void doggyNeedsABed(GameTestHelper helper) {
        JennyEntity jenny = helper.spawn(ModEntities.JENNY.get(), new Vec3(0.5, 1, 0.5));
        jenny.setNoAi(true);
        jenny.setNoGravity(true);
        Vec3 high = helper.absoluteVec(new Vec3(0.5, 61, 0.5));
        jenny.teleportTo(high.x, high.y, high.z);
        ServerPlayer player = player(helper, 1.5);
        player.teleportTo(high.x + 1.5, high.y, high.z);
        jenny.handleActionRequest(player, "doggy");
        helper.assertTrue(jenny.getCurrentAction() == Action.PAYMENT, "payment first");
        await(helper, 260, "the scene to end", state(helper, jenny), () -> !jenny.isInScene(), () -> {
            helper.assertFalse(jenny.isWalkingToBed(), "no bed: she goes nowhere");
            helper.assertTrue(jenny.getCurrentAction() == Action.NULL, "and does not start doggy on the spot");
            done(helper, player);
        });
    }

    private static void doggyAtBed(GameTestHelper helper) {
        bed(helper, new BlockPos(1, 1, 4));
        JennyEntity jenny = helper.spawn(ModEntities.JENNY.get(), new Vec3(0.5, 1, 0.5));
        ServerPlayer player = player(helper, 3.0);
        jenny.handleActionRequest(player, "doggy");
        await(helper, 260, "the walk to the bed", state(helper, jenny), jenny::isWalkingToBed, () ->
                await(helper, 350, "STARTDOGGY", state(helper, jenny), () -> jenny.getCurrentAction() == Action.STARTDOGGY, () -> {
                    Vec3 spot = helper.absoluteVec(new Vec3(1.5, 1, 3.5));
                    helper.assertTrue(jenny.position().distanceTo(spot) < 0.01, "at the edge of the bed, " + helper.relativeVec(jenny.position()));
                    helper.assertTrue(Math.abs(jenny.getYRot()) < 0.01F, "facing the bed (yaw " + jenny.getYRot() + ")");
                    helper.runAfterDelay(2, () -> helper.assertFalse(jenny.isDressed(), "she undresses as she climbs on"));
                    await(helper, 400, "WAITDOGGY", state(helper, jenny), () -> jenny.getCurrentAction() == Action.WAITDOGGY, () -> {
                        jenny.handleSceneInput(player, SceneInput.FASTER);
                        jenny.handleSceneInput(player, SceneInput.FINISH);
                        helper.assertTrue(jenny.getCurrentAction() == Action.WAITDOGGY, "inputs do not start it while the partner keeps away");
                        Vec3 close = helper.absoluteVec(new Vec3(1.5, 1, 2.8));
                        player.teleportTo(close.x, close.y, close.z);
                        await(helper, 5, "DOGGYSTART", state(helper, jenny), () -> jenny.getCurrentAction() == Action.DOGGYSTART, () -> {
                            helper.assertTrue(Math.abs(player.getXRot() - 60.0F) < 0.01F, "the partner looks down at her");
                            jenny.handleSceneInput(player, SceneInput.LEAVE);
                            helper.assertFalse(jenny.isInScene() || jenny.noPhysics || jenny.isNoGravity(), "leave ends it and restores physics");
                            doneWithBed(helper, player);
                        });
                    });
                }));
    }
}
