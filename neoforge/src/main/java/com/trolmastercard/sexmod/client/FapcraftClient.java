package com.trolmastercard.sexmod.client;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.client.render.ArmorBones;
import com.trolmastercard.sexmod.client.render.GirlGeoModel;
import com.trolmastercard.sexmod.client.render.GirlRenderer;
import com.trolmastercard.sexmod.client.scene.ClientScene;
import com.trolmastercard.sexmod.client.screen.GirlActionScreen;
import com.trolmastercard.sexmod.client.screen.GirlEquipmentScreen;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.registry.ModEntities;
import com.trolmastercard.sexmod.registry.ModMenus;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Client entry point: renderers, the action menu hook and the client side of scenes. */
@Mod(value = Fapcraft.MOD_ID, dist = Dist.CLIENT)
public final class FapcraftClient {
    public FapcraftClient(IEventBus modBus) {
        modBus.addListener(FapcraftClient::registerRenderers);
        modBus.addListener(FapcraftClient::registerScreens);
        ClientScene.register(modBus);
        BaseGirlEntity.openActionScreen = girl -> Minecraft.getInstance().setScreen(new GirlActionScreen(girl));
    }

    private static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.GIRL_EQUIPMENT.get(), GirlEquipmentScreen::new);
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.JENNY.get(), context -> new GirlRenderer<>(context, "jenny", ArmorBones.JENNY));
        event.registerEntityRenderer(ModEntities.ELLIE.get(),
                context -> new GirlRenderer<>(context, "ellie", new GirlGeoModel<>("ellie", "dressed", "nude"), ArmorBones.ELLIE));
        event.registerEntityRenderer(ModEntities.BIA.get(), context -> new GirlRenderer<>(context, "bia", ArmorBones.BIA));
        // 1.12.2 used outfit 1 (armored.geo) as her dressed model; dressed.geo was never shown.
        event.registerEntityRenderer(ModEntities.SLIME_GIRL.get(),
                context -> new GirlRenderer<>(context, "slime", new GirlGeoModel<>("slime", "armored", "nude"), ArmorBones.SLIME));
        event.registerEntityRenderer(ModEntities.BEE.get(),
                context -> new GirlRenderer<>(context, "bee", new GirlGeoModel<>("bee", "armored", "bee"), ArmorBones.NONE));
        // Luna's assets are named "cat"; 1.12.2 used the same geometry for both outfits.
        event.registerEntityRenderer(ModEntities.LUNA.get(),
                context -> new GirlRenderer<>(context, "cat", new GirlGeoModel<>("cat", "cat", "cat"), ArmorBones.LUNA));
    }
}
