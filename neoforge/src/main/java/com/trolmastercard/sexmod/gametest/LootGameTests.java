package com.trolmastercard.sexmod.gametest;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.registry.ModItems;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

import static com.trolmastercard.sexmod.gametest.ModGameTests.test;

/** Allie's lamp in chests and what the girls drop. */
final class LootGameTests {
    private LootGameTests() {
    }

    static void addAll() {
        test("lamp_in_chest_loot", 20, LootGameTests::lampInChests);
        test("girl_drops", 20, LootGameTests::girlDrops);
    }

    /** How many of 300 rolls of a chest table hold {@code item}. */
    private static int chests(GameTestHelper helper, ResourceKey<LootTable> key, Item item) {
        LootTable table = helper.getLevel().getServer().reloadableRegistries().getLootTable(key);
        LootParams params = new LootParams.Builder(helper.getLevel()).withParameter(LootContextParams.ORIGIN, Vec3.ZERO).create(LootContextParamSets.CHEST);
        int found = 0;
        for (int i = 0; i < 300; i++) {
            found += table.getRandomItems(params, i + 1L).stream().anyMatch(stack -> stack.is(item)) ? 1 : 0;
        }
        return found;
    }

    private static void lampInChests(GameTestHelper helper) {
        for (var key : java.util.List.of(BuiltInLootTables.SIMPLE_DUNGEON, BuiltInLootTables.ABANDONED_MINESHAFT,
                BuiltInLootTables.DESERT_PYRAMID, BuiltInLootTables.WOODLAND_MANSION)) {
            int found = chests(helper, key, ModItems.ALLIES_LAMP.get());
            helper.assertTrue(found > 30 && found < 200, key.identifier() + " has the lamp in " + found + " of 300 chests");
        }
        helper.assertTrue(chests(helper, BuiltInLootTables.IGLOO_CHEST, ModItems.ALLIES_LAMP.get()) == 0, "other chests have none");
        helper.succeed();
    }

    private static void girlDrops(GameTestHelper helper) {
        LootParams params = new LootParams.Builder(helper.getLevel()).create(LootContextParamSets.EMPTY);
        Map.of("jenny", Items.PORKCHOP, "ellie", Items.BEEF, "slime_girl", Items.SLIME_BALL, "bia", Items.STRING, "galath", Items.LEATHER)
                .forEach((girl, drop) -> {
                    LootTable table = helper.getLevel().getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE,
                            Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "entities/" + girl)));
                    boolean found = false;
                    for (int i = 0; i < 20 && !found; i++) {
                        found = table.getRandomItems(params, i + 1L).stream().map(ItemStack::getItem).anyMatch(drop::equals);
                    }
                    helper.assertTrue(found, girl + " drops " + drop);
                });
        helper.succeed();
    }
}
