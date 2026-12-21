package com.trolmastercard.sexmod.dev;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.client.ClientTribe;
import com.trolmastercard.sexmod.client.screen.ClaimTribeScreen;
import com.trolmastercard.sexmod.client.screen.StaffWheelScreen;
import com.trolmastercard.sexmod.entity.KoboldEntity;
import com.trolmastercard.sexmod.registry.ModItems;
import com.trolmastercard.sexmod.tribe.Tribe;
import com.trolmastercard.sexmod.tribe.Tribes;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Dev-only: {@code -Psexmod.devScene=kobold-tour}. A tribe is looked at, claimed, given beds, a tree
 * and a tunnel, attacked and sent to sleep, with screenshots {@code kobold-<step>.png}.
 */
@EventBusSubscriber(modid = Fapcraft.MOD_ID)
public final class KoboldPreview {
    private static final boolean ON = "kobold-tour".equals(System.getProperty("sexmod.devScene"));
    private static final int[] SHOTS = {50, 70, 90, 110, 125, 150, 200, 230, 260, 300, 340, 390, 420, 450, 500, 560, 640, 700};
    private static @Nullable ServerPlayer player;
    private static List<KoboldEntity> kobolds = List.of();
    private static volatile Vec3 view = Vec3.ZERO;
    private static volatile int step;
    private static int ground;
    private static int waited, lastTick = -1, lastShot, lastScreen;

    private KoboldPreview() {
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (ON && event.getEntity() instanceof ServerPlayer serverPlayer) {
            player = serverPlayer;
            serverPlayer.setGameMode(GameType.CREATIVE);
            serverPlayer.teleportTo(serverPlayer.level(), 0.5, serverPlayer.getY(), 0.5, java.util.Set.of(), 0, 10, true);
        }
    }

    private static Vec3 at(double x, double y, double z) {
        return new Vec3(0.5 + x, ground + y, 0.5 + z);
    }

