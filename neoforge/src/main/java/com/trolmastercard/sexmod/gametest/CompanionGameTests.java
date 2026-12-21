package com.trolmastercard.sexmod.gametest;

import com.trolmastercard.sexmod.entity.Action;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.entity.GirlEquipment;
import com.trolmastercard.sexmod.entity.GirlOption;
import com.trolmastercard.sexmod.entity.JennyEntity;
import com.trolmastercard.sexmod.menu.GirlEquipmentMenu;
import com.trolmastercard.sexmod.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import static com.trolmastercard.sexmod.gametest.ModGameTests.done;
import static com.trolmastercard.sexmod.gametest.ModGameTests.jenny;
import static com.trolmastercard.sexmod.gametest.ModGameTests.player;
import static com.trolmastercard.sexmod.gametest.ModGameTests.test;

/**
 * Companion commands (follow, stop, home, go home, equipment), the downed state, regeneration and
 * the companion goal. Each request path is tested for the player it is meant for and for the ones
 * it must refuse.
 */
final class CompanionGameTests {
    private CompanionGameTests() {
    }

    static void addAll() {
        test("follow_command_sets_master", 20, CompanionGameTests::followCommandSetsMaster);
        test("stop_follow_releases_her", 20, CompanionGameTests::stopFollowReleasesHer);
        test("equipment_menu_is_master_only", 20, CompanionGameTests::equipmentMenuIsMasterOnly);
        test("equipment_slot_rules", 20, CompanionGameTests::equipmentSlotRules);
        test("set_home_then_go_home", 200, CompanionGameTests::setHomeThenGoHome);
        test("starting_weapons", 20, CompanionGameTests::startingWeapons);
        test("downed_instead_of_death", 20, CompanionGameTests::downedInsteadOfDeath);
        test("ownerless_girl_dies", 20, CompanionGameTests::ownerlessGirlDies);
        test("revive_on_full_heal", 20, CompanionGameTests::reviveOnFullHeal);
        test("companion_regeneration", 200, CompanionGameTests::companionRegeneration);
        test("free_regeneration", 200, CompanionGameTests::freeRegeneration);
        test("scene_while_following", 20, CompanionGameTests::sceneWhileFollowing);
        test("companion_fights_for_master", 300, CompanionGameTests::companionFightsForMaster);
    }

    private static boolean offers(BaseGirlEntity girl, ServerPlayer player, String id) {
        return girl.options(player).stream().map(GirlOption::id).anyMatch(id::equals);
    }

    // ------------------------------------------------------------------ commands

    private static void followCommandSetsMaster(GameTestHelper helper) {
        JennyEntity jenny = jenny(helper);
        ServerPlayer first = player(helper, 1.5);
        ServerPlayer second = player(helper, -1.5);

        helper.assertTrue(offers(jenny, first, BaseGirlEntity.FOLLOW), "a free girl offers followme");
        helper.assertFalse(offers(jenny, first, BaseGirlEntity.EQUIPMENT), "no equipment before she follows you");
        jenny.handleActionRequest(first, BaseGirlEntity.FOLLOW);
        helper.assertTrue(first.getUUID().equals(jenny.getMaster()), "followme makes the requester her master");
        helper.assertTrue(jenny.getCurrentAction() == Action.NULL, "followme starts no action");

        jenny.handleActionRequest(second, BaseGirlEntity.FOLLOW);
        jenny.handleActionRequest(second, BaseGirlEntity.STOP_FOLLOW);
        jenny.handleActionRequest(second, BaseGirlEntity.SET_HOME);
        jenny.handleActionRequest(second, BaseGirlEntity.GO_HOME);
        helper.assertTrue(first.getUUID().equals(jenny.getMaster()), "nobody else can take or release her");
        helper.assertTrue(jenny.getCurrentAction() == Action.NULL, "nobody else can send her home");
        helper.assertFalse(offers(jenny, second, BaseGirlEntity.FOLLOW) || offers(jenny, second, BaseGirlEntity.EQUIPMENT),
                "someone else's companion offers no companion commands");
        helper.assertTrue(jenny.refusalFor(second) != null, "and refuses them outright");

        jenny.handleActionRequest(first, BaseGirlEntity.FOLLOW);
        helper.assertTrue(first.getUUID().equals(jenny.getMaster()), "followme is not offered twice and changes nothing");
        done(helper, first, second);
    }

