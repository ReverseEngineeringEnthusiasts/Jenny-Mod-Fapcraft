package com.trolmastercard.sexmod.gametest;

import com.trolmastercard.sexmod.entity.Action;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.entity.BiaEntity;
import com.trolmastercard.sexmod.entity.LunaEntity;
import com.trolmastercard.sexmod.entity.SceneInput;
import com.trolmastercard.sexmod.form.FormScenes;
import com.trolmastercard.sexmod.form.FormType;
import com.trolmastercard.sexmod.form.PlayerForm;
import com.trolmastercard.sexmod.form.PlayerForms;
import com.trolmastercard.sexmod.registry.ModAttachments;
import com.trolmastercard.sexmod.registry.ModEffects;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

import static com.trolmastercard.sexmod.gametest.ModGameTests.await;
import static com.trolmastercard.sexmod.gametest.ModGameTests.done;
import static com.trolmastercard.sexmod.gametest.ModGameTests.jenny;
import static com.trolmastercard.sexmod.gametest.ModGameTests.player;
import static com.trolmastercard.sexmod.gametest.ModGameTests.test;

/** The horny potion, player forms, and that a scene between two players needs both of them. */
final class FormGameTests {
    private FormGameTests() {
    }

    static void addAll() {
        test("form_pick_needs_the_potion", 40, FormGameTests::pickNeedsThePotion);
        test("form_potion_offers_one_pick", 200, FormGameTests::potionOffersOnePick);
        test("form_potion_on_animals_and_girls", 60, FormGameTests::potionOnOthers);
        test("form_potion_is_brewed", 20, FormGameTests::potionIsBrewed);
        test("form_eyes_and_flight", 60, FormGameTests::eyesAndFlight);
        test("form_clothes", 160, FormGameTests::clothes);
        test("form_scene_needs_both", 60, FormGameTests::sceneNeedsBoth);
        test("form_scene_declined", 40, FormGameTests::sceneDeclined);
        test("form_scene_refusals", 40, FormGameTests::sceneRefusals);
        test("form_scene_owner_leaves", 60, FormGameTests::ownerLeaves);
        test("form_scene_partner_leaves", 60, FormGameTests::partnerLeaves);
        test("form_scene_ends_with_owner", 60, FormGameTests::endsWithOwner);
        test("form_every_scene_starts", 60, FormGameTests::everySceneStarts);
    }

    /** Mock players have no connection that ticks them. */
    private static void keepTicking(GameTestHelper helper, ServerPlayer player, int ticks) {
        if (ticks > 0) {
            player.doTick();
            helper.runAfterDelay(1, () -> keepTicking(helper, player, ticks - 1));
        }
    }

    private static void pickNeedsThePotion(GameTestHelper helper) {
        ServerPlayer player = player(helper, 1.5);
        PlayerForms.pick(player, "jenny");
        helper.assertTrue(PlayerForms.get(player) == null, "a pick without the potion does nothing");
        done(helper, player);
    }

    private static void potionOffersOnePick(GameTestHelper helper) {
        ServerPlayer player = player(helper, 1.5);
        player.addEffect(new MobEffectInstance(ModEffects.HORNY, 3600));
        keepTicking(helper, player, 130);
        helper.runAfterDelay(20, () -> {
            PlayerForms.pick(player, "jenny");
            helper.assertTrue(PlayerForms.get(player) == null, "not before the potion takes effect");
        });
        await(helper, 150, "the potion to wear off", () -> String.valueOf(player.getEffect(ModEffects.HORNY)), () -> !player.hasEffect(ModEffects.HORNY), () -> {
            PlayerForms.pick(player, "manglelie");
            helper.assertTrue(PlayerForms.get(player) == null, "an unknown form is no form");
            PlayerForms.pick(player, "bee");
            helper.assertTrue(PlayerForms.get(player).type() == FormType.BEE, "the pick counts");
            PlayerForms.pick(player, "");
            helper.assertTrue(PlayerForms.get(player) != null, "only one pick per potion");
            PlayerForms.offerPick(player);
            PlayerForms.pick(player, "");
            helper.assertTrue(PlayerForms.get(player) == null, "the next potion can turn them back");
            done(helper, player);
        });
    }

