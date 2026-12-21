package com.trolmastercard.sexmod.registry;

import com.trolmastercard.sexmod.item.GirlWandItem;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.item.AlliesLampItem;
import com.trolmastercard.sexmod.item.DragonStaffItem;
import com.trolmastercard.sexmod.item.GalathCoinItem;
import com.trolmastercard.sexmod.item.TribeEggItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Fapcraft.MOD_ID);

    public static final DeferredItem<SpawnEggItem> JENNY_SPAWN_EGG = ITEMS.registerItem(
            "jenny_spawn_egg", SpawnEggItem::new, props -> props.spawnEgg(ModEntities.JENNY.get()));
    public static final DeferredItem<SpawnEggItem> ELLIE_SPAWN_EGG = ITEMS.registerItem(
            "ellie_spawn_egg", SpawnEggItem::new, props -> props.spawnEgg(ModEntities.ELLIE.get()));

    public static final DeferredItem<SpawnEggItem> BIA_SPAWN_EGG = ITEMS.registerItem(
            "bia_spawn_egg", SpawnEggItem::new, props -> props.spawnEgg(ModEntities.BIA.get()));

    public static final DeferredItem<SpawnEggItem> SLIME_GIRL_SPAWN_EGG = ITEMS.registerItem(
            "slime_girl_spawn_egg", SpawnEggItem::new, props -> props.spawnEgg(ModEntities.SLIME_GIRL.get()));

    public static final DeferredItem<SpawnEggItem> BEE_SPAWN_EGG = ITEMS.registerItem(
            "bee_spawn_egg", SpawnEggItem::new, props -> props.spawnEgg(ModEntities.BEE.get()));

    public static final DeferredItem<SpawnEggItem> LUNA_SPAWN_EGG = ITEMS.registerItem(
            "luna_spawn_egg", SpawnEggItem::new, props -> props.spawnEgg(ModEntities.LUNA.get()));

    public static final DeferredItem<AlliesLampItem> ALLIES_LAMP = ITEMS.registerItem("allies_lamp", AlliesLampItem::new);

    public static final DeferredItem<SpawnEggItem> GALATH_SPAWN_EGG = ITEMS.registerItem(
            "galath_spawn_egg", SpawnEggItem::new, props -> props.spawnEgg(ModEntities.GALATH.get()));

    public static final DeferredItem<GalathCoinItem> GALATH_COIN = ITEMS.registerItem("galath_coin", GalathCoinItem::new);

    public static final DeferredItem<SpawnEggItem> GOBLIN_SPAWN_EGG = ITEMS.registerItem(
            "goblin_spawn_egg", SpawnEggItem::new, props -> props.spawnEgg(ModEntities.GOBLIN.get()));

    public static final DeferredItem<TribeEggItem> TRIBE_EGG = ITEMS.registerItem("tribe_egg", TribeEggItem::new);
    public static final DeferredItem<DragonStaffItem> DRAGON_STAFF = ITEMS.registerItem("dragon_staff", DragonStaffItem::new);

    public static final DeferredItem<GirlWandItem> GIRL_WAND = ITEMS.registerItem("girl_wand", GirlWandItem::new);

    private ModItems() {
    }

    static void addToCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(new ItemStack(JENNY_SPAWN_EGG.get()));
            event.accept(new ItemStack(ELLIE_SPAWN_EGG.get()));
            event.accept(new ItemStack(BIA_SPAWN_EGG.get()));
            event.accept(new ItemStack(SLIME_GIRL_SPAWN_EGG.get()));
            event.accept(new ItemStack(BEE_SPAWN_EGG.get()));
            event.accept(new ItemStack(LUNA_SPAWN_EGG.get()));
            event.accept(new ItemStack(GALATH_SPAWN_EGG.get()));
            event.accept(new ItemStack(GOBLIN_SPAWN_EGG.get()));
            event.accept(new ItemStack(TRIBE_EGG.get()));
        }
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(new ItemStack(ALLIES_LAMP.get()));
            event.accept(new ItemStack(GALATH_COIN.get()));
            event.accept(new ItemStack(DRAGON_STAFF.get()));
            event.accept(new ItemStack(GIRL_WAND.get()));
        }
    }
}
