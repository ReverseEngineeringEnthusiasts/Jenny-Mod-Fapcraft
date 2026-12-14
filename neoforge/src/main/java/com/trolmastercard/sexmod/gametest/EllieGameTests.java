package com.trolmastercard.sexmod.gametest;

import com.trolmastercard.sexmod.entity.Action;
import com.trolmastercard.sexmod.entity.EllieEntity;
import com.trolmastercard.sexmod.entity.GirlOption;
import com.trolmastercard.sexmod.entity.SceneInput;
import com.trolmastercard.sexmod.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;

import static com.trolmastercard.sexmod.gametest.ModGameTests.done;
import static com.trolmastercard.sexmod.gametest.ModGameTests.player;
import static com.trolmastercard.sexmod.gametest.ModGameTests.test;

/** Ellie's request paths: carry, the bed scenes with the walk to the bed, dress up, refusals. */
final class EllieGameTests {
    static final String BEDS = "beds";

    private EllieGameTests() {
    }

    static void addAll() {
        test("ellie_options_follow_outfit", 20, EllieGameTests::optionsFollowOutfit);
        test("ellie_face_fuck_runs_on_server", 400, EllieGameTests::faceFuckRunsOnServer);
        test("ellie_partner_cannot_start_another_scene", 20, EllieGameTests::partnerCannotStartAnotherScene);
        test("ellie_dressup", 140, EllieGameTests::dressUp);
        test("ellie_bed_scene_needs_a_bed", 20, EllieGameTests::bedSceneNeedsABed);
        // Beds reach 22 blocks: keep these away from the no-bed test (a batch of their own) and
        // clear them when done.
        test("ellie_cowgirl_walks_to_bed", 300, BEDS, h -> bedScene(h, EllieEntity.COWGIRL, Action.COWGIRLSTART));
        test("ellie_missionary_walks_to_bed", 300, BEDS, h -> bedScene(h, EllieEntity.MISSIONARY, Action.MISSIONARY_START));
        test("ellie_bed_scene_ends_if_partner_leaves", 60, BEDS, EllieGameTests::bedSceneEndsIfPartnerLeaves);
    }

    private static EllieEntity ellie(GameTestHelper helper, boolean ai) {
        EllieEntity ellie = helper.spawn(ModEntities.ELLIE.get(), new Vec3(0.5, 1, 0.5));
        ellie.setNoAi(!ai);
        return ellie;
    }

    private static boolean offers(EllieEntity ellie, ServerPlayer player, String id) {
        return ellie.options(player).stream().map(GirlOption::id).anyMatch(id::equals);
    }

    /**
     * A bed with its foot at {@code foot} and its head one block south, on a stone floor. The
     * test structure is a single block with nothing around it, so walking needs a floor.
     */
    private static void bed(GameTestHelper helper, BlockPos foot) {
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
    private static void doneWithBed(GameTestHelper helper, ServerPlayer... players) {
        for (int x = -2; x <= 5; x++) {
            for (int z = -2; z <= 8; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.AIR.defaultBlockState());
                helper.setBlock(new BlockPos(x, 0, z), Blocks.AIR.defaultBlockState());
            }
        }
        done(helper, players);
    }

    private static void optionsFollowOutfit(GameTestHelper helper) {
        EllieEntity ellie = ellie(helper, false);
        ServerPlayer player = player(helper, 1.5);
        helper.assertTrue(offers(ellie, player, EllieEntity.FACE_FUCK), "dressed: face fuck");
        helper.assertTrue(offers(ellie, player, EllieEntity.COWGIRL) && offers(ellie, player, EllieEntity.MISSIONARY), "bed scenes");
        helper.assertFalse(offers(ellie, player, EllieEntity.DRESS_UP), "no dress up while dressed");
        ellie.setDressed(false);
        helper.assertTrue(offers(ellie, player, EllieEntity.DRESS_UP), "nude: dress up");
        helper.assertFalse(offers(ellie, player, EllieEntity.FACE_FUCK), "1.12.2: face fuck only while dressed");
        ellie.handleActionRequest(player, EllieEntity.FACE_FUCK);
        helper.assertFalse(ellie.isInScene(), "an option she does not offer is ignored");
        done(helper, player);
    }

