package com.trolmastercard.sexmod.entity;

import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.equipment.Equippable;

/**
 * A girl's six equipment slots (1.12.2's {@code GirlEquipmentSlot}): weapon, bow and the four
 * armor pieces. They live in the vanilla equipment slots, so they sync to clients, save and
 * drop on death without extra code: the weapon in the main hand, the bow in the off hand.
 */
public enum GirlEquipment {
    WEAPON(EquipmentSlot.MAINHAND),
    BOW(EquipmentSlot.OFFHAND),
    HELMET(EquipmentSlot.HEAD),
    CHEST(EquipmentSlot.CHEST),
    LEGS(EquipmentSlot.LEGS),
    BOOTS(EquipmentSlot.FEET);

    public final EquipmentSlot slot;

    GirlEquipment(EquipmentSlot slot) {
        this.slot = slot;
    }

    /** Whether {@code stack} may go into this slot: a sword or tool, a bow, or matching armor. */
    public boolean accepts(ItemStack stack) {
        if (stack.isEmpty()) {
            return true;
        }
        return switch (this) {
            case WEAPON -> stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES) || stack.is(ItemTags.PICKAXES)
                    || stack.is(ItemTags.SHOVELS) || stack.is(ItemTags.HOES) || stack.is(Items.TRIDENT) || stack.is(Items.MACE);
            case BOW -> stack.getItem() instanceof BowItem;
            default -> this.isArmorFor(stack);
        };
    }

    /**
     * 1.12.2 took only {@code ItemArmor} of the slot's type. Here: equippable in this slot and
     * giving armor points there, so elytra, carved pumpkins and heads stay out.
     */
    private boolean isArmorFor(ItemStack stack) {
        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
        if (equippable == null || equippable.slot() != this.slot || !this.slot.isArmor()) {
            return false;
        }
        ItemAttributeModifiers modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        for (ItemAttributeModifiers.Entry entry : modifiers.modifiers()) {
            if (entry.attribute().value() == Attributes.ARMOR.value() && entry.slot().test(this.slot)) {
                return true;
            }
        }
        return false;
    }
}
