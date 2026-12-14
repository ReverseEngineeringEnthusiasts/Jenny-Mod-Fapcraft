package com.trolmastercard.sexmod.client.screen;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.menu.GirlEquipmentMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/**
 * Her equipment: weapon, bow and four armor slots over the player's inventory, drawn from the
 * 1.12.2 {@code girlinventory.png}. Plain menu clicks only: the server menu checks every slot.
 */
public class GirlEquipmentScreen extends AbstractContainerScreen<GirlEquipmentMenu> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "textures/gui/girlinventory.png");
    private static final int U = 33;
    private static final int V = 16;

    public GirlEquipmentScreen(GirlEquipmentMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 114);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, this.leftPos, this.topPos, U, V, this.imageWidth, this.imageHeight, 256, 256);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        // 1.12.2 drew no labels; the texture has no room for them
    }
}
