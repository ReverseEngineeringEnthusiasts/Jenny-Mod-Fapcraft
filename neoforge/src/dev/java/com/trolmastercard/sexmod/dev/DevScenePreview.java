package com.trolmastercard.sexmod.dev;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.entity.JennyEntity;
import com.trolmastercard.sexmod.registry.ModEntities;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import org.jspecify.annotations.Nullable;

/**
 * Dev-only scene preview (not part of the released jar). Run the client with
 * {@code -Psexmod.devScene=<option id>} (e.g. {@code blowjob}): on joining a world the player
 * becomes creative, Jenny spawns in front of them and the option starts. The client switches
 * camera modes and saves screenshots ({@code screenshots/scene-<tick>.png}) along the way, then
 * closes the game. Meant for checking rendering under a virtual display.
 */
@EventBusSubscriber(modid = Fapcraft.MOD_ID)
public final class DevScenePreview {
    private static final @Nullable String OPTION = System.getProperty("sexmod.devScene");
    private static final int[] SHOTS = {100, 200, 400, 700, 1000, 1300, 1500, 1700, 1900};

    private static @Nullable ServerPlayer player;
    private static @Nullable JennyEntity jenny;
    private static int serverTicks;
    private static int clientTicks;

    private DevScenePreview() {
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (OPTION != null && event.getEntity() instanceof ServerPlayer serverPlayer) {
            player = serverPlayer;
            serverTicks = 0;
            serverPlayer.setGameMode(GameType.CREATIVE);
            // Near the origin: far from it render matrices lose precision.
            serverPlayer.teleportTo(serverPlayer.level(), 0.5, serverPlayer.getY(), 0.5, java.util.Set.of(), 0, 10, true);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        ServerPlayer p = player;
        if (p == null) {
            return;
        }
        serverTicks++;
        if (serverTicks == 40) {
            p.setYRot(0);
            p.setXRot(10);
            Vec3 front = p.position().add(0, 0, 1.2);
            JennyEntity girl = ModEntities.JENNY.get().create(p.level(), EntitySpawnReason.COMMAND);
            if (girl != null) {
                girl.snapTo(front.x, front.y, front.z, 180, 0);
                p.level().addFreshEntity(girl);
                jenny = girl;
            }
        } else if (serverTicks == 60 && jenny != null) {
            jenny.handleActionRequest(p, OPTION);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (OPTION == null || minecraft.player == null || minecraft.level == null) {
            return;
        }
        clientTicks++;
        if (clientTicks == 1100) {
            minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        } else if (clientTicks == 1600) {
            minecraft.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        for (int shot : SHOTS) {
            if (clientTicks == shot) {
                for (var girl : minecraft.level.getEntitiesOfClass(com.trolmastercard.sexmod.entity.BaseGirlEntity.class, minecraft.player.getBoundingBox().inflate(8))) {
                    com.mojang.logging.LogUtils.getLogger().info("[devScene] tick {} action {} girl {} yaw {} player {} eye {} yaw {} pov {} camera {}",
                            shot, girl.getCurrentAction(), girl.position(), girl.getYRot(), minecraft.player.position(),
                            minecraft.player.getEyePosition(), minecraft.player.getYRot(),
                            com.trolmastercard.sexmod.client.scene.ScenePov.current(), minecraft.gameRenderer.getMainCamera().position());
                }
                Screenshot.grab(minecraft.gameDirectory, "scene-" + shot + ".png", minecraft.getMainRenderTarget(), 1, message -> {
                });
            }
        }
        if (clientTicks == 2000) {
            minecraft.stop();
        }
    }
}
