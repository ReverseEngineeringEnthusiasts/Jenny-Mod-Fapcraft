package com.trolmastercard.sexmod.client;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.client.render.GirlRenderer;
import com.trolmastercard.sexmod.client.screen.GirlActionScreen;
import com.trolmastercard.sexmod.entity.Action;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.entity.SceneInput;
import com.trolmastercard.sexmod.network.SceneInputPayload;
import com.trolmastercard.sexmod.registry.ModEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

/** Client entry point: renderers, the action menu hook and scene key input. */
@Mod(value = Fapcraft.MOD_ID, dist = Dist.CLIENT)
public final class FapcraftClient {
    private boolean sneakWasDown;
    private boolean jumpWasDown;

    public FapcraftClient(IEventBus modBus) {
        modBus.addListener(FapcraftClient::registerRenderers);
        NeoForge.EVENT_BUS.addListener(this::onClientTick);
        BaseGirlEntity.openActionScreen = girl -> Minecraft.getInstance().setScreen(new GirlActionScreen(girl));
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.JENNY.get(), context -> new GirlRenderer<>(context, "jenny"));
    }

    /** Sends sneak (faster) and jump (finish) presses to the girl we are in a scene with. */
    private void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.screen != null) {
            this.sneakWasDown = this.jumpWasDown = false;
            return;
        }
        boolean sneak = minecraft.options.keyShift.isDown();
        boolean jump = minecraft.options.keyJump.isDown();
        BaseGirlEntity girl = sceneGirl(player);
        if (girl != null && girl.getCurrentAction().hasPlayer) {
            if (sneak && !this.sneakWasDown) {
                ClientPacketDistributor.sendToServer(new SceneInputPayload(girl.getId(), SceneInput.FASTER));
            }
            if (jump && !this.jumpWasDown) {
                ClientPacketDistributor.sendToServer(new SceneInputPayload(girl.getId(), SceneInput.FINISH));
            }
        }
        this.sneakWasDown = sneak;
        this.jumpWasDown = jump;
    }

    private static @Nullable BaseGirlEntity sceneGirl(LocalPlayer player) {
        for (BaseGirlEntity girl : player.level().getEntitiesOfClass(BaseGirlEntity.class, player.getBoundingBox().inflate(BaseGirlEntity.SCENE_LEASH))) {
            if (girl.isPartner(player) && girl.getCurrentAction() != Action.NULL) {
                return girl;
            }
        }
        return null;
    }
}
