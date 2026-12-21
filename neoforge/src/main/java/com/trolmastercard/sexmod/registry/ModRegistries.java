package com.trolmastercard.sexmod.registry;

import com.trolmastercard.sexmod.custom.GuideBook;
import com.trolmastercard.sexmod.custom.GirlEditing;
import com.trolmastercard.sexmod.entity.LunaEntity;
import com.trolmastercard.sexmod.form.PlayerForms;
import com.trolmastercard.sexmod.network.ModNetwork;
import com.trolmastercard.sexmod.tribe.Tribes;
import com.trolmastercard.sexmod.world.NaturalSpawns;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.IEventBus;

/** Hooks every registry and mod-bus listener onto the mod event bus. */
public final class ModRegistries {
    private ModRegistries() {
    }

    public static void register(IEventBus modBus) {
        ModEntities.ENTITIES.register(modBus);
        ModEffects.EFFECTS.register(modBus);
        ModEffects.POTIONS.register(modBus);
        ModAttachments.ATTACHMENTS.register(modBus);
        ModDataComponents.COMPONENTS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModSounds.SOUNDS.register(modBus);
        ModMenus.MENUS.register(modBus);
        ModFeatures.FEATURES.register(modBus);
        ModStructures.TYPES.register(modBus);
        ModStructures.PIECES.register(modBus);
        modBus.addListener(ModEntities::registerAttributes);
        modBus.addListener(ModItems::addToCreativeTabs);
        modBus.addListener(ModNetwork::register);
        NeoForge.EVENT_BUS.addListener(ModCommands::register);
        NeoForge.EVENT_BUS.addListener(ModEffects::registerBrewing);
        PlayerForms.register(NeoForge.EVENT_BUS);
        Tribes.register(NeoForge.EVENT_BUS);
        GirlEditing.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(GuideBook::onLogin);
        NeoForge.EVENT_BUS.addListener(LunaEntity::onEntityJoinLevel);
        modBus.addListener(NaturalSpawns::registerPlacements);
        NeoForge.EVENT_BUS.addListener(NaturalSpawns::onFinalizeSpawn);
        NeoForge.EVENT_BUS.addListener(NaturalSpawns::onEntityJoinLevel);
    }
}
