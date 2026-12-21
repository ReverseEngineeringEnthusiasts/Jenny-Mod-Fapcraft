package com.trolmastercard.sexmod.dev;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.entity.LunaEntity;
import com.trolmastercard.sexmod.entity.LunaHookEntity;
import com.trolmastercard.sexmod.entity.SlimeGirlEntity;
import com.trolmastercard.sexmod.registry.ModEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jspecify.annotations.Nullable;

/** Dev-only: {@code -Psexmod.devScene=idle-tour}. Luna fishing, then the slime girl hopping: {@code idle-<step>.png}. */
@EventBusSubscriber(modid = Fapcraft.MOD_ID)
public final class IdlePreview {
    private static final boolean ON = "idle-tour".equals(System.getProperty("sexmod.devScene"));
    private static @Nullable ServerPlayer player;
    private static int ground, tick, shots;
    private static volatile int shot = -1;
    private static int lastShot = -1;
    private static String last = "";
    /** The one being shown; the world may hold others from the tests. */
    private static java.util.@Nullable UUID own;

    private IdlePreview() {
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (ON && event.getEntity() instanceof ServerPlayer serverPlayer) {
            player = serverPlayer;
            serverPlayer.setGameMode(GameType.SPECTATOR);
        }
    }

    private static void look(double x, double y, double z, double toX, double toY, double toZ) {
        player.teleportTo(x, ground + y, z);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, new Vec3(toX, ground + toY, toZ));
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        ServerPlayer p = player;
        if (!ON || p == null) {
            return;
        }
        ServerLevel level = p.level();
        tick++;
        if (tick == 1) {
            ground = p.blockPosition().getY();
            level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack(), "time set noon");
            look(4, 2, 7, 4, 1, 0);
        }
        if (tick == 60) {
            for (BlockPos pos : BlockPos.betweenClosed(4, ground - 3, -3, 9, ground - 1, 3)) {
                level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
            }
            LunaEntity luna = ModEntities.LUNA.get().create(level, EntitySpawnReason.COMMAND);
            luna.snapTo(0.5, ground, 0.5);
            level.addFreshEntity(luna);
            own = luna.getUUID();
        }
        LunaEntity luna = level.getEntities(ModEntities.LUNA.get(), l -> l.getUUID().equals(own)).stream().findFirst().orElse(null);
        SlimeGirlEntity slime = level.getEntities(ModEntities.SLIME_GIRL.get(), s -> s.getUUID().equals(own)).stream().findFirst().orElse(null);
        String now = "";
        if (luna != null) {
            if (tick > 90 && tick % 20 == 0 && !luna.isFishing()) {
                luna.hurryFishing();
            }
            now = luna.getCurrentAction() + (tick % 25 == 0 ? "+" : "");
            look(luna.getX() + 2.5, 1.5, luna.getZ() + 4.5, luna.getX() + 2, 0.8, luna.getZ());
            if (tick % 100 == 0) {
                level.getEntities(ModEntities.LUNA_HOOK.get(), h -> true).forEach(LunaHookEntity::hurry);
            }
            if (tick > 560) {
                luna.discard();
                SlimeGirlEntity girl = ModEntities.SLIME_GIRL.get().create(level, EntitySpawnReason.COMMAND);
                girl.snapTo(-2.5, ground, 0.5);
                level.addFreshEntity(girl);
                own = girl.getUUID();
            }
        } else if (slime != null) {
            now = "slime " + slime.getVariant() + (slime.getVariant() > 0 && tick % 5 == 0 ? "+" : "");
            look(slime.getX(), 1.5, slime.getZ() + 5, slime.getX(), 1.0, slime.getZ());
        }
        if (!now.equals(last) && tick > 95) {
            last = now;
            if (now.endsWith("+") || now.startsWith("slime")) {
                Fapcraft.LOGGER.info("[idle] shot {} tick {} {}", shots, tick, now);
                shot = shots++;
            }
        }
        if (shots > 60 || tick > 960) {
            shot = 1000;
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        int now = shot;
        if (!ON || now < 0 || now == lastShot) {
            return;
        }
        lastShot = now;
        Minecraft mc = Minecraft.getInstance();
        if (now == 1000) {
            mc.stop();
            return;
        }
        Screenshot.grab(mc.gameDirectory, "idle-" + now + ".png", mc.getMainRenderTarget(), 1, message -> { });
    }
}
