package com.trolmastercard.sexmod.gametest;

import com.trolmastercard.sexmod.entity.Action;
import com.trolmastercard.sexmod.entity.EnergyBallEntity;
import com.trolmastercard.sexmod.entity.GalathEntity;
import com.trolmastercard.sexmod.entity.GalathEntity.Flight;
import com.trolmastercard.sexmod.entity.GirlOption;
import com.trolmastercard.sexmod.item.GalathCoinItem;
import com.trolmastercard.sexmod.registry.ModDataComponents;
import com.trolmastercard.sexmod.registry.ModEntities;
import com.trolmastercard.sexmod.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static com.trolmastercard.sexmod.gametest.ModGameTests.await;
import static com.trolmastercard.sexmod.gametest.ModGameTests.done;
import static com.trolmastercard.sexmod.gametest.ModGameTests.player;
import static com.trolmastercard.sexmod.gametest.ModGameTests.test;

/** Galath's fight, how she gives in, her coin and flying with her. Mock players are creative, so she fights a cow. */
final class GalathGameTests {
    /** Her tests are a batch of their own: her guards and explosions could reach other tests. */
    private static final String BATCH = "galath";

    private GalathGameTests() {
    }

    static void addAll() {
        test("galath_wild_refuses_requests", 20, BATCH, GalathGameTests::wildRefuses);
        test("galath_ignores_creative_players", 40, BATCH, GalathGameTests::ignoresCreative);
        test("galath_sword_hits", 120, BATCH, GalathGameTests::swordHits);
        test("galath_balls_call_guards", 200, BATCH, GalathGameTests::ballsCallGuards);
        test("galath_balls_can_be_put_out", 80, BATCH, GalathGameTests::ballsPutOut);
        test("galath_returned_ball_knocks_her_out", 400, BATCH, GalathGameTests::returnedBall);
        test("galath_gives_in_and_makes_peace", 600, BATCH, GalathGameTests::makesPeace);
        test("galath_can_be_killed_after_giving_in", 300, BATCH, GalathGameTests::killedAfterYield);
        test("galath_coin_is_bound", 80, BATCH, GalathGameTests::coinIsBound);
        test("galath_coin_sends_her_away", 120, BATCH, GalathGameTests::coinDismisses);
        test("galath_flies_her_master", 200, BATCH, GalathGameTests::flies);
        test("galath_tame_never_dies", 120, BATCH, GalathGameTests::tameNeverDies);
    }