    private static void stopFollowReleasesHer(GameTestHelper helper) {
        JennyEntity jenny = jenny(helper);
        ServerPlayer player = player(helper, 1.5);
        jenny.handleActionRequest(player, BaseGirlEntity.FOLLOW);
        jenny.handleActionRequest(player, BaseGirlEntity.STOP_FOLLOW);
        helper.assertTrue(jenny.getMaster() == null, "stopfollowme clears the master");

        jenny.handleActionRequest(player, BaseGirlEntity.EQUIPMENT);
        helper.assertTrue(player.containerMenu == player.inventoryMenu, "equipment is not offered without a master");
        jenny.handleActionRequest(player, BaseGirlEntity.STOP_FOLLOW);
        helper.assertTrue(jenny.getMaster() == null, "stopping twice is harmless");
        done(helper, player);
    }

    private static void equipmentMenuIsMasterOnly(GameTestHelper helper) {
        JennyEntity jenny = jenny(helper);
        ServerPlayer master = player(helper, 1.5);
        ServerPlayer stranger = player(helper, -1.5);
        jenny.handleActionRequest(master, BaseGirlEntity.FOLLOW);

        jenny.handleActionRequest(stranger, BaseGirlEntity.EQUIPMENT);
        helper.assertTrue(stranger.containerMenu == stranger.inventoryMenu, "a stranger cannot open her equipment");

        jenny.handleActionRequest(master, BaseGirlEntity.EQUIPMENT);
        helper.assertTrue(master.containerMenu instanceof GirlEquipmentMenu, "her master opens her equipment");
        GirlEquipmentMenu menu = (GirlEquipmentMenu) master.containerMenu;
        helper.assertTrue(menu.stillValid(master), "valid while the master stands next to her");
        helper.assertFalse(menu.stillValid(stranger), "never valid for anyone else");

        master.setPos(master.getX() + 10, master.getY(), master.getZ());
        helper.assertFalse(menu.stillValid(master), "closes beyond 8 blocks");
        master.setPos(master.getX() - 10, master.getY(), master.getZ());
        jenny.handleActionRequest(master, BaseGirlEntity.STOP_FOLLOW);
        helper.assertFalse(menu.stillValid(master), "closes once she stops following");
        done(helper, master, stranger);
    }

