package com.trolmastercard.sexmod.gametest;

import com.trolmastercard.sexmod.entity.Action;
import com.trolmastercard.sexmod.entity.BeeGirlEntity;
import com.trolmastercard.sexmod.entity.GirlOption;
import com.trolmastercard.sexmod.entity.SceneInput;
import com.trolmastercard.sexmod.registry.ModEntities;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.phys.Vec3;

import java.util.function.Supplier;

import static com.trolmastercard.sexmod.gametest.ModGameTests.await;
import static com.trolmastercard.sexmod.gametest.ModGameTests.done;
import static com.trolmastercard.sexmod.gametest.ModGameTests.player;
import static com.trolmastercard.sexmod.gametest.ModGameTests.test;

/** The bee girl's request paths: the scene from her menu only, taming, the chest. */
final class BeeGirlGameTests {
    private BeeGirlGameTests() {
    }

    static void addAll() {
        test("bee_options_follow_taming", 20, BeeGirlGameTests::options);
        test("bee_interest_starts_nothing", 80, BeeGirlGameTests::interestStartsNothing);
        test("bee_scene_runs_on_server", 400, BeeGirlGameTests::scene);
        test("bee_chest_for_master_only", 20, BeeGirlGameTests::chest);
    }

    private static BeeGirlEntity bee(GameTestHelper helper, boolean ai) {
        BeeGirlEntity bee = helper.spawn(ModEntities.BEE.get(), new Vec3(0.5, 1, 0.5));
        bee.setNoAi(!ai);
        return bee;
    }

    private static boolean offers(BeeGirlEntity bee, ServerPlayer player, String id) {
        return bee.options(player).stream().map(GirlOption::id).anyMatch(id::equals);
    }

    private static Supplier<String> state(BeeGirlEntity bee) {
        return () -> bee.getCurrentAction() + ", scene " + bee.isInScene();
    }

    private static void options(GameTestHelper helper) {
        BeeGirlEntity bee = bee(helper, false);
        ServerPlayer player = player(helper, 1.5);
        helper.assertTrue(offers(bee, player, BeeGirlEntity.SEX), "sex is on offer");
        helper.assertFalse(offers(bee, player, "followme") || offers(bee, player, BeeGirlEntity.CHEST), "a wild bee does not follow and has no chest");
        bee.setTamed(true);
        helper.assertTrue(offers(bee, player, "followme"), "a tame bee follows");
        bee.handleActionRequest(player, "followme");
        helper.assertTrue(player.getUUID().equals(bee.getMaster()), "follow me makes the player her master");
        helper.assertTrue(offers(bee, player, BeeGirlEntity.CHEST), "her master gets the chest");
        helper.assertFalse(offers(bee, player, "equipment"), "no equipment screen");
        helper.assertFalse(bee.fightsAndRides(), "she does not fight or ride");
        done(helper, player);
    }

    /** 1.12.2 locked the player she reached into the scene; here she only shows interest. */
    private static void interestStartsNothing(GameTestHelper helper) {
        BeeGirlEntity bee = bee(helper, true);
        bee.setInterest(BeeGirlEntity.INTEREST_AT);
        ServerPlayer player = player(helper, 0.8);
        helper.runAfterDelay(60, () -> {
            helper.assertFalse(bee.isInScene(), "being close to her starts nothing");
            helper.assertTrue(bee.getCurrentAction() == Action.NULL, "she acts on nothing");
            helper.assertTrue(bee.getInterest() < BeeGirlEntity.INTEREST_AT, "she showed interest and reset (" + bee.getInterest() + ")");
            done(helper, player);
        });
    }

    private static void scene(GameTestHelper helper) {
        BeeGirlEntity bee = bee(helper, false);
        ServerPlayer player = player(helper, 1.0);
        ServerPlayer stranger = player(helper, -1.5);
        bee.handleActionRequest(player, BeeGirlEntity.SEX);
        helper.assertTrue(bee.getCurrentAction() == Action.CITIZEN_START && bee.isPartner(player), "the scene starts");
        helper.assertFalse(bee.isDressed(), "undressed for it");
        bee.handleActionRequest(stranger, BeeGirlEntity.SEX);
        helper.assertTrue(bee.isPartner(player), "a stranger cannot take over");
        await(helper, 190, "CITIZEN_SLOW", state(bee), () -> bee.getCurrentAction() == Action.CITIZEN_SLOW, () -> {
            bee.handleSceneInput(player, SceneInput.FASTER);
            helper.assertTrue(bee.getCurrentAction() == Action.CITIZEN_FAST, "sneak: fast");
            bee.handleSceneInput(player, SceneInput.FINISH);
            helper.assertTrue(bee.getCurrentAction() == Action.CITIZEN_CUM, "jump: finish");
            await(helper, 70, "the end", state(bee), () -> !bee.isInScene(), () -> {
                helper.assertTrue(bee.isDressed(), "dressed again afterwards");
                done(helper, player, stranger);
            });
        });
    }

    private static void chest(GameTestHelper helper) {
        BeeGirlEntity bee = bee(helper, false);
        bee.setTamed(true);
        ServerPlayer master = player(helper, 1.5);
        ServerPlayer stranger = player(helper, -1.5);
        bee.handleActionRequest(master, "followme");
        bee.handleActionRequest(stranger, BeeGirlEntity.CHEST);
        helper.assertFalse(stranger.containerMenu instanceof ChestMenu, "others cannot open her chest");
        bee.handleActionRequest(master, BeeGirlEntity.CHEST);
        helper.assertTrue(master.containerMenu instanceof ChestMenu, "her master can");
        done(helper, master, stranger);
    }
}
