package com.trolmastercard.sexmod.gametest;

import com.trolmastercard.sexmod.custom.GirlDesign;
import com.trolmastercard.sexmod.custom.GirlEditing;
import com.trolmastercard.sexmod.custom.GuideBook;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.entity.GoblinEntity;
import com.trolmastercard.sexmod.entity.GoblinLook;
import com.trolmastercard.sexmod.entity.JennyEntity;
import com.trolmastercard.sexmod.entity.KoboldEntity;
import com.trolmastercard.sexmod.entity.KoboldLook;
import com.trolmastercard.sexmod.form.FormType;
import com.trolmastercard.sexmod.form.PlayerForms;
import com.trolmastercard.sexmod.registry.ModAttachments;
import com.trolmastercard.sexmod.registry.ModEntities;
import com.trolmastercard.sexmod.registry.ModItems;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

import static com.trolmastercard.sexmod.gametest.ModGameTests.done;
import static com.trolmastercard.sexmod.gametest.ModGameTests.jenny;
import static com.trolmastercard.sexmod.gametest.ModGameTests.player;
import static com.trolmastercard.sexmod.gametest.ModGameTests.test;

/** The girl wand's requests and refusals, model codes, and the guide book. */
final class WandGameTests {
    private static final String HAT = "$packs:hat";

    private WandGameTests() {
    }

    static void addAll() {
        test("wand_dresses_a_girl", 20, WandGameTests::dressesAGirl);
        test("wand_refusals", 20, WandGameTests::refusals);
        test("wand_bad_codes", 20, WandGameTests::badCodes);
        test("wand_goblin_and_kobold_looks", 20, WandGameTests::looks);
        test("wand_own_form", 20, WandGameTests::ownForm);
        test("wand_does_not_hurt", 20, WandGameTests::doesNotHurt);
        test("wand_command", 20, WandGameTests::command);
        test("wand_parts_are_saved", 20, WandGameTests::partsAreSaved);
        test("guide_book_once", 20, WandGameTests::guideBookOnce);
    }

