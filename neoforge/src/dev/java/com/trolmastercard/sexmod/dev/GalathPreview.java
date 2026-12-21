package com.trolmastercard.sexmod.dev;

import com.trolmastercard.sexmod.entity.GalathEntity;
import com.trolmastercard.sexmod.entity.GalathEntity.Flight;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.registry.ModEntities;
import com.trolmastercard.sexmod.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jspecify.annotations.Nullable;

/**
 * Dev-only: {@code -Psexmod.devScene=galath-tour}. Shows Galath idle, her attacks on a golem, knocked
 * out, giving in, handing over the coin, the coin in hand, the summon and a flight, with a screenshot
 * ({@code screenshots/galath-<step>.png}) of each.
 */
@EventBusSubscriber(modid = Fapcraft.MOD_ID)
public final class GalathPreview {
    private static final boolean ON = "galath-tour".equals(System.getProperty("sexmod.devScene"));
    private static final int[] SHOTS = {60, 95, 105, 112, 140, 155, 165, 172, 178, 183, 188, 195, 215, 245, 290, 370, 420, 450, 480, 520, 545, 570, 600, 640, 660, 690, 720};
    private static @Nullable ServerPlayer player;
    private static @Nullable GalathEntity galath;
    private static @Nullable Mob golem;
    private static volatile int step;
    private static int waited, lastTick = -1, lastShot;

    private GalathPreview() {
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (ON && event.getEntity() instanceof ServerPlayer serverPlayer) {
            player = serverPlayer;
            serverPlayer.setGameMode(GameType.CREATIVE);
            serverPlayer.teleportTo(serverPlayer.level(), 0.5, serverPlayer.getY(), 0.5, java.util.Set.of(), 0, 10, true);
        }
    }

    private static @Nullable GalathEntity spawn(ServerPlayer p, double y, double z) {
        GalathEntity girl = ModEntities.GALATH.get().create(p.level(), EntitySpawnReason.COMMAND);
        if (girl != null) {
            girl.snapTo(p.getX(), p.getY() + y, p.getZ() + z, 180, 0);
            girl.setYHeadRot(180);
            girl.setYBodyRot(180);
            p.level().addFreshEntity(girl);
        }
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
                galath = spawn(p, 0, 3);
                step = 1;
            }
            return;
        }
        if (step < 420 && galath != null) { // count only ticks she really ticks
            if (galath.tickCount == lastTick && !galath.isRemoved()) {
                return;
            }
            lastTick = galath.tickCount;
        }
        step++;
        GalathEntity girl = galath;
        switch (step) {
            case 80 -> {
                golem = EntityType.IRON_GOLEM.create(p.level(), EntitySpawnReason.COMMAND);
                golem.snapTo(p.getX() + 3, p.getY(), p.getZ() + 5, 180, 0);
                golem.setNoAi(true);
                p.level().addFreshEntity(golem);
                girl.teleportTo(p.getX() - 1.5, p.getY() + 1, p.getZ() + 5);
                girl.setFightTarget(golem);
                girl.startFlight(Flight.ENERGY_BALLS);
            }
            case 130 -> girl.startFlight(Flight.CHANGE_POSITION);
            case 150 -> {
                girl.teleportTo(p.getX() - 1.5, p.getY() + 1, p.getZ() + 5);
                girl.startFlight(Flight.SWORD);
            }
            case 210 -> {
                golem.discard();
                girl.teleportTo(p.getX(), p.getY() + 2, p.getZ() + 4);
                girl.hurtServer(p.level(), p.level().damageSources().playerAttack(p), 1000.0F);
            }
            case 360 -> {
                girl.teleportTo(p.getX(), p.getY(), p.getZ() + 3);
                girl.handleActionRequest(p, GalathEntity.BEFRIEND);
            }
            case 555 -> { // the coin's end, at once
                ItemStack coin = new ItemStack(ModItems.GALATH_COIN.get());
                p.setItemInHand(InteractionHand.MAIN_HAND, coin);
            }
            case 580 -> {
                p.getMainHandItem().finishUsingItem(p.level(), p);
                galath = GalathEntity.ownedBy(p);
            }
            case 625 -> galath.handleActionRequest(p, GalathEntity.RIDE);
            case 710 -> p.stopRiding();
            default -> {
            }
        }
        if (step % 20 == 0 && galath != null) {
            com.mojang.logging.LogUtils.getLogger().info("[galath] step {} {} {} at {} riding {}", step, galath.getCurrentAction(), galath.getFlight(),
                    galath.position(), p.getVehicle());
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!ON || minecraft.player == null || minecraft.level == null) {
            return;
        }
        int now = step;
        GalathEntity girl = minecraft.level.getEntitiesOfClass(GalathEntity.class, minecraft.player.getBoundingBox().inflate(24)).stream().findFirst().orElse(null);
        boolean riding = minecraft.player.isPassenger();
        if (girl != null && !riding) {
            minecraft.player.lookAt(EntityAnchorArgument.Anchor.EYES, girl.position().add(0, 1.0, 0));
        } else if (riding) {
            minecraft.player.setXRot(-15);
        }
        minecraft.options.keyUp.setDown(riding);
        minecraft.options.keyJump.setDown(riding && now >= 670 && now < 674);
        minecraft.options.setCameraType(riding && now < 700 ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
        for (int shot : SHOTS) {
            if (now >= shot && lastShot < shot) {
                lastShot = shot;
                Screenshot.grab(minecraft.gameDirectory, "galath-" + shot + ".png", minecraft.getMainRenderTarget(), 1, message -> {
                });
            }
        }
        if (now >= 740) {
            minecraft.stop();
        }
    }
}