    private static void equipmentSlotRules(GameTestHelper helper) {
        // Weapon rules use item tags, which only a running server binds.
        helper.assertTrue(GirlEquipment.WEAPON.accepts(new ItemStack(Items.IRON_SWORD)), "swords are weapons");
        helper.assertTrue(GirlEquipment.WEAPON.accepts(new ItemStack(Items.DIAMOND_AXE)), "axes are weapons");
        helper.assertTrue(GirlEquipment.WEAPON.accepts(new ItemStack(Items.STONE_PICKAXE)), "tools are weapons");
        helper.assertFalse(GirlEquipment.WEAPON.accepts(new ItemStack(Items.BOW)), "the bow has its own slot");
        helper.assertFalse(GirlEquipment.WEAPON.accepts(new ItemStack(Items.IRON_HELMET)), "a helmet is not a weapon");
        helper.assertFalse(GirlEquipment.WEAPON.accepts(new ItemStack(Items.DIRT)), "dirt is not a weapon");
        helper.assertTrue(GirlEquipment.BOW.accepts(new ItemStack(Items.BOW)), "bows go in the bow slot");
        helper.assertFalse(GirlEquipment.BOW.accepts(new ItemStack(Items.CROSSBOW)), "1.12.2 had no crossbows: bows only");
        helper.assertTrue(GirlEquipment.HELMET.accepts(new ItemStack(Items.IRON_HELMET)), "helmet in the helmet slot");
        helper.assertTrue(GirlEquipment.CHEST.accepts(new ItemStack(Items.CHAINMAIL_CHESTPLATE)), "chestplate in the chest slot");
        helper.assertTrue(GirlEquipment.LEGS.accepts(new ItemStack(Items.LEATHER_LEGGINGS)), "leggings in the legs slot");
        helper.assertTrue(GirlEquipment.BOOTS.accepts(new ItemStack(Items.GOLDEN_BOOTS)), "boots in the boots slot");
        helper.assertFalse(GirlEquipment.HELMET.accepts(new ItemStack(Items.IRON_BOOTS)), "boots are not a helmet");
        helper.assertFalse(GirlEquipment.CHEST.accepts(new ItemStack(Items.ELYTRA)), "an elytra gives no armor");
        helper.assertFalse(GirlEquipment.HELMET.accepts(new ItemStack(Items.CARVED_PUMPKIN)), "a pumpkin gives no armor");
        helper.assertTrue(GirlEquipment.HELMET.accepts(new ItemStack(Items.TURTLE_HELMET)), "a turtle shell gives armor");
        for (GirlEquipment piece : GirlEquipment.values()) {
            helper.assertTrue(piece.accepts(ItemStack.EMPTY), piece + " can be emptied");
        }

        // The server menu applies the same rules to clicks and shift-clicks.
        JennyEntity jenny = jenny(helper);
        ServerPlayer master = player(helper, 1.5);
        jenny.handleActionRequest(master, BaseGirlEntity.FOLLOW);
        master.getInventory().clearContent();
        master.getInventory().setItem(0, new ItemStack(Items.IRON_SWORD));
        master.getInventory().setItem(1, new ItemStack(Items.DIRT, 5));
        master.getInventory().setItem(2, new ItemStack(Items.IRON_SWORD));
        jenny.handleActionRequest(master, BaseGirlEntity.EQUIPMENT);
        GirlEquipmentMenu menu = (GirlEquipmentMenu) master.containerMenu;
        // Hotbar slot n is menu slot 6 girl slots + 27 inventory slots + n.
        int hotbar = GirlEquipmentMenu.GIRL_SLOTS + 27;
        for (int slot = 0; slot < GirlEquipmentMenu.GIRL_SLOTS; slot++) {
            helper.assertFalse(menu.getSlot(slot).mayPlace(new ItemStack(Items.DIRT)), "no slot takes dirt");
        }
        menu.quickMoveStack(master, hotbar + 1);
        helper.assertTrue(master.getInventory().getItem(1).getCount() == 5, "shift-clicking dirt moves nothing");
        menu.quickMoveStack(master, hotbar);
        helper.assertTrue(jenny.getItemBySlot(EquipmentSlot.MAINHAND).is(Items.IRON_SWORD), "shift-clicking a sword arms her");
        helper.assertTrue(master.getInventory().getItem(0).isEmpty(), "the sword left the player's inventory");
        menu.quickMoveStack(master, hotbar + 2);
        helper.assertTrue(master.getInventory().getItem(2).is(Items.IRON_SWORD), "a second sword has nowhere to go");
        menu.quickMoveStack(master, GirlEquipment.WEAPON.ordinal());
        helper.assertTrue(jenny.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty(), "shift-clicking her weapon takes it back");
        helper.assertTrue(master.getInventory().countItem(Items.IRON_SWORD) == 2, "and gives it to the player");
        done(helper, master);
    }

