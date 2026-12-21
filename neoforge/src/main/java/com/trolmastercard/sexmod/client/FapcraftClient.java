package com.trolmastercard.sexmod.client;

import com.trolmastercard.sexmod.item.GirlWandItem;
import com.trolmastercard.sexmod.client.screen.GirlEditorScreen;
import com.trolmastercard.sexmod.client.render.PointsAtGirl;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.client.render.ArmorBones;
import com.trolmastercard.sexmod.client.render.GirlGeoModel;
import com.trolmastercard.sexmod.client.render.CoinGeoModel;
import com.trolmastercard.sexmod.client.render.EnergyBallRenderer;
import com.trolmastercard.sexmod.client.render.GalathLayer;
import com.trolmastercard.sexmod.client.render.GirlRenderer;
import com.trolmastercard.sexmod.client.render.LunaHookRenderer;
import com.trolmastercard.sexmod.client.render.GoblinLayer;
import com.trolmastercard.sexmod.client.scene.ClientScene;
import com.trolmastercard.sexmod.client.screen.GirlActionScreen;
import com.trolmastercard.sexmod.client.screen.GirlEquipmentScreen;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.client.render.LampGeoModel;
import com.trolmastercard.sexmod.entity.GalathEntity;
import com.trolmastercard.sexmod.entity.GoblinEntity;
import com.trolmastercard.sexmod.entity.KoboldEntity;
import com.trolmastercard.sexmod.client.render.KoboldLayer;
import com.trolmastercard.sexmod.client.render.StaffCrystalLayer;
import com.trolmastercard.sexmod.client.render.StaffGeoModel;
import com.trolmastercard.sexmod.client.screen.ClaimTribeScreen;
import com.trolmastercard.sexmod.client.screen.StaffWheelScreen;
import com.trolmastercard.sexmod.item.DragonStaffItem;
import com.trolmastercard.sexmod.network.OpenFormPickerPayload;
import com.trolmastercard.sexmod.network.TribeInfoPayload;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.layer.GeoRenderLayer;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import com.trolmastercard.sexmod.item.AlliesLampItem;
import com.trolmastercard.sexmod.item.GalathCoinItem;
import com.trolmastercard.sexmod.registry.ModEntities;
import com.geckolib.animatable.client.GeoRenderProvider;
import com.geckolib.renderer.GeoItemRenderer;
import com.trolmastercard.sexmod.registry.ModMenus;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterConditionalItemModelPropertyEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Client entry point: renderers, the action menu hook and the client side of scenes. */
@Mod(value = Fapcraft.MOD_ID, dist = Dist.CLIENT)
public final class FapcraftClient {
    public FapcraftClient(IEventBus modBus) {
        modBus.addListener(FapcraftClient::registerRenderers);
        modBus.addListener(FapcraftClient::registerScreens);
        modBus.addListener((RegisterClientPayloadHandlersEvent event) -> event.register(TribeInfoPayload.TYPE, ClientTribe::receive));
        NeoForge.EVENT_BUS.addListener(ClientTribe::onClientTick);
        KoboldEntity.openClaimScreen = kobold -> Minecraft.getInstance().setScreen(new ClaimTribeScreen(kobold));
        DragonStaffItem.openWheel = () -> Minecraft.getInstance().setScreen(new StaffWheelScreen());
        DragonStaffItem.renderProvider = itemRenderer(StaffGeoModel::new, StaffCrystalLayer::new);
        modBus.addListener((RegisterClientPayloadHandlersEvent event) -> event.register(OpenFormPickerPayload.TYPE, (payload, context) -> ClientForms.openPicker()));
        ClientForms.register();
        modBus.addListener(GirlParts::register);
        modBus.addListener((RegisterConditionalItemModelPropertyEvent event) ->
                event.register(Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "points_at_girl"), PointsAtGirl.MAP_CODEC));
        GirlWandItem.openEditor = target -> Minecraft.getInstance().setScreen(new GirlEditorScreen(target));
        GirlWandItem.copyCode = girl -> {
            Minecraft.getInstance().keyboardHandler.setClipboard(girl.getDesign().code());
            Minecraft.getInstance().player.sendOverlayMessage(Component.translatable("message.sexmod.code_copied"));
        };
        ClientScene.register(modBus);
        BaseGirlEntity.openActionScreen = girl -> Minecraft.getInstance().setScreen(new GirlActionScreen(girl));
        AlliesLampItem.renderProvider = itemRenderer(LampGeoModel::new);
        AlliesLampItem.rubbing = () -> isUsing(AlliesLampItem.class);
        GalathCoinItem.renderProvider = itemRenderer(CoinGeoModel::new);
        GalathCoinItem.calling = () -> isUsing(GalathCoinItem.class);
    }

    @SafeVarargs
    private static <I extends net.minecraft.world.item.Item & com.geckolib.animatable.GeoAnimatable> GeoRenderProvider itemRenderer(
            java.util.function.Supplier<com.geckolib.model.GeoModel<I>> model,
            java.util.function.Function<GeoItemRenderer<I>, GeoRenderLayer<I, GeoItemRenderer.RenderData, GeoRenderState>>... layers) {
        return new GeoRenderProvider() {
            private GeoItemRenderer<I> renderer;

            @Override
            public GeoItemRenderer<?> getGeoItemRenderer() {
                if (this.renderer == null) {
                    this.renderer = new GeoItemRenderer<>(model.get());
                    for (var layer : layers) {
                        this.renderer.withRenderLayer(layer.apply(this.renderer));
                    }
                }
                return this.renderer;
            }
        };
    }

    private static boolean isUsing(Class<? extends net.minecraft.world.item.Item> item) {
        var player = Minecraft.getInstance().player;
        return player != null && player.isUsingItem() && item.isInstance(player.getUseItem().getItem());
    }

    private static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.GIRL_EQUIPMENT.get(), GirlEquipmentScreen::new);
        event.register(ModMenus.LUNA_EQUIPMENT.get(), GirlEquipmentScreen::new);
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
        // 1.12.2: outfit 1 (armored.geo) dressed, allie.geo nude; she never wears armor.
        event.registerEntityRenderer(ModEntities.ALLIE.get(),
                context -> new GirlRenderer<>(context, "allie", new GirlGeoModel<>("allie", "armored", "allie"), ArmorBones.NONE));
        event.registerEntityRenderer(ModEntities.GALATH.get(), context -> {
            GirlRenderer<GalathEntity> renderer = new GirlRenderer<>(context, "galath", new GirlGeoModel<>("galath", "galath", "galath"), ArmorBones.NONE);
            renderer.addLayer(GalathLayer::new);
            return renderer;
        });
        // Goblins are always dressed; the nude model does not ship.
        event.registerEntityRenderer(ModEntities.GOBLIN.get(), context -> {
            GirlRenderer<GoblinEntity> renderer = new GirlRenderer<>(context, "goblin", new GirlGeoModel<>("goblin", "armored", "armored"), ArmorBones.GOBLIN);
            renderer.addLayer(GoblinLayer::new);
            return renderer;
        });
        event.registerEntityRenderer(ModEntities.KOBOLD.get(), context -> {
            GirlRenderer<KoboldEntity> renderer = new GirlRenderer<>(context, "kobold", new GirlGeoModel<>("kobold", "armored", "armored"), ArmorBones.KOBOLD);
            renderer.addLayer(KoboldLayer::new);
            return renderer;
        });
        event.registerEntityRenderer(ModEntities.ENERGY_BALL.get(), EnergyBallRenderer::new);
        event.registerEntityRenderer(ModEntities.LUNA_HOOK.get(), LunaHookRenderer::new);
    }
}
