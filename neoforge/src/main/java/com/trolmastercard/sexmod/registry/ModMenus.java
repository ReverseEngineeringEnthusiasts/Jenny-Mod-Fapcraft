package com.trolmastercard.sexmod.registry;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.menu.GirlEquipmentMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Fapcraft.MOD_ID);

    public static final DeferredHolder<MenuType<?>, MenuType<GirlEquipmentMenu>> GIRL_EQUIPMENT = MENUS.register("girl_equipment",
            () -> IMenuTypeExtension.create((id, inventory, extra) -> GirlEquipmentMenu.client(id, inventory)));

    /** Luna's, with her fishing rod. */
    public static final DeferredHolder<MenuType<?>, MenuType<GirlEquipmentMenu>> LUNA_EQUIPMENT = MENUS.register("luna_equipment",
            () -> IMenuTypeExtension.create((id, inventory, extra) -> GirlEquipmentMenu.clientWithRod(id, inventory)));

    private ModMenus() {
    }
}
