package com.trolmastercard.sexmod.menu;

import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.entity.GirlEquipment;
import com.trolmastercard.sexmod.entity.LunaEntity;
import com.trolmastercard.sexmod.registry.ModMenus;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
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
    /** Luna's fishing rod; its slot comes after all others. */
    private final @Nullable Container rod;

    /** Client side, from the open-menu packet. */
    public static GirlEquipmentMenu client(int id, Inventory inventory) {
        return new GirlEquipmentMenu(ModMenus.GIRL_EQUIPMENT.get(), id, inventory, new SimpleContainer(GIRL_SLOTS), null, null);
    }

    /** Client side, for Luna. */
    public static GirlEquipmentMenu clientWithRod(int id, Inventory inventory) {
        return new GirlEquipmentMenu(ModMenus.LUNA_EQUIPMENT.get(), id, inventory, new SimpleContainer(GIRL_SLOTS), null, new SimpleContainer(1));
    }

    /** Server side, on the girl herself. */
    public static GirlEquipmentMenu server(int id, Inventory inventory, BaseGirlEntity girl) {
        Container rod = girl instanceof LunaEntity luna ? new RodContainer(luna) : null;
        return new GirlEquipmentMenu(rod == null ? ModMenus.GIRL_EQUIPMENT.get() : ModMenus.LUNA_EQUIPMENT.get(), id, inventory, new GirlContainer(girl), girl, rod);
    }

    private GirlEquipmentMenu(MenuType<?> type, int id, Inventory inventory, Container equipment, @Nullable BaseGirlEntity girl, @Nullable Container rod) {
        super(type, id);
        this.rod = rod;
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
        if (rod != null) {
            this.addSlot(new Slot(rod, 0, 12, 8) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return LunaEntity.isRod(stack);
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }
            });
        }
    }

    public boolean hasRod() {
        return this.rod != null;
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
        int rodSlot = this.hasRod() ? this.slots.size() - 1 : this.slots.size();
        if (index < GIRL_SLOTS || index == rodSlot) {
            if (!this.moveItemStackTo(stack, GIRL_SLOTS, rodSlot, true)) {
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
            if (!moved && this.hasRod() && !this.slots.get(rodSlot).hasItem() && LunaEntity.isRod(stack)) {
                this.slots.get(rodSlot).setByPlayer(stack.split(1));
                moved = true;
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

    /** Luna's rod as a container. */
    private static final class RodContainer extends SimpleContainer {
        private final LunaEntity luna;

        RodContainer(LunaEntity luna) {
            super(luna.getRod());
            this.luna = luna;
        }

        @Override
        public void setChanged() {
            super.setChanged();
            this.luna.setRod(this.getItem(0));
        }

        @Override
        public boolean stillValid(Player player) {
            return this.luna.isAlive();
        }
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
