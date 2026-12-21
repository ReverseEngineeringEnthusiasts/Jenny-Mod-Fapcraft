package com.trolmastercard.sexmod.client.screen;

import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.entity.KoboldEntity;
import com.trolmastercard.sexmod.network.ClaimTribePayload;
import com.trolmastercard.sexmod.tribe.Tribe;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** Names a wild tribe to claim it. The server checks everything again ({@link Tribe#claim}). */
public class ClaimTribeScreen extends Screen {
    private static final int WIDTH = 160;
    private final KoboldEntity kobold;
    private EditBox name;

    public ClaimTribeScreen(KoboldEntity kobold) {
        super(Component.translatable("screen.sexmod.claim_tribe"));
        this.kobold = kobold;
    }

    @Override
    protected void init() {
        int x = (this.width - WIDTH) / 2, y = this.height / 2 - 20;
        String typed = this.name == null ? "" : this.name.getValue();
        this.name = new EditBox(this.font, x, y, WIDTH, 20, this.title);
        this.name.setMaxLength(Tribe.MAX_NAME);
        Button claim = Button.builder(Component.translatable("screen.sexmod.claim_tribe.done"), button -> {
            ClientPacketDistributor.sendToServer(new ClaimTribePayload(this.kobold.getId(), this.name.getValue().strip()));
            this.onClose();
        }).bounds(x, y + 26, WIDTH / 2 - 2, 20).build();
        this.name.setResponder(text -> claim.active = !text.isBlank());
        this.name.setValue(typed);
        claim.active = !typed.isBlank();
        this.addRenderableWidget(this.name);
        this.addRenderableWidget(claim);
        this.addRenderableWidget(Button.builder(Component.translatable("screen.sexmod.cancel"), button -> this.onClose())
                .bounds(x + WIDTH / 2 + 2, y + 26, WIDTH / 2 - 2, 20).build());
        this.setInitialFocus(this.name);
    }

    @Override
    public void tick() {
        if (!this.kobold.isAlive() || this.kobold.distanceToSqr(this.minecraft.player) > BaseGirlEntity.INTERACT_RANGE * BaseGirlEntity.INTERACT_RANGE) {
            this.onClose();
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(this.font, this.title, this.width / 2, this.height / 2 - 36, 0xFFFFFFFF);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