    private static void faceFuckRunsOnServer(GameTestHelper helper) {
        EllieEntity ellie = ellie(helper, false);
        ServerPlayer player = player(helper, 1.5);
        ServerPlayer stranger = player(helper, -1.5);
        ellie.handleActionRequest(player, EllieEntity.FACE_FUCK);
        helper.assertTrue(ellie.getCurrentAction() == Action.CARRY_INTRO, "face fuck starts the carry intro");
        helper.assertTrue(ellie.isPartner(player), "the requester is her partner");
        ellie.handleSceneInput(stranger, SceneInput.FINISH);
        ellie.handleSceneInput(stranger, SceneInput.LEAVE);
        helper.assertTrue(ellie.getCurrentAction() == Action.CARRY_INTRO && ellie.isPartner(player), "strangers cannot drive or end it");
        ellie.handleSceneInput(player, SceneInput.FINISH);
        helper.assertTrue(ellie.getCurrentAction() == Action.CARRY_INTRO, "no finishing during the intro");

        helper.runAfterDelay(Action.CARRY_INTRO.length + 2, () -> {
            helper.assertTrue(ellie.getCurrentAction() == Action.CARRY_SLOW, "the intro (191 ticks) leads into the slow loop");
            int variant = ellie.getVariant();
            helper.runAfterDelay(70, () -> {
                helper.assertTrue(ellie.getCurrentAction() == Action.CARRY_SLOW, "the slow loop waits for input");
                helper.assertTrue(ellie.getVariant() != variant, "carry_slowDone re-rolls the variant (variant "
                        + variant + " -> " + ellie.getVariant() + ")");
                ellie.handleSceneInput(player, SceneInput.FASTER);
                helper.assertTrue(ellie.getCurrentAction() == Action.CARRY_FAST, "sneak: fast loop");
                ellie.handleSceneInput(player, SceneInput.FINISH);
                helper.assertTrue(ellie.getCurrentAction() == Action.CARRY_CUM, "jump: finish");
                helper.runAfterDelay(80, () -> {
                    helper.assertFalse(ellie.isInScene(), "carry_cumDone ends the scene");
                    helper.assertTrue(ellie.getCurrentAction() == Action.NULL, "and she is idle again");
                    done(helper, player, stranger);
                });
            });
        });
    }

    private static void partnerCannotStartAnotherScene(GameTestHelper helper) {
        EllieEntity ellie = ellie(helper, false);
        ServerPlayer player = player(helper, 1.5);
        ellie.handleActionRequest(player, EllieEntity.FACE_FUCK);
        ellie.handleActionRequest(player, EllieEntity.COWGIRL);
        ellie.handleActionRequest(player, EllieEntity.FACE_FUCK);
        helper.assertTrue(ellie.getCurrentAction() == Action.CARRY_INTRO, "requests during a scene are refused, even the partner's");
        helper.assertTrue(ellie.refusalFor(player) != null, "and the partner is told she is busy");
        ellie.handleSceneInput(player, SceneInput.LEAVE);
        helper.assertFalse(ellie.isInScene(), "the partner can leave at any time");
        done(helper, player);
    }

    private static void dressUp(GameTestHelper helper) {
        EllieEntity ellie = ellie(helper, false);
        ellie.setDressed(false);
        ServerPlayer player = player(helper, 1.5);
        ellie.handleActionRequest(player, EllieEntity.DRESS_UP);
        helper.assertTrue(ellie.getCurrentAction() == Action.STRIP, "dress up plays the strip animation");
        helper.assertFalse(ellie.isInScene(), "dress up needs no partner");
        helper.runAfterDelay(110, () -> {
            helper.assertTrue(ellie.isDressed(), "becomeNude dresses her");
            helper.assertTrue(ellie.getCurrentAction() == Action.NULL, "stripDone ends it");
            done(helper, player);
        });
    }

