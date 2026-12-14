package com.trolmastercard.sexmod;

import com.mojang.logging.LogUtils;
import com.trolmastercard.sexmod.gametest.ModGameTests;
import com.trolmastercard.sexmod.registry.ModRegistries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

/** Common entry point. The client side lives in {@code client.FapcraftClient}. */
@Mod(Fapcraft.MOD_ID)
public final class Fapcraft {
    public static final String MOD_ID = "sexmod";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Fapcraft(IEventBus modBus) {
        ModRegistries.register(modBus);
        ModGameTests.register(modBus);
    }
}
