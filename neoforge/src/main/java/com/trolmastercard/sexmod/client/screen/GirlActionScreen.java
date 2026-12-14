package com.trolmastercard.sexmod.client.screen;

import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.entity.GirlOption;
import com.trolmastercard.sexmod.network.RequestGirlActionPayload;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.List;

/**
 * The girl's action menu. It only sends the picked option id; the server re-checks
 * everything (range, owner, busy, price) and charges the price itself.
 */
public class GirlActionScreen extends Screen {
    private static final int BUTTON_WIDTH = 160;
    private static final int BUTTON_HEIGHT = 20;
    private static final int GAP = 4;

    private final BaseGirlEntity girl;

    public GirlActionScreen(BaseGirlEntity girl) {
        super(girl.getDisplayName());
        this.girl = girl;
    }

    @Override
    protected void init() {
        List<GirlOption> options = this.girl.options(this.minecraft.player);
        int total = (options.size() + 1) * (BUTTON_HEIGHT + GAP);
        int x = (this.width - BUTTON_WIDTH) / 2;
        int y = (this.height - total) / 2 + 10;
        for (GirlOption option : options) {
            Button button = Button.builder(option.label(), b -> this.pick(option))
                    .bounds(x, y, BUTTON_WIDTH, BUTTON_HEIGHT)
                    .tooltip(Tooltip.create(Component.translatable("screen.sexmod.price", GirlOption.describe(option.price()))))
                    .build();
            this.addRenderableWidget(button);
            y += BUTTON_HEIGHT + GAP;
        }
        this.addRenderableWidget(Button.builder(Component.translatable("screen.sexmod.cancel"), b -> this.onClose())
                .bounds(x, y, BUTTON_WIDTH, BUTTON_HEIGHT)
                .build());
    }

    private void pick(GirlOption option) {
        ClientPacketDistributor.sendToServer(new RequestGirlActionPayload(this.girl.getId(), option.id()));
        this.onClose();
    }

    @Override
    public void tick() {
        if (!this.girl.isAlive() || this.girl.distanceToSqr(this.minecraft.player) > BaseGirlEntity.INTERACT_RANGE * BaseGirlEntity.INTERACT_RANGE) {
            this.onClose();
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        Component title = Component.translatable("screen.sexmod.girl_actions", this.minecraft.player.getDisplayName());
        int top = this.children().isEmpty() ? this.height / 2 : ((Button) this.children().get(0)).getY() - 16;
        graphics.text(this.font, title, (this.width - this.font.width(title)) / 2, top, 0xFFFFFFFF);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