    private static void bedSceneNeedsABed(GameTestHelper helper) {
        // 60 blocks up, out of the search's height range, so beds of other tests cannot count
        EllieEntity ellie = ellie(helper, false);
        ellie.setNoGravity(true);
        Vec3 high = helper.absoluteVec(new Vec3(0.5, 61, 0.5));
        ellie.teleportTo(high.x, high.y, high.z);
        ServerPlayer player = player(helper, 1.5);
        player.teleportTo(high.x + 1.5, high.y, high.z);
        ellie.handleActionRequest(player, EllieEntity.COWGIRL);
        helper.assertFalse(ellie.isInScene(), "no bed in range: no scene");
        helper.assertFalse(ellie.isWalkingToBed(), "and she goes nowhere");
        helper.assertTrue(ellie.getCurrentAction() == Action.NULL, "and starts nothing");
        done(helper, player);
    }

    /**
     * She walks to the bed with her partner, sits down, waits while the partner keeps their
     * distance, and starts only once the partner comes close. LEAVE then restores her physics.
     */
    private static void bedScene(GameTestHelper helper, String option, Action start) {
        bed(helper, new BlockPos(1, 1, 4));
        EllieEntity ellie = ellie(helper, true);
        ServerPlayer player = player(helper, 3.0);
        ellie.handleActionRequest(player, option);
        helper.assertTrue(ellie.isInScene() && ellie.isWalkingToBed(), "she leads her partner to the bed");
        helper.assertTrue(ellie.getCurrentAction() == Action.NULL, "walking, not acting");

        helper.runAfterDelay(200, () -> {
            helper.assertFalse(ellie.isWalkingToBed(), "she reached the bed (at " + helper.relativeVec(ellie.position()) + ", ticks " + ellie.tickCount + ", partner at " + helper.relativeVec(player.position()) + ")");
            helper.assertTrue(ellie.getCurrentAction() == Action.SITDOWNIDLE, "sat down and waits (" + ellie.getCurrentAction() + ")");
            Vec3 spot = helper.absoluteVec(new Vec3(1.5, 1, 3.82));
            helper.assertTrue(ellie.position().distanceTo(spot) < 0.01, "at the end of the bed, " + helper.relativeVec(ellie.position()));
            helper.assertTrue(Math.abs(ellie.getYRot()) < 0.01F, "facing along the bed (yaw " + ellie.getYRot() + ")");
            helper.assertTrue(ellie.isDressed(), "still dressed while she waits");

            Vec3 close = helper.absoluteVec(new Vec3(1.5, 1, 2.9));
            player.teleportTo(close.x, close.y, close.z);
            helper.runAfterDelay(2, () -> {
                helper.assertTrue(ellie.getCurrentAction() == start, "the partner coming close starts " + start);
                helper.assertFalse(ellie.isDressed(), "she undresses for it");
                ellie.handleSceneInput(player, SceneInput.LEAVE);
                helper.assertFalse(ellie.isInScene(), "the partner can leave");
                helper.assertFalse(ellie.noPhysics || ellie.isNoGravity(), "leaving restores her physics");
                doneWithBed(helper, player);
            });
        });
    }

    private static void bedSceneEndsIfPartnerLeaves(GameTestHelper helper) {
        bed(helper, new BlockPos(1, 1, 4));
        EllieEntity ellie = ellie(helper, true);
        ServerPlayer player = player(helper, 1.5);
        ellie.handleActionRequest(player, EllieEntity.MISSIONARY);
        helper.assertTrue(ellie.isWalkingToBed(), "she sets off");
        ellie.handleSceneInput(player, SceneInput.LEAVE);
        helper.assertFalse(ellie.isInScene() || ellie.isWalkingToBed(), "LEAVE also works on the way");
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(ellie.getCurrentAction() == Action.NULL, "she never sits down");
            doneWithBed(helper, player);
        });
    }
}
