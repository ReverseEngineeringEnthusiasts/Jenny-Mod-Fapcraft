package com.trolmastercard.sexmod.client.screen;

import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.network.FormActionPayload;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.List;

/** What to ask {@code target}, another player, for. The server passes it on; they have to accept. */
public class FormMenuScreen extends Screen {
    private static final int WIDTH = 160, HEIGHT = 20, STEP = 24;
    private final Player target;
    private final List<String> scenes;

    public FormMenuScreen(Player target, List<String> scenes) {
        super(Component.translatable("screen.sexmod.ask_player", target.getDisplayName()));
        this.target = target;
        this.scenes = scenes;
    }

    private int top() {
        return (this.height - (this.scenes.size() + 1) * STEP) / 2 + 10;
    }

    @Override
    protected void init() {
        int x = (this.width - WIDTH) / 2, y = this.top();
        for (String scene : this.scenes) {
            this.addRenderableWidget(Button.builder(Component.translatable("action.names." + scene), button -> {
                ClientPacketDistributor.sendToServer(new FormActionPayload(this.target.getId(), scene));
                this.onClose();
            }).bounds(x, y, WIDTH, HEIGHT).build());
            y += STEP;
        }
        this.addRenderableWidget(Button.builder(Component.translatable("screen.sexmod.cancel"), button -> this.onClose()).bounds(x, y, WIDTH, HEIGHT).build());
    }

    @Override
    public void tick() {
        if (!this.target.isAlive() || this.target.distanceToSqr(this.minecraft.player) > BaseGirlEntity.INTERACT_RANGE * BaseGirlEntity.INTERACT_RANGE) {
            this.onClose();
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(this.font, this.title, this.width / 2, this.top() - 16, 0xFFFFFFFF);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
