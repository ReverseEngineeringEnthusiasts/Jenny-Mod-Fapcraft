package com.trolmastercard.sexmod.menu;

import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.entity.GirlEquipment;
import com.trolmastercard.sexmod.registry.ModMenus;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * A girl's equipment: weapon, bow and four armor slots above the player inventory, laid out like
 * 1.12.2's {@code GirlEquipmentContainer} on {@code girlinventory.png}.
 * <p>
 * The server menu edits the girl's equipment slots directly (no client upload, unlike 1.12.2's
 * {@code UploadGirlInventoryPacket}); the client menu works on a plain container that the menu
 * sync fills.
 */
public class GirlEquipmentMenu extends AbstractContainerMenu {
    public static final int GIRL_SLOTS = GirlEquipment.values().length;
    /** Furthest the player may be from her while the menu stays open. */
    private static final double MAX_DISTANCE = 8.0;

    private final Container equipment;
    private final @Nullable BaseGirlEntity girl;

    /** Client side, from the open-menu packet. */
    public static GirlEquipmentMenu client(int id, Inventory inventory) {
        return new GirlEquipmentMenu(id, inventory, new SimpleContainer(GIRL_SLOTS), null);
    }

    /** Server side, on the girl herself. */
    public static GirlEquipmentMenu server(int id, Inventory inventory, BaseGirlEntity girl) {
        return new GirlEquipmentMenu(id, inventory, new GirlContainer(girl), girl);
    }

    private GirlEquipmentMenu(int id, Inventory inventory, Container equipment, @Nullable BaseGirlEntity girl) {
        super(ModMenus.GIRL_EQUIPMENT.get(), id);
        this.equipment = equipment;
        this.girl = girl;

        int[] xs = {31, 50, 72, 91, 110, 129};
        for (GirlEquipment piece : GirlEquipment.values()) {
            this.addSlot(new Slot(equipment, piece.ordinal(), xs[piece.ordinal()], 8) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return piece.accepts(stack);
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 32 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, 8 + col * 18, 90));
        }
    }

    @Override
    public boolean stillValid(Player player) {
        BaseGirlEntity girl = this.girl;
        if (girl == null) {
            return true; // client copy; the server decides
        }
        return girl.isAlive() && player.getUUID().equals(girl.getMaster()) && girl.distanceToSqr(player) <= MAX_DISTANCE * MAX_DISTANCE;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < GIRL_SLOTS) {
            if (!this.moveItemStackTo(stack, GIRL_SLOTS, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            boolean moved = false;
            for (GirlEquipment piece : GirlEquipment.values()) {
                Slot target = this.slots.get(piece.ordinal());
                if (!target.hasItem() && piece.accepts(stack)) {
                    target.setByPlayer(stack.split(1));
                    moved = true;
                    break;
                }
            }
            if (!moved) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    /** The girl's equipment slots as a container. */
    private static final class GirlContainer implements Container {
        private final BaseGirlEntity girl;

        GirlContainer(BaseGirlEntity girl) {
            this.girl = girl;
        }

        private static GirlEquipment piece(int slot) {
            return GirlEquipment.values()[slot];
        }

        @Override
        public int getContainerSize() {
            return GIRL_SLOTS;
        }

        @Override
        public boolean isEmpty() {
            for (GirlEquipment piece : GirlEquipment.values()) {
                if (!this.girl.getItemBySlot(piece.slot).isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public ItemStack getItem(int slot) {
            return this.girl.getItemBySlot(piece(slot).slot);
        }

        @Override
        public ItemStack removeItem(int slot, int count) {
            ItemStack current = this.getItem(slot);
            if (current.isEmpty() || count <= 0) {
                return ItemStack.EMPTY;
            }
            ItemStack taken = current.split(count);
            this.setItem(slot, current);
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            ItemStack current = this.getItem(slot);
            this.setItem(slot, ItemStack.EMPTY);
            return current;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            this.girl.setItemSlot(piece(slot).slot, stack);
        }

        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            return piece(slot).accepts(stack);
        }

        @Override
        public void setChanged() {
        }

        @Override
        public boolean stillValid(Player player) {
            return this.girl.isAlive();
        }

        @Override
        public void clearContent() {
            for (GirlEquipment piece : GirlEquipment.values()) {
                this.girl.setItemSlot(piece.slot, ItemStack.EMPTY);
            }
        }
    }
}
