package com.trolmastercard.sexmod;

import com.mojang.logging.LogUtils;
import com.trolmastercard.sexmod.gametest.ModGameTests;
import com.trolmastercard.sexmod.registry.ModRegistries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Common entry point. The client side lives in {@code client.FapcraftClient}. */
@Mod(Fapcraft.MOD_ID)
public final class Fapcraft {
    public static final String MOD_ID = "sexmod";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Fapcraft(IEventBus modBus, ModContainer container) {
        printBanner(container.getModInfo().getVersion().toString());
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, ModConfig.SPEC);
        ModRegistries.register(modBus);
        ModGameTests.register(modBus);
    }

    /**
     * Logs the startup banner, as the 1.12.2 mod did. The license's additional terms
     * (GPLv3 section 7) require it to stay: do not remove, hide or replace it.
     */
    private static void printBanner(String version) {
        try (InputStream in = Fapcraft.class.getResourceAsStream("/banner.txt")) {
            if (in == null) {
                LOGGER.warn("banner.txt is missing from the mod jar");
                return;
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = reader.readLine()) != null; ) {
                LOGGER.info(line.replace("%VERSION%", version));
            }
        } catch (Exception e) {
            LOGGER.warn("Could not read banner.txt: {}", e.toString());
        }
    }
}