    /** Survival, so that the owner rules count, with the wand in hand. */
    private static ServerPlayer wandHolder(GameTestHelper helper, double x) {
        ServerPlayer player = player(helper, x);
        player.setGameMode(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.GIRL_WAND.get()));
        return player;
    }

    private static void dressesAGirl(GameTestHelper helper) {
        ServerPlayer player = wandHolder(helper, 1.5);
        JennyEntity jenny = jenny(helper);
        helper.assertTrue(GirlEditing.edit(player, jenny.getId(), "$packs:hat,packs:shoes,packs:hat"), "a girl without an owner");
        helper.assertTrue(jenny.getDesign().code().equals("$packs:hat,packs:shoes"), "wears both once: " + jenny.getDesign().code());
        jenny.setMaster(player.getUUID());
        helper.assertTrue(GirlEditing.edit(player, jenny.getId(), "$"), "and their own");
        helper.assertTrue(jenny.getWornParts().isEmpty(), "all off again");
        jenny.discard();
        done(helper, player);
    }

    private static void refusals(GameTestHelper helper) {
        ServerPlayer player = wandHolder(helper, 1.5);
        JennyEntity jenny = jenny(helper);
        jenny.setMaster(UUID.randomUUID());
        helper.assertFalse(GirlEditing.edit(player, jenny.getId(), HAT), "someone else's girl");
        player.setGameMode(GameType.CREATIVE);
        helper.assertTrue(GirlEditing.edit(player, jenny.getId(), HAT), "creative players may");
        player.setGameMode(GameType.SURVIVAL);
        jenny.setMaster(null);
        jenny.applyDesign(GirlDesign.PLAIN);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.assertFalse(GirlEditing.edit(player, jenny.getId(), HAT), "no wand");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.GIRL_WAND.get()));
        Vec3 near = player.position();
        player.setPos(near.x + BaseGirlEntity.INTERACT_RANGE + 2, near.y, near.z);
        helper.assertFalse(GirlEditing.edit(player, jenny.getId(), HAT), "too far away");
        player.setPos(near.x, near.y, near.z);
        ServerPlayer other = player(helper, -1.5);
        PlayerForms.set(other, FormType.JENNY);
        helper.assertFalse(GirlEditing.edit(player, other.getId(), HAT), "another player's form");
        helper.assertTrue(PlayerForms.get(other).parts().isEmpty(), "stays as it is");
        helper.assertFalse(GirlEditing.edit(player, -5, HAT), "nobody");
        jenny.handleActionRequest(player, "strip");
        helper.assertTrue(jenny.isInScene(), "she undresses");
        helper.assertFalse(GirlEditing.edit(player, jenny.getId(), HAT), "not while she is busy");
        helper.assertTrue(jenny.getWornParts().isEmpty(), "nothing got through");
        jenny.discard();
        done(helper, player, other);
    }

    private static void badCodes(GameTestHelper helper) {
        ServerPlayer player = wandHolder(helper, 1.5);
        JennyEntity jenny = jenny(helper);
        String many = "$" + String.join(",", java.util.stream.IntStream.range(0, GirlDesign.MAX_PARTS + 1).mapToObj(i -> "a:p" + i).toList());
        for (String code : List.of("", "packs:hat", "$hat", "$packs:hat,", "$Packs:Hat", "$packs:hat packs:shoes", "xyz$", "123456789$", many,
                "$a:" + "b".repeat(GirlDesign.MAX_ID), "$" + "a:b,".repeat(GirlDesign.MAX_CODE))) {
            helper.assertFalse(GirlEditing.edit(player, jenny.getId(), code), "a bad code: " + code);
        }
        helper.assertTrue(jenny.getWornParts().isEmpty(), "nothing got through");
        jenny.discard();
        done(helper, player);
    }

    private static void looks(GameTestHelper helper) {
        ServerPlayer player = wandHolder(helper, 1.5);
        GoblinEntity goblin = helper.spawn(ModEntities.GOBLIN.get(), new Vec3(0.5, 1, 0.5));
        KoboldEntity kobold = helper.spawn(ModEntities.KOBOLD.get(), new Vec3(-1.5, 1, 0.5));
        KoboldLook before = kobold.getLook();
        String code = "ffffffff" + HAT;
        helper.assertTrue(GirlEditing.edit(player, goblin.getId(), code) && GirlEditing.edit(player, kobold.getId(), code), "both take a look");
        helper.assertTrue(goblin.getWornParts().isEmpty() && kobold.getWornParts().isEmpty(), "but no parts");
        helper.assertTrue(goblin.getLook().equals(GoblinLook.unpack(-1)), "any number is a look she could have had");
        helper.assertTrue(kobold.getLook().body() == before.body() && kobold.getLook().size() == before.size(), "a kobold keeps her tribe's colour and her size");
        helper.assertTrue(kobold.getLook().eyes() == KoboldLook.unpack(-1).eyes(), "the rest changes");
        goblin.discard();
        kobold.discard();
        done(helper, player);
    }

    private static void ownForm(GameTestHelper helper) {
        ServerPlayer player = wandHolder(helper, 1.5);
        helper.assertFalse(GirlEditing.edit(player, player.getId(), HAT), "not a girl");
        PlayerForms.set(player, FormType.ELLIE);
        helper.assertTrue(GirlEditing.edit(player, player.getId(), HAT), "their own form");
        helper.assertTrue(PlayerForms.get(player).design().code().equals(HAT) && PlayerForms.get(player).type() == FormType.ELLIE, "wears it");
        PlayerForms.set(player, FormType.KOBOLD);
        helper.assertTrue(GirlEditing.edit(player, player.getId(), "3" + HAT), "a kobold form");
        helper.assertTrue(PlayerForms.get(player).look() == 3 && PlayerForms.get(player).parts().isEmpty(), "has every colour but no parts");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.assertFalse(GirlEditing.edit(player, player.getId(), "4$"), "no wand");
        done(helper, player);
    }

    private static void doesNotHurt(GameTestHelper helper) {
        ServerPlayer player = wandHolder(helper, 1.5);
        JennyEntity jenny = jenny(helper);
        player.attack(jenny);
        helper.assertTrue(jenny.getHealth() == jenny.getMaxHealth() && jenny.hurtTime == 0, "hitting her with the wand only copies the code");
        jenny.discard();
        done(helper, player);
    }

    private static void command(GameTestHelper helper) {
        ServerPlayer player = wandHolder(helper, 2.5);
        JennyEntity jenny = jenny(helper);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, jenny.getEyePosition());
        run(player, "setmodelcode " + HAT);
        helper.assertTrue(jenny.getDesign().code().equals(HAT), "the girl they look at");
        player.setYRot(player.getYRot() + 180);
        player.setYHeadRot(player.getYRot());
        PlayerForms.set(player, FormType.BIA);
        run(player, "setmodelcode $packs:shoes");
        helper.assertTrue(jenny.getDesign().code().equals(HAT) && PlayerForms.get(player).parts().size() == 1, "or else their own form");
        jenny.discard();
        done(helper, player);
    }

    private static void run(ServerPlayer player, String command) {
        player.level().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
    }

    private static void partsAreSaved(GameTestHelper helper) {
        JennyEntity jenny = jenny(helper);
        jenny.applyDesign(GirlDesign.parse(HAT));
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
        jenny.saveWithoutId(output);
        Entity loaded = ModEntities.JENNY.get().create(helper.getLevel(), EntitySpawnReason.LOAD);
        loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), output.buildResult()));
        helper.assertTrue(((JennyEntity) loaded).getDesign().code().equals(HAT), "still wears it");
        jenny.discard();
        helper.succeed();
    }

    private static void guideBookOnce(GameTestHelper helper) {
        ServerPlayer player = player(helper, 1.5);
        player.getInventory().clearContent();
        player.setData(ModAttachments.GUIDE, 0);
        helper.assertTrue(GuideBook.giveOnce(player), "a new player gets the book");
        helper.assertFalse(GuideBook.giveOnce(player), "but only once");
        helper.assertTrue(player.getInventory().countItem(Items.WRITTEN_BOOK) == 1, "one book");
        player.setData(ModAttachments.GUIDE, 0);
        player.setGameMode(GameType.SURVIVAL);
        for (int slot = 0; slot < 36; slot++) {
            player.getInventory().setItem(slot, new ItemStack(Items.STICK, 64));
        }
        GuideBook.giveOnce(player);
        List<ItemEntity> dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(4), item -> item.getItem().is(Items.WRITTEN_BOOK));
        helper.assertTrue(dropped.size() == 1, "with a full inventory it lies at their feet");
        dropped.forEach(Entity::discard);
        done(helper, player);
    }
}