    private static void potionOnOthers(GameTestHelper helper) {
        ServerPlayer player = player(helper, 1.5);
        BaseGirlEntity jenny = jenny(helper);
        Cow cow = helper.spawn(EntityType.COW, new Vec3(-1.5, 1, 0.5));
        jenny.addEffect(new MobEffectInstance(ModEffects.HORNY, 3600));
        cow.addEffect(new MobEffectInstance(ModEffects.HORNY, 3600));
        await(helper, 40, "the cow to fall in love", () -> "" + cow.getInLoveTime(), cow::isInLove, () -> {
            helper.assertFalse(cow.hasEffect(ModEffects.HORNY), "the effect is used up");
            helper.assertTrue(jenny.getCurrentAction() == Action.NULL && !jenny.isInScene(), "a girl is not affected");
            cow.discard();
            jenny.discard();
            done(helper, player);
        });
    }

    private static void potionIsBrewed(GameTestHelper helper) {
        ItemStack brewed = helper.getLevel().potionBrewing().mix(new ItemStack(Items.POPPY), PotionContents.createItemStack(Items.POTION, Potions.MUNDANE));
        helper.assertTrue(brewed.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS).is(ModEffects.HORNY_POTION), "mundane potion + poppy");
        helper.succeed();
    }

    private static void eyesAndFlight(GameTestHelper helper) {
        ServerPlayer player = player(helper, 1.5);
        float eyes = player.getEyeHeight();
        PlayerForms.set(player, FormType.GOBLIN);
        helper.assertTrue(Math.abs(player.getEyeHeight() - 0.75F) < 0.01F, "a goblin's eyes are low: " + player.getEyeHeight());
        helper.assertTrue(player.getBbHeight() > 1.7F, "but the hitbox is still a player's");
        helper.assertTrue(player.getAttributeValue(net.neoforged.neoforge.common.NeoForgeMod.CREATIVE_FLIGHT) == 0, "goblins do not fly");
        PlayerForms.set(player, FormType.BEE);
        helper.assertTrue(player.getAttributeValue(net.neoforged.neoforge.common.NeoForgeMod.CREATIVE_FLIGHT) > 0, "bees do");
        PlayerForms.set(player, null);
        helper.assertTrue(player.getEyeHeight() == eyes, "back to normal");
        helper.assertTrue(player.getAttributeValue(net.neoforged.neoforge.common.NeoForgeMod.CREATIVE_FLIGHT) == 0, "and on the ground");
        done(helper, player);
    }

    private static void clothes(GameTestHelper helper) {
        ServerPlayer player = player(helper, 1.5), kobold = player(helper, -1.5);
        PlayerForms.changeClothes(player);
        PlayerForms.set(player, FormType.JENNY);
        PlayerForms.set(kobold, FormType.KOBOLD);
        PlayerForms.changeClothes(kobold);
        helper.assertTrue(PlayerForms.get(kobold).dressed() && !PlayerForms.get(kobold).changing(), "kobolds stay dressed");
        PlayerForms.changeClothes(player);
        helper.assertTrue(PlayerForms.get(player).changing() && PlayerForms.get(player).dressed(), "it takes a moment");
        keepTicking(helper, player, 130);
        await(helper, 90, "the outfit to change", () -> "" + PlayerForms.get(player), () -> !PlayerForms.get(player).dressed(),
                () -> await(helper, 60, "the change to end", () -> "" + PlayerForms.get(player), () -> !PlayerForms.get(player).changing(), () -> done(helper, player, kobold)));
    }

    // ------------------------------------------------------------------ scenes between players

    private static @Nullable BaseGirlEntity playedBy(ServerPlayer player) {
        List<BaseGirlEntity> girls = player.level().getEntitiesOfClass(BaseGirlEntity.class, player.getBoundingBox().inflate(8.0), girl -> girl.isPlayedBy(player));
        return girls.isEmpty() ? null : girls.getFirst();
    }

    /** Luna, played by {@code luna}, pats {@code partner}'s hand: an accepted scene, handed to {@code then}. */
    private static void accepted(GameTestHelper helper, Scene then) {
        ServerPlayer luna = player(helper, 1.5), partner = player(helper, -0.5);
        PlayerForms.set(luna, FormType.LUNA);
        FormScenes.ask(partner, luna, LunaEntity.HEAD_PAT);
        helper.assertTrue(FormScenes.answer(luna, partner.getGameProfile().name(), true), "there is a request to accept");
        BaseGirlEntity girl = playedBy(luna);
        helper.assertTrue(girl instanceof LunaEntity && girl.isPartner(partner), "accepting starts it");
        then.run(luna, partner, girl);
    }

    private interface Scene {
        void run(ServerPlayer luna, ServerPlayer partner, BaseGirlEntity girl);
    }

    private static void sceneNeedsBoth(GameTestHelper helper) {
        ServerPlayer luna = player(helper, 1.5), partner = player(helper, -0.5);
        PlayerForms.set(luna, FormType.LUNA);
        String name = partner.getGameProfile().name();
        helper.assertFalse(FormScenes.answer(luna, name, true), "nothing to accept yet");
        FormScenes.ask(partner, luna, LunaEntity.HEAD_PAT);
        helper.assertFalse(FormScenes.answer(partner, name, true), "the asker cannot accept for the other");
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(playedBy(luna) == null, "asking alone starts nothing");
            helper.assertFalse(FormScenes.answer(luna, "someone_else", true), "a request of someone else");
            helper.assertTrue(FormScenes.answer(luna, name, true), "her own answer");
            BaseGirlEntity girl = playedBy(luna);
            helper.assertTrue(girl != null && girl.isPartner(partner) && FormScenes.isBusy(luna) && FormScenes.isBusy(partner), "now it starts");
            helper.assertFalse(girl.shouldBeSaved(), "the stand-in is never saved");
            helper.assertFalse(FormScenes.answer(luna, name, true), "a request is good once");
            girl.endScene();
            // the transformed player may ask as well
            FormScenes.ask(luna, partner, LunaEntity.HEAD_PAT);
            helper.assertTrue(FormScenes.answer(partner, name, true) && playedBy(luna) != null, "and the other one accepts");
            playedBy(luna).endScene();
            done(helper, luna, partner);
        });
    }

    private static void sceneDeclined(GameTestHelper helper) {
        ServerPlayer luna = player(helper, 1.5), partner = player(helper, -0.5);
        PlayerForms.set(luna, FormType.LUNA);
        String name = partner.getGameProfile().name();
        FormScenes.ask(partner, luna, LunaEntity.HEAD_PAT);
        helper.assertTrue(FormScenes.answer(luna, name, false), "declining is an answer");
        helper.assertTrue(playedBy(luna) == null, "and starts nothing");
        FormScenes.ask(partner, luna, LunaEntity.HEAD_PAT);
        helper.assertFalse(FormScenes.answer(luna, name, true), "no asking again right after a no");

        luna.setData(ModAttachments.NO_REQUESTS, true);
        ServerPlayer third = player(helper, 0.5);
        FormScenes.ask(third, luna, LunaEntity.HEAD_PAT);
        helper.assertFalse(FormScenes.answer(luna, third.getGameProfile().name(), true), "requests are off");
        done(helper, luna, partner, third);
    }

    private static void sceneRefusals(GameTestHelper helper) {
        ServerPlayer form = player(helper, 1.5), partner = player(helper, -0.5), far = player(helper, 12.0);
        String name = partner.getGameProfile().name();
        FormScenes.ask(partner, form, LunaEntity.HEAD_PAT);
        helper.assertFalse(FormScenes.answer(form, name, true), "neither is transformed");
        for (FormType type : new FormType[] {FormType.KOBOLD, FormType.GOBLIN, FormType.GALATH}) {
            PlayerForms.set(form, type);
            for (String scene : new String[] {"anal", "blowjob", "headpat", "cowgirl"}) {
                FormScenes.ask(partner, form, scene);
                helper.assertFalse(FormScenes.answer(form, name, true), type + " has no scenes");
            }
        }
        PlayerForms.set(form, FormType.LUNA);
        FormScenes.ask(partner, form, "anal");
        helper.assertFalse(FormScenes.answer(form, name, true), "not one of hers");
        FormScenes.ask(far, form, LunaEntity.HEAD_PAT);
        helper.assertFalse(FormScenes.answer(form, name, true), "too far away to ask");
        FormScenes.ask(form, form, LunaEntity.HEAD_PAT);
        helper.assertFalse(FormScenes.answer(form, name, true), "nor oneself");

        FormScenes.ask(partner, form, LunaEntity.HEAD_PAT);
        Vec3 away = helper.absoluteVec(new Vec3(12.5, 1, 0.5));
        partner.setPos(away.x, away.y, away.z);
        FormScenes.answer(form, name, true);
        helper.assertTrue(playedBy(form) == null, "the asker walked off");
        done(helper, form, partner, far);
    }

    private static void ownerLeaves(GameTestHelper helper) {
        accepted(helper, (luna, partner, girl) -> helper.runAfterDelay(10, () -> {
            ServerPlayer stranger = player(helper, 0.5);
            girl.handleSceneInput(stranger, SceneInput.LEAVE);
            girl.handleSceneInput(luna, SceneInput.FINISH);
            helper.assertTrue(girl.isPartner(partner), "a stranger cannot end it and she only has the way out");
            girl.handleSceneInput(luna, SceneInput.LEAVE);
            helper.assertTrue(girl.isRemoved() && !FormScenes.isBusy(partner), "the transformed player can leave");
            helper.assertTrue(PlayerForms.get(luna) != null, "and is still transformed");
            done(helper, luna, partner, stranger);
        }));
    }

    private static void partnerLeaves(GameTestHelper helper) {
        accepted(helper, (luna, partner, girl) -> helper.runAfterDelay(10, () -> {
            girl.handleSceneInput(partner, SceneInput.LEAVE);
            helper.assertTrue(girl.isRemoved() && !FormScenes.isBusy(luna), "the partner can leave");
            done(helper, luna, partner);
        }));
    }

    private static void endsWithOwner(GameTestHelper helper) {
        accepted(helper, (luna, partner, girl) -> {
            PlayerForm form = PlayerForms.get(luna);
            helper.getLevel().getServer().getPlayerList().remove(luna);
            await(helper, 40, "the stand-in to go", () -> form + " " + girl.getCurrentAction(), girl::isRemoved, () -> done(helper, partner));
        });
    }

    /** Every scene on offer has a start; the ones that need a bed end at once without one. */
    private static void everySceneStarts(GameTestHelper helper) {
        ServerPlayer owner = player(helper, 1.5), partner = player(helper, -0.5);
        String name = partner.getGameProfile().name();
        for (FormType type : FormType.values()) {
            for (String scene : type.scenes) {
                PlayerForms.set(owner, type);
                FormScenes.ask(partner, owner, scene);
                helper.assertTrue(FormScenes.answer(owner, name, true), type + " " + scene + " can be asked for");
                BaseGirlEntity girl = playedBy(owner);
                boolean needsBed = type == FormType.ELLIE && !scene.equals("facefuck");
                helper.assertTrue(girl != null && (needsBed || girl.isInScene() && girl.getCurrentAction() != Action.NULL), type + " " + scene + " starts");
                if (girl instanceof BiaEntity && !scene.equals(BiaEntity.HEAD_PAT)) {
                    helper.assertTrue(girl.getCurrentAction() == Action.TALK_RESPONSE && girl.options(partner).isEmpty(), "no second choice after the agreed one");
                }
                girl.endScene();
                Vec3 back = helper.absoluteVec(new Vec3(0.0, 1, 0.5));
                partner.setPos(back.x, back.y, back.z);
                helper.assertTrue(girl.isRemoved(), "and leaves nobody behind");
            }
        }
        done(helper, owner, partner);
    }
}
