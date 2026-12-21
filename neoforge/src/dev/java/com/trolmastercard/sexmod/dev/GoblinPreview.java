package com.trolmastercard.sexmod.dev;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.entity.GoblinEntity;
import com.trolmastercard.sexmod.registry.ModEntities;
import com.trolmastercard.sexmod.world.GoblinLairFeature;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jspecify.annotations.Nullable;

/**
 * Dev-only: {@code -Psexmod.devScene=goblin-tour}. A row of goblins, one picked up, carried and
 * thrown, a thief caught, and the lair, with screenshots {@code goblin-<step>.png}.
 */
@EventBusSubscriber(modid = Fapcraft.MOD_ID)
public final class GoblinPreview {
    private static final boolean ON = "goblin-tour".equals(System.getProperty("sexmod.devScene"));
    private static final int[] SHOTS = {55, 80, 90, 105, 125, 140, 150, 158, 163, 168, 175, 190, 215, 230, 260, 275, 300, 350, 400, 450, 480, 520, 540};
    private static @Nullable ServerPlayer player;
    private static @Nullable GoblinEntity goblin;
    private static @Nullable GoblinEntity thief;
    private static volatile int step;
    private static int waited, lastTick = -1, lastShot;

    private GoblinPreview() {
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (ON && event.getEntity() instanceof ServerPlayer serverPlayer) {
            player = serverPlayer;
            serverPlayer.setGameMode(GameType.CREATIVE);
            serverPlayer.teleportTo(serverPlayer.level(), 0.5, serverPlayer.getY(), 0.5, java.util.Set.of(), 0, 10, true);
        }
    }

    private static GoblinEntity spawn(ServerPlayer p, double x, double z) {
        GoblinEntity girl = ModEntities.GOBLIN.get().create(p.level(), EntitySpawnReason.COMMAND);
        girl.snapTo(p.getX() + x, p.getY(), p.getZ() + z, 180, 0);
        girl.setYHeadRot(180);
        girl.setYBodyRot(180);
        p.level().addFreshEntity(girl);
        return girl;
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        ServerPlayer p = player;
        if (p == null || !ON) {
            return;
        }
        if (step == 0) {
            if (++waited == 60) {
                goblin = spawn(p, 0, 2);
                for (int i = -2; i <= 2; i++) {
                    if (i != 0) {
                        spawn(p, i * 0.9, 2.3).setNoAi(true);
                    }
                }
                step = 1;
            }
            return;
        }
        if (goblin.tickCount == lastTick && !goblin.isRemoved()) {
            return; // her chunk is not ticking yet
        }
        lastTick = goblin.tickCount;
        step++;
        switch (step) {
            case 60 -> goblin.handleActionRequest(p, GoblinEntity.PICK_UP);
            case 145 -> goblin.handleActionRequest(p, GoblinEntity.THROW);
            case 250 -> {
                thief = spawn(p, 0, 2);
                thief.runWith(new ItemStack(Items.GOLDEN_AXE));
            }
            case 270 -> {
                thief.setPos(p.position().add(0, 0, 1.5));
                thief.tryCatch(p);
            }
            case 500 -> {
                BlockPos corner = BlockPos.containing(p.position()).offset(40, 0, 0);
                GoblinLairFeature.build(p.level(), corner, Rotation.NONE, p.getRandom());
                p.teleportTo(p.level(), corner.getX() + 5.5, corner.getY(), corner.getZ() + 0.5, java.util.Set.of(), 0, 5, true);
            }
            default -> {
            }
        }
        if (step % 20 == 0) {
            com.mojang.logging.LogUtils.getLogger().info("[goblin] step {} {} at {} player {}", step, goblin.getCurrentAction(), goblin.position(), p.position());
        }
    }

    private static CameraType camera(int now) {
        boolean back = now >= 100 && now < 115 || now >= 175 && now < 200;
        boolean front = now >= 60 && now < 85 || now >= 118 && now < 135 || now >= 285 && now < 360;
        return back ? CameraType.THIRD_PERSON_BACK : front ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!ON || minecraft.player == null || minecraft.level == null) {
            return;
        }
        int now = step;
        if (now > 0 && now < 60) {
            minecraft.player.lookAt(EntityAnchorArgument.Anchor.EYES, minecraft.player.position().add(0, 0.6, 2.0));
        } else if (now >= 140 && now < 172) {
            minecraft.player.setXRot(-15);
        } else if (now >= 172 && now < 240 && goblin != null) {
            minecraft.player.lookAt(EntityAnchorArgument.Anchor.EYES, goblin.position());
        }
        minecraft.options.setCameraType(camera(now));
        for (int shot : SHOTS) {
            if (now >= shot && lastShot < shot) {
                lastShot = shot;
                Screenshot.grab(minecraft.gameDirectory, "goblin-" + shot + ".png", minecraft.getMainRenderTarget(), 1, message -> {
                });
            }
        }
        if (now >= 550) {
            minecraft.stop();
        }
    }
}
