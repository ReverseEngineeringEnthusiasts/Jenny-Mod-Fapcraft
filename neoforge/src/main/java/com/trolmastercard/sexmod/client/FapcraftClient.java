package com.trolmastercard.sexmod.client;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.client.render.GirlRenderer;
import com.trolmastercard.sexmod.client.scene.ClientScene;
import com.trolmastercard.sexmod.client.screen.GirlActionScreen;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.registry.ModEntities;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Client entry point: renderers, the action menu hook and the client side of scenes. */
@Mod(value = Fapcraft.MOD_ID, dist = Dist.CLIENT)
public final class FapcraftClient {
    public FapcraftClient(IEventBus modBus) {
        modBus.addListener(FapcraftClient::registerRenderers);
        ClientScene.register(modBus);
        BaseGirlEntity.openActionScreen = girl -> Minecraft.getInstance().setScreen(new GirlActionScreen(girl));
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.JENNY.get(), context -> new GirlRenderer<>(context, "jenny"));
    }
}