    private static void setHomeThenGoHome(GameTestHelper helper) {
        JennyEntity jenny = jenny(helper);
        ServerPlayer master = player(helper, 1.5);
        ServerPlayer stranger = player(helper, -1.5);
        jenny.handleActionRequest(master, BaseGirlEntity.FOLLOW);
        jenny.handleActionRequest(master, BaseGirlEntity.SET_HOME);
        BlockPos home = jenny.blockPosition();
        helper.assertTrue(jenny.getHome().orElseThrow().equals(home), "setnewhome stores where she stands");
        helper.assertTrue(offers(jenny, master, BaseGirlEntity.GO_HOME), "gohome is offered once she has a home");

        Vec3 away = helper.absoluteVec(new Vec3(4.5, 1, 0.5));
        jenny.teleportTo(away.x, away.y, away.z);
        master.setPos(away.x + 1, away.y, away.z);
        jenny.handleActionRequest(stranger, BaseGirlEntity.GO_HOME);
        helper.assertTrue(jenny.getCurrentAction() == Action.NULL, "a stranger cannot send her home");

        jenny.handleActionRequest(master, BaseGirlEntity.GO_HOME);
        helper.assertTrue(jenny.getCurrentAction() == Action.THROW_PEARL, "gohome throws a pearl");
        helper.assertTrue(jenny.getMaster() == null, "sending her home releases her");
        helper.runAfterDelay(30, () -> helper.assertTrue(jenny.blockPosition().equals(BlockPos.containing(away)), "still here at the throw"));
        // throwpearl fires "pearl" at 0.96 s (throw) and 2.875 s (landing): she arrives at tick 58.
        helper.runAfterDelay(70, () -> {
            helper.assertTrue(jenny.blockPosition().equals(home), "she is home after the pearl lands");
            helper.assertTrue(jenny.getCurrentAction() == Action.NULL, "and idle again");
            done(helper, master, stranger);
        });
    }

    // ------------------------------------------------------------------ downed and regeneration

    private static void downedInsteadOfDeath(GameTestHelper helper) {
        JennyEntity jenny = jenny(helper);
        ServerPlayer master = player(helper, 1.5);
        jenny.handleActionRequest(master, BaseGirlEntity.FOLLOW);

        jenny.hurtServer(helper.getLevel(), helper.getLevel().damageSources().generic(), 100.0F);
        helper.assertTrue(jenny.isAlive(), "lethal damage does not kill a companion");
        helper.assertTrue(jenny.isDowned(), "she is downed instead");
        helper.assertTrue(jenny.getHealth() == 1.0F, "with 1 health");

        jenny.invulnerableTime = 0;
        helper.assertFalse(jenny.hurtServer(helper.getLevel(), helper.getLevel().damageSources().generic(), 5.0F), "downed: no damage");
        helper.assertTrue(jenny.getHealth() == 1.0F, "her health does not drop while downed");

        jenny.handleActionRequest(master, "dressup");
        jenny.handleActionRequest(master, BaseGirlEntity.GO_HOME);
        jenny.handleActionRequest(master, BaseGirlEntity.STOP_FOLLOW);
        helper.assertTrue(jenny.isDowned(), "a downed girl takes no requests, not even from her master");
        helper.assertTrue(master.getUUID().equals(jenny.getMaster()), "and keeps her master");

        jenny.invulnerableTime = 0;
        jenny.kill(helper.getLevel());
        helper.assertFalse(jenny.isAlive(), "/kill still kills a downed girl");
        done(helper, master);
    }

    private static void ownerlessGirlDies(GameTestHelper helper) {
        JennyEntity jenny = jenny(helper);
        jenny.hurtServer(helper.getLevel(), helper.getLevel().damageSources().generic(), 100.0F);
        helper.assertFalse(jenny.isAlive(), "a girl without a master dies as usual");
        helper.succeed();
    }

    private static void reviveOnFullHeal(GameTestHelper helper) {
        JennyEntity jenny = jenny(helper);
        jenny.setDressed(false);
        ServerPlayer master = player(helper, 1.5);
        jenny.handleActionRequest(master, BaseGirlEntity.FOLLOW);
        jenny.hurtServer(helper.getLevel(), helper.getLevel().damageSources().generic(), 100.0F);
        helper.assertTrue(jenny.isDowned(), "downed");

        jenny.heal(10.0F);
        helper.assertTrue(jenny.isDowned(), "still downed below full health");
        jenny.heal(20.0F);
        helper.assertFalse(jenny.isDowned(), "back up at full health");
        helper.assertTrue(jenny.getCurrentAction() == Action.NULL, "and idle");
        jenny.handleActionRequest(master, "dressup");
        helper.assertTrue(jenny.getCurrentAction() == Action.STRIP, "and taking requests again");
        done(helper, master);
    }

