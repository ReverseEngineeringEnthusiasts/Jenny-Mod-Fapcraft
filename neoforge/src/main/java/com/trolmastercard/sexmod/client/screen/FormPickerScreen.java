package com.trolmastercard.sexmod.client.screen;

import com.trolmastercard.sexmod.client.ClientForms;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.form.FormType;
import com.trolmastercard.sexmod.network.PickFormPayload;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** The horny potion's picker (1.12.2's {@code GirlSelectionScreen}): every form, and the player's own body last. */
public class FormPickerScreen extends Screen {
    private static final int SIZE = 60, BOX = 70;
    private final LivingEntity[] previews = new LivingEntity[FormType.values().length + 1];
    private int index;

    public FormPickerScreen() {
        super(Component.translatable("screen.sexmod.pick_form"));
    }

    @Override
    protected void init() {
        for (FormType type : FormType.values()) {
            if (this.previews[type.ordinal()] == null) {
                BaseGirlEntity girl = ClientForms.create(this.minecraft.level, type, type.randomLook(this.minecraft.level.getRandom()));
                this.previews[type.ordinal()] = girl;
            }
        }
        this.previews[this.previews.length - 1] = this.minecraft.player;
        int x = this.width / 2, y = this.height / 2;
        this.addRenderableWidget(Button.builder(Component.literal("<"), button -> this.turn(-1)).bounds(x - 80, y - 10, 20, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal(">"), button -> this.turn(1)).bounds(x + 60, y - 10, 20, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("screen.sexmod.pick"), button -> {
            ClientPacketDistributor.sendToServer(new PickFormPayload(this.index < FormType.values().length ? FormType.values()[this.index].getSerializedName() : ""));
            this.onClose();
        }).bounds(x - 40, y + BOX + 10, 80, 20).build());
    }

    public void turn(int by) {
        this.index = Math.floorMod(this.index + by, this.previews.length);
    }

    @Override
    public void tick() {
        LivingEntity preview = this.previews[this.index];
        if (preview != null && preview != this.minecraft.player) {
            preview.tickCount++;
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int x = this.width / 2, y = this.height / 2;
        LivingEntity preview = this.previews[this.index];
        graphics.centeredText(this.font, this.title, x, y - BOX - 28, 0xFFFFFFFF);
        if (preview != null) {
            graphics.centeredText(this.font, preview == this.minecraft.player ? Component.translatable("screen.sexmod.own_body") : preview.getType().getDescription(),
                    x, y - BOX - 12, 0xFFFFD0E0);
            InventoryScreen.extractEntityInInventoryFollowsMouse(graphics, x - 50, y - BOX, x + 50, y + BOX, SIZE, 0.0F, mouseX, mouseY, preview);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