    private static void go(double x, double z, double lookX, double lookY, double lookZ) {
        view = at(lookX, lookY, lookZ);
        Vec3 spot = at(x, 0, z);
        player.teleportTo(spot.x, spot.y, spot.z);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, view);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        ServerPlayer p = player;
        if (p == null || !ON) {
            return;
        }
        ServerLevel level = p.level();
        if (step == 0) {
            if (++waited == 60) {
                ground = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, 0, 0);
                BlockPos origin = BlockPos.containing(at(0, 0, 0));
                for (int y = 0; y < 5; y++) {
                    level.setBlockAndUpdate(origin.offset(-8, y, 8), Blocks.SPRUCE_LOG.defaultBlockState());
                }
                for (BlockPos pos : BlockPos.betweenClosed(origin.offset(5, 0, 9), origin.offset(11, 4, 13))) {
                    level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
                }
                for (int i = 0; i < 4; i++) {
                    BlockPos foot = origin.offset(-3 + i * 2, 0, -6);
                    var bed = Blocks.CYAN_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
                    level.setBlock(foot, bed, 18);
                    level.setBlock(foot.north(), bed.setValue(BedBlock.PART, BedPart.HEAD), 18);
                }
                kobolds = Tribes.spawn(level, at(0, 0, 3), EntitySpawnReason.COMMAND);
                for (int i = 0; i < kobolds.size(); i++) {
                    kobolds.get(i).snapTo(at(-1.5 + i, 0, 2.6).x, at(0, 0, 0).y, at(0, 0, 2.6).z, 180, 0);
                    kobolds.get(i).setYHeadRot(180);
                    kobolds.get(i).setYBodyRot(180);
                    kobolds.get(i).setNoAi(true);
                }
                go(0, 0, 0, 0.5, 2.6);
                step = 1;
            }
            return;
        }
        // Her chunk may unload once while the player arrives, so look the kobolds up again.
        List<KoboldEntity> loaded = new java.util.ArrayList<>(level.getEntities(com.trolmastercard.sexmod.registry.ModEntities.KOBOLD.get(), KoboldEntity::isAlive));
        if (loaded.isEmpty()) {
            return;
        }
        loaded.sort(java.util.Comparator.comparingInt(net.minecraft.world.entity.Entity::getId));
        kobolds = loaded;
        KoboldEntity first = kobolds.getFirst();
        if (first.tickCount == lastTick && !first.isRemoved()) {
            return;
        }
        lastTick = first.tickCount;
        step++;
        Tribe tribe = first.getTribe();
        if (tribe != null && step < 440) {
            tribe.setRestingOverride(false);
        }
        switch (step) {
            case 55 -> kobolds.forEach(kobold -> {
                kobold.setYRot(0);
                kobold.setYHeadRot(0);
                kobold.setYBodyRot(0);
            });
            case 80 -> p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.DRAGON_STAFF.get()));
            case 115 -> {
                kobolds.forEach(kobold -> kobold.setNoAi(false));
                com.mojang.logging.LogUtils.getLogger().info("[kobold] claimed {}", Tribe.claim(p, first, "Snek"));
                tribe.setFollowing(level, false);
            }
            case 120, 122, 124, 126 -> {
                int i = (step - 120) / 2;
                go(-3 + i * 2, -3.5, -3 + i * 2, 0.4, -6);
            }
            case 121, 123, 125, 127 -> Tribe.command(p, Tribe.Command.MARK);
            case 130 -> go(-8, 5, -8, 1.5, 8);
            case 132 -> Tribe.command(p, Tribe.Command.WORK);
            case 140 -> go(8, 5, 8, 1.5, 9);
            case 142 -> Tribe.command(p, Tribe.Command.WORK);
            case 215 -> go(-5, 5, -8, 1.0, 7);
            case 250 -> go(6, 4, 8, 1.0, 9);
            case 350 -> {
                var zombie = EntityType.ZOMBIE.spawn(level, BlockPos.containing(at(2, 0, 3)), EntitySpawnReason.COMMAND);
                zombie.setNoAi(true);
                first.hurtServer(level, zombie.damageSources().mobAttack(zombie), 1);
                go(0, -1, 2, 0.5, 3);
            }
            case 440 -> {
                level.getEntities(EntityType.ZOMBIE, zombie -> true).forEach(net.minecraft.world.entity.Entity::discard);
                tribe.setRestingOverride(true);
                go(0, -2.5, 0, 0.3, -6.5);
            }
            default -> {
            }
        }
        if (step % 25 == 0) {
            com.mojang.logging.LogUtils.getLogger().info("[kobold] step {} {} tasks {}", step, kobolds.stream().map(k -> k.getCurrentAction() + "@" + k.blockPosition()).toList(),
                    tribe == null ? null : tribe.tasks().size());
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!ON || minecraft.player == null || minecraft.level == null) {
            return;
        }
        int now = step;
        if (now > 0) {
            minecraft.player.lookAt(EntityAnchorArgument.Anchor.EYES, view);
        }
        minecraft.options.setCameraType(now >= 100 && now < 114 ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
        ClientTribe.showMembers = now >= 220 && now < 240;
        if (now >= 105 && now < 114 || now >= 144 && now < 160) {
            if (lastScreen < now - 20) {
                lastScreen = now;
                KoboldEntity near = minecraft.level.getEntitiesOfClass(KoboldEntity.class, minecraft.player.getBoundingBox().inflate(5)).stream().findFirst().orElse(null);
                minecraft.setScreen(now < 114 && near != null ? new ClaimTribeScreen(near) : new StaffWheelScreen());
            }
        } else if (minecraft.screen instanceof ClaimTribeScreen || minecraft.screen instanceof StaffWheelScreen) {
            minecraft.setScreen(null);
        }
        for (int shot : SHOTS) {
            if (now >= shot && lastShot < shot) {
                lastShot = shot;
                Screenshot.grab(minecraft.gameDirectory, "kobold-" + shot + ".png", minecraft.getMainRenderTarget(), 1, message -> {
                });
            }
        }
        if (now >= 712) {
            minecraft.stop();
        }
    }
}