    private static void companionRegeneration(GameTestHelper helper) {
        JennyEntity jenny = jenny(helper);
        ServerPlayer master = player(helper, 1.5);
        jenny.handleActionRequest(master, BaseGirlEntity.FOLLOW);
        jenny.setHealth(10.0F);
        // One regeneration step falls into any 80 ticks; two at most into 81.
        helper.runAfterDelay(BaseGirlEntity.REGEN_INTERVAL + 1, () -> {
            float health = jenny.getHealth();
            helper.assertTrue(health == 14.0F || health == 18.0F, "a companion with no monster near heals 4 per step: " + health);
            done(helper, master);
        });
    }

    private static void freeRegeneration(GameTestHelper helper) {
        JennyEntity jenny = jenny(helper);
        jenny.setHealth(10.0F);
        helper.runAfterDelay(BaseGirlEntity.REGEN_INTERVAL + 1, () -> {
            float health = jenny.getHealth();
            helper.assertTrue(health == 11.0F || health == 12.0F, "a girl without a master heals 1 per step: " + health);
            helper.succeed();
        });
    }

    // ------------------------------------------------------------------ interplay with scenes and AI

    private static void sceneWhileFollowing(GameTestHelper helper) {
        JennyEntity jenny = jenny(helper);
        jenny.setDressed(false);
        ServerPlayer master = player(helper, 1.5);
        jenny.handleActionRequest(master, BaseGirlEntity.FOLLOW);
        jenny.handleActionRequest(master, "dressup");
        helper.assertTrue(jenny.getCurrentAction() == Action.STRIP, "her master can still ask for scenes");
        helper.assertTrue(master.getUUID().equals(jenny.getMaster()), "and she keeps following them");
        done(helper, master);
    }

    private static void startingWeapons(GameTestHelper helper) {
        for (var type : java.util.List.of(ModEntities.JENNY.get(), ModEntities.LUNA.get(), ModEntities.SLIME_GIRL.get(), ModEntities.GOBLIN.get())) {
            BaseGirlEntity girl = type.spawn(helper.getLevel(), helper.absolutePos(new net.minecraft.core.BlockPos(0, 2, 2)), net.minecraft.world.entity.EntitySpawnReason.SPAWN_ITEM_USE);
            ItemStack weapon = girl.getItemBySlot(EquipmentSlot.MAINHAND), bow = girl.getItemBySlot(EquipmentSlot.OFFHAND);
            if (type == ModEntities.JENNY.get()) {
                helper.assertTrue(weapon.is(Items.IRON_SWORD) && bow.is(Items.BOW), "Jenny has a sword and a bow");
            } else if (type == ModEntities.LUNA.get()) {
                helper.assertTrue(weapon.is(Items.IRON_AXE) && bow.is(Items.BOW), "Luna has an axe");
            } else {
                helper.assertTrue(weapon.isEmpty() && bow.isEmpty(), "girls without the equipment menu have nothing");
            }
            girl.discard();
        }
        helper.succeed();
    }

    private static void companionFightsForMaster(GameTestHelper helper) {
        JennyEntity jenny = helper.spawn(ModEntities.JENNY.get(), new Vec3(1.5, 1, 1.5)); // with AI
        ServerPlayer master = player(helper, 1.0);
        jenny.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        jenny.handleActionRequest(master, BaseGirlEntity.FOLLOW);
        var husk = helper.spawn(EntityType.HUSK, new Vec3(4.5, 1, 1.5)); // husks do not burn in daylight
        husk.setNoAi(true);
        float start = husk.getHealth();
        helper.succeedWhen(() -> {
            helper.assertTrue(husk.getHealth() < start || !husk.isAlive(), "she attacks a monster near her master"
                    + " [girl " + helper.relativeVec(jenny.position()) + " ticks " + jenny.tickCount + " action " + jenny.getCurrentAction()
                    + " husk " + helper.relativeVec(husk.position()) + " ticks " + husk.tickCount + " abs " + jenny.blockPosition() + "]");
            helper.assertTrue(jenny.getAttackCount() > 0, "with a swing animation");
            helper.getLevel().getServer().getPlayerList().remove(master);
        });
    }
}