    private static void floor(GameTestHelper helper) {
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE.defaultBlockState());
            }
        }
    }

    private static GalathEntity galath(GameTestHelper helper, double x, double y, double z) {
        return helper.spawn(ModEntities.GALATH.get(), new Vec3(x, y, z));
    }

    private static Mob cow(GameTestHelper helper, double x, double z) {
        Mob cow = helper.spawn(EntityType.COW, new Vec3(x, 1, z));
        cow.setNoAi(true);
        return cow;
    }

    private static Supplier<String> state(GameTestHelper helper, GalathEntity galath) {
        return () -> galath.getCurrentAction() + " " + galath.getStageTicks() + " " + galath.getFlight() + " at " + helper.relativeVec(galath.position())
                + ", ground " + galath.onGround() + ", yielded " + galath.isYielded() + ", alive " + galath.isAlive();
    }

    private static boolean offers(GalathEntity galath, ServerPlayer player, String id) {
        return galath.options(player).stream().map(GirlOption::id).anyMatch(id::equals);
    }

    private static List<EnergyBallEntity> balls(GameTestHelper helper, GalathEntity galath) {
        return helper.getLevel().getEntitiesOfClass(EnergyBallEntity.class, new AABB(galath.blockPosition()).inflate(20.0),
                ball -> ball.getOwner() == galath); // the next test has some too
    }

    /** Called with the coin, past her summon animation. */
    private static GalathEntity tame(GameTestHelper helper, ServerPlayer player) {
        ItemStack coin = new ItemStack(ModItems.GALATH_COIN.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, coin);
        coin.finishUsingItem(helper.getLevel(), player);
        GalathEntity galath = GalathEntity.ownedBy(player);
        helper.assertTrue(galath != null, "the coin calls her");
        return galath;
    }

    private static void clear(GameTestHelper helper, GalathEntity galath, ServerPlayer... players) {
        galath.discard();
        done(helper, players);
    }

    // ------------------------------------------------------------------ the fight

    private static void wildRefuses(GameTestHelper helper) {
        GalathEntity galath = galath(helper, 0.5, 1, 0.5);
        ServerPlayer player = player(helper, 1.5);
        helper.assertTrue(galath.refusalFor(player) != null, "no talking to her while she is wild");
        for (String option : List.of(GalathEntity.BEFRIEND, GalathEntity.RIDE, GalathEntity.DISMISS, "followme", "cowgirl", "anal")) {
            galath.handleActionRequest(player, option);
        }
        helper.assertTrue(galath.getCurrentAction() == Action.NULL && galath.getMaster() == null && !player.isPassenger(), "requests do nothing");
        clear(helper, galath, player);
    }

    private static void ignoresCreative(GameTestHelper helper) {
        GalathEntity galath = galath(helper, 0.5, 1, 0.5);
        ServerPlayer player = player(helper, 3.0);
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(galath.getFightTarget() == null, "creative players are left alone");
            galath.setFightTarget(player);
            helper.runAfterDelay(3, () -> {
                helper.assertTrue(galath.getFightTarget() == null, "and dropped as a target");
                clear(helper, galath, player);
            });
        });
    }

    private static void swordHits(GameTestHelper helper) {
        floor(helper);
        Mob golem = helper.spawn(EntityType.IRON_GOLEM, new Vec3(3.5, 1, 0.5)); // a cow would not survive it
        golem.setNoAi(true);
        GalathEntity galath = galath(helper, -3.5, 4, 0.5);
        galath.setFightTarget(golem);
        galath.startFlight(Flight.SWORD);
        await(helper, 60, "both cuts", state(helper, galath), () -> golem.getHealth() <= golem.getMaxHealth() - 10.0F, () -> {
            helper.assertTrue(galath.distanceTo(golem) < 3.0F, "she dashed to her target");
            await(helper, 60, "CHANGE_POSITION", state(helper, galath), () -> galath.getFlight() == Flight.CHANGE_POSITION, () -> {
                golem.discard();
                clear(helper, galath);
            });
        });
    }

    private static void ballsCallGuards(GameTestHelper helper) {
        floor(helper);
        Mob cow = cow(helper, 2.5, 0.5);
        GalathEntity galath = galath(helper, -2.5, 4, 0.5);
        galath.setFightTarget(cow);
        galath.startFlight(Flight.ENERGY_BALLS);
        await(helper, 60, "thrown balls", state(helper, galath), () -> !balls(helper, galath).isEmpty(), () ->
                await(helper, 100, "guards", state(helper, galath), () -> !galath.getGuards().isEmpty(), () -> {
                    var guard = galath.getGuards().getFirst();
                    helper.assertTrue(guard.getMainHandItem().is(Items.STONE_SWORD), "a guard with a stone sword");
                    galath.discard();
                    helper.runAfterDelay(2, () -> {
                        helper.assertFalse(guard.isAlive(), "her guards leave with her");
                        cow.discard();
                        done(helper);
                    });
                }));
    }

    private static void ballsPutOut(GameTestHelper helper) {
        Mob cow = cow(helper, 3.5, 0.5);
        cow.setNoGravity(true);
        ServerPlayer player = player(helper, 1.5);
        GalathEntity galath = galath(helper, 0.5, 1, 0.5);
        galath.setFightTarget(cow);
        galath.startFlight(Flight.ENERGY_BALLS);
        var hit = helper.getLevel().damageSources().playerAttack(player);
        helper.assertFalse(galath.hitBall(helper.getLevel(), true, hit), "no ball to hit yet");
        await(helper, 30, "charged balls", state(helper, galath), () -> galath.getStageTicks() >= GalathEntity.BALL_START + 1, () -> {
            helper.assertTrue(galath.getParts().length == 2 && galath.getParts()[0].isPickable(), "the balls can be hit");
            helper.assertFalse(galath.hitBall(helper.getLevel(), true, helper.getLevel().damageSources().mobAttack(cow)), "only by players");
            helper.assertTrue(galath.hitBall(helper.getLevel(), true, hit) && galath.hitBall(helper.getLevel(), false, hit), "both go out");
            helper.runAfterDelay(28, () -> {
                helper.assertTrue(balls(helper, galath).isEmpty(), "she has nothing to throw");
                cow.discard();
                clear(helper, galath, player);
            });
        });
    }

    private static void returnedBall(GameTestHelper helper) {
        floor(helper);
        Mob cow = cow(helper, 4.5, 0.5);
        ServerPlayer player = player(helper, 2.5);
        GalathEntity galath = galath(helper, -2.5, 5, 0.5);
        galath.setFightTarget(cow);
        galath.startFlight(Flight.ENERGY_BALLS);
        await(helper, 60, "a thrown ball", state(helper, galath), () -> !balls(helper, galath).isEmpty(), () -> {
            EnergyBallEntity ball = balls(helper, galath).getFirst();
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, galath.position().add(0, 1, 0));
            ball.setPos(galath.position().add(player.getLookAngle().scale(-3.0)).add(0, 1, 0));
            ball.hurtServer(helper.getLevel(), helper.getLevel().damageSources().playerAttack(player), 1.0F);
            helper.assertTrue(ball.isReturned(), "a hit sends it back");
            await(helper, 20, "KNOCK_OUT_FLY", state(helper, galath), galath::isKnockedOut, () -> {
                helper.assertTrue(galath.getFightTarget() == null && galath.isAlive() && !galath.isYielded(), "knocked out, not beaten");
                await(helper, 100, "KNOCK_OUT_GROUND", state(helper, galath), () -> galath.getCurrentAction() == Action.KNOCK_OUT_GROUND, () ->
                        await(helper, 130, "getting up", state(helper, galath), () -> !galath.isKnockedOut(), () -> {
                            cow.discard();
                            clear(helper, galath, player);
                        }));
            });
        });
    }

    // ------------------------------------------------------------------ giving in

    /** Beats her and waits until she is back on her feet. */
    private static void beat(GameTestHelper helper, GalathEntity galath, ServerPlayer player, Runnable then) {
        var attack = helper.getLevel().damageSources().playerAttack(player);
        galath.hurtServer(helper.getLevel(), attack, 1000.0F);
        helper.assertTrue(galath.isAlive() && galath.isYielded() && galath.isKnockedOut(), "she gives in instead of dying");
        galath.invulnerableTime = 0;
        helper.assertFalse(galath.hurtServer(helper.getLevel(), attack, 1000.0F), "the next blow does not kill her while she is down");
        await(helper, 250, "getting up", state(helper, galath), () -> !galath.isKnockedOut(), then);
    }

    private static void makesPeace(GameTestHelper helper) {
        floor(helper);
        GalathEntity galath = galath(helper, 0.5, 1, 0.5);
        ServerPlayer player = player(helper, 2.0);
        ServerPlayer other = player(helper, -2.0);
        beat(helper, galath, player, () -> {
            helper.assertTrue(galath.refusalFor(player) == null && offers(galath, player, GalathEntity.BEFRIEND), "now she talks");
            List<ItemStack> price = galath.options(player).getFirst().price(); // mock players are creative and never pay
            helper.assertTrue(price.size() == 1 && price.getFirst().is(Items.DIAMOND) && price.getFirst().getCount() == 3, "for three diamonds");
            helper.assertFalse(offers(galath, player, GalathEntity.RIDE), "but does not carry strangers");
            player.setPos(galath.position().add(1.5, 0, 0));
            galath.handleActionRequest(player, GalathEntity.BEFRIEND);
            helper.assertTrue(galath.getCurrentAction() == Action.GIVE_COIN, "she hands over her coin");
            galath.handleActionRequest(other, GalathEntity.BEFRIEND);
            await(helper, 160, "her leaving", state(helper, galath), galath::isRemoved, () -> {
                ItemStack coin = player.getInventory().getNonEquipmentItems().stream()
                        .filter(stack -> stack.is(ModItems.GALATH_COIN.get())).findFirst().orElse(ItemStack.EMPTY);
                helper.assertTrue(player.getUUID().equals(coin.get(ModDataComponents.COIN_OWNER.get())), "a coin bound to the player");
                helper.assertFalse(other.getInventory().contains(stack -> stack.is(ModItems.GALATH_COIN.get())), "and to nobody else");
                done(helper, player, other);
            });
        });
    }

    private static void killedAfterYield(GameTestHelper helper) {
        floor(helper);
        GalathEntity galath = galath(helper, 0.5, 1, 0.5);
        ServerPlayer player = player(helper, 2.0);
        beat(helper, galath, player, () -> {
            galath.invulnerableTime = 0;
            galath.hurtServer(helper.getLevel(), helper.getLevel().damageSources().playerAttack(player), 10.0F);
            helper.assertFalse(galath.isAlive(), "attacking her after she gave in kills her");
            done(helper, player);
        });
    }

    // ------------------------------------------------------------------ tamed

    private static void coinIsBound(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper, 0.0);
        ServerPlayer stranger = player(helper, 3.0);
        GalathEntity galath = tame(helper, player);
        ItemStack coin = player.getMainHandItem();
        helper.assertTrue(player.getUUID().equals(coin.get(ModDataComponents.COIN_OWNER.get())), "an unbound coin binds on use");
        helper.assertTrue(player.getUUID().equals(galath.getMaster()) && !galath.shouldBeSaved(), "she is the player's and not saved");
        helper.assertTrue(coin.use(helper.getLevel(), player, InteractionHand.MAIN_HAND) == InteractionResult.FAIL, "one Galath at a time");

        ItemStack stolen = GalathCoinItem.boundTo(new ItemStack(ModItems.GALATH_COIN.get()), UUID.randomUUID());
        stranger.setItemInHand(InteractionHand.MAIN_HAND, stolen);
        helper.assertTrue(stolen.use(helper.getLevel(), stranger, InteractionHand.MAIN_HAND) == InteractionResult.FAIL, "a stolen coin does nothing");
        stolen.finishUsingItem(helper.getLevel(), stranger);
        helper.assertTrue(GalathEntity.ownedBy(stranger) == null, "even held to the end");
        await(helper, 40, "the end of the summon", state(helper, galath), () -> galath.getCurrentAction() == Action.NULL, () -> {
            stranger.setPos(galath.position().add(1.0, 0, 0));
            galath.handleActionRequest(stranger, GalathEntity.RIDE);
            galath.handleActionRequest(stranger, GalathEntity.DISMISS);
            helper.assertTrue(!stranger.isPassenger() && galath.getCurrentAction() == Action.NULL, "strangers cannot command her");
            clear(helper, galath, player, stranger);
        });
    }

    private static void coinDismisses(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper, 0.0);
        GalathEntity galath = tame(helper, player);
        await(helper, 40, "the end of the summon", state(helper, galath), () -> galath.getCurrentAction() == Action.NULL, () -> {
            galath.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
            helper.assertTrue(galath.getCurrentAction() == Action.GALATH_DE_SUMMON, "the coin sends her away");
            await(helper, 60, "her leaving", state(helper, galath), galath::isRemoved, () -> {
                helper.assertTrue(GalathEntity.ownedBy(player) == null, "she can be called again");
                done(helper, player);
            });
        });
    }

    private static void flies(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper, 0.0);
        GalathEntity galath = tame(helper, player);
        await(helper, 40, "the end of the summon", state(helper, galath), () -> galath.getCurrentAction() == Action.NULL, () -> {
            galath.handleActionRequest(player, GalathEntity.RIDE);
            helper.assertTrue(player.getVehicle() == galath && galath.getCurrentAction() == Action.CONTROLLED_FLIGHT, "she carries her master");
            helper.assertTrue(galath.riggedPlayer() == player, "drawn in her rig");
            player.setXRot(-60.0F);
            Vec3 start = galath.position();
            player.setLastClientInput(new Input(true, false, false, false, false, false, false));
            helper.runAfterDelay(20, () -> {
                helper.assertTrue(galath.getY() > start.y + 3.0, "she flies where the player looks, " + helper.relativeVec(galath.position()));
                player.setLastClientInput(new Input(false, false, false, false, true, false, false));
                helper.runAfterDelay(2, () -> {
                    helper.assertTrue(galath.getCurrentAction() == Action.BOOST && galath.getBoosts() == GalathEntity.MAX_BOOSTS - 1, "jump: a boost");
                    helper.assertFalse(galath.boost(), "with a pause before the next one");
                    player.stopRiding();
                    helper.runAfterDelay(2, () -> {
                        helper.assertTrue(galath.riggedPlayer() == null && galath.getCurrentAction() == Action.NULL, "and off again");
                        clear(helper, galath, player);
                    });
                });
            });
        });
    }

    private static void tameNeverDies(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper, 0.0);
        GalathEntity galath = tame(helper, player);
        helper.runAfterDelay(20, () -> {
            galath.hurtServer(helper.getLevel(), helper.getLevel().damageSources().generic(), 1000.0F);
            helper.assertTrue(galath.isAlive() && galath.getCurrentAction() == Action.GALATH_DE_SUMMON, "she returns to the coin instead");
            await(helper, 60, "her leaving", state(helper, galath), galath::isRemoved, () -> done(helper, player));
        });
    }
}
