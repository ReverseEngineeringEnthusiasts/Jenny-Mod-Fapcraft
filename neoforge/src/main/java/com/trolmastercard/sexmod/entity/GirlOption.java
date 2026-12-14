package com.trolmastercard.sexmod.entity;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * One entry of a girl's action menu.
 *
 * @param id             stable id sent over the network and used as the translation key suffix
 *                       ({@code action.names.<id>})
 * @param price          items the server takes from the player first; empty means free
 * @param needsPartner   whether the player takes part in the scene
 */
public record GirlOption(String id, List<ItemStack> price, boolean needsPartner) {
    public Component label() {
        return Component.translatable("action.names." + this.id);
    }

    public static Component describe(List<ItemStack> price) {
        if (price.isEmpty()) {
            return Component.translatable("screen.sexmod.free");
        }
        var text = Component.empty();
        for (int i = 0; i < price.size(); i++) {
            ItemStack stack = price.get(i);
            if (i > 0) {
                text.append(", ");
            }
            text.append(stack.getCount() + "x ").append(stack.getHoverName());
        }
        return text;
    }

    /** Removes {@code price} from the player's inventory, all or nothing. */
    public static boolean takePrice(ServerPlayer player, List<ItemStack> price) {
        Inventory inventory = player.getInventory();
        for (ItemStack wanted : price) {
            if (count(inventory, wanted) < wanted.getCount()) {
                return false;
            }
        }
        for (ItemStack wanted : price) {
            int remaining = wanted.getCount();
            for (int slot = 0; slot < inventory.getContainerSize() && remaining > 0; slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (ItemStack.isSameItemSameComponents(stack, wanted)) {
                    int taken = Math.min(remaining, stack.getCount());
                    stack.shrink(taken);
                    remaining -= taken;
                }
            }
        }
        inventory.setChanged();
        return true;
    }

    private static int count(Inventory inventory, ItemStack wanted) {
        int total = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (ItemStack.isSameItemSameComponents(stack, wanted)) {
                total += stack.getCount();
            }
        }
        return total;
    }
}
