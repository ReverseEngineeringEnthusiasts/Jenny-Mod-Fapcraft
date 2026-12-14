package com.trolmastercard.sexmod.dev;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.entity.Action;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.registry.ModEntities;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.monster.Monster;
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
 * becomes creative, Jenny (or {@code -Psexmod.devGirl=ellie}) spawns in front of them and the
 * option starts. For bed options a bed is placed four blocks ahead, and once she sits waiting
 * the player is moved next to her, which starts the scene. The client switches
 * camera modes and saves screenshots ({@code screenshots/scene-<tick>.png}) along the way, then
 * closes the game. Meant for checking rendering under a virtual display.
 */
@EventBusSubscriber(modid = Fapcraft.MOD_ID)
public final class DevScenePreview {
    private static final @Nullable String OPTION = System.getProperty("sexmod.devScene");
    private static final String GIRL = System.getProperty("sexmod.devGirl", "jenny");
    private static final boolean BED = "cowgirl".equals(OPTION) || "missionary".equals(OPTION);
    private static volatile boolean joined;
    private static final int[] SHOTS = {100, 200, 400, 700, 1000, 1300, 1500, 1700, 1900};
    /** {@code -Psexmod.devScene=companion}: armor, weapons, combat, the equipment screen, downed. */
    private static final boolean COMPANION = "companion".equals(OPTION);
    private static final int[] COMPANION_SHOTS = {120, 200, 230, 260, 290, 330, 360, 400, 440, 520, 600, 640, 700};
    private static @Nullable Monster dummy;
    /** Companion preview steps: 40 at her spawn, then one per tick she really ticks. */
    private static volatile int stepTicks = 40;
    private static int lastGirlTick = -1;

    private static @Nullable ServerPlayer player;
    private static @Nullable BaseGirlEntity jenny;
    private static int serverTicks;
    private static int clientTicks;
    private static int waitTicks;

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
            EntityType<? extends BaseGirlEntity> type = "ellie".equals(GIRL) ? ModEntities.ELLIE.get() : ModEntities.JENNY.get();
            if (BED) {
                BlockPos foot = p.blockPosition().south(4);
                BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
                p.level().setBlockAndUpdate(foot, bed.setValue(BedBlock.PART, BedPart.FOOT));
                p.level().setBlockAndUpdate(foot.south(), bed.setValue(BedBlock.PART, BedPart.HEAD));
            }
            BaseGirlEntity girl = type.create(p.level(), EntitySpawnReason.COMMAND);
            if (girl != null) {
                girl.snapTo(front.x, front.y, front.z, 180, 0);
                p.level().addFreshEntity(girl);
                jenny = girl;
            }
        } else if (COMPANION) {
            // Count only ticks she actually ticks: entities wait for their chunk, which can take
            // hundreds of ticks to generate under software GL.
            if (jenny != null && jenny.tickCount != lastGirlTick) {
                lastGirlTick = jenny.tickCount;
                stepTicks++;
                companionStep(p);
            }
        } else if (serverTicks == 60 && jenny != null) {
            jenny.handleActionRequest(p, OPTION);
        } else if (BED && !joined && jenny != null && jenny.getCurrentAction() == Action.SITDOWNIDLE) {
            joined = true; // step up behind her: the bed scene starts
            double yaw = Math.toRadians(jenny.getYRot());
            p.teleportTo(jenny.getX() + Math.sin(yaw) * 0.8, jenny.getY(), jenny.getZ() - Math.cos(yaw) * 0.8);
            com.mojang.logging.LogUtils.getLogger().info("[devScene] partner joins at server tick {}", serverTicks);
        }
    }

    /** Server side of the companion preview, keyed to {@link #stepTicks}. */
    private static void companionStep(ServerPlayer p) {
        BaseGirlEntity girl = jenny;
        if (girl == null) {
            return;
        }
        var level = p.level();
        switch (stepTicks) {
            case 41 -> {
                level.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true); // test worlds are peaceful: no monsters
                girl.snapTo(p.getX(), p.getY(), p.getZ() + 2.5, 180, 0);
                girl.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_HELMET));
                girl.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CHAINMAIL_CHESTPLATE));
                var legs = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LEATHER_LEGGINGS);
                legs.set(net.minecraft.core.component.DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(0xB02E26));
                girl.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, legs);
                girl.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_BOOTS));
                girl.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
                girl.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOW));
                girl.handleActionRequest(p, com.trolmastercard.sexmod.entity.BaseGirlEntity.FOLLOW);
            }
            case 180 -> { // melee: a dummy next to her
                var husk = net.minecraft.world.entity.EntityType.HUSK.create(level, EntitySpawnReason.COMMAND);
                if (husk != null) {
                    husk.snapTo(p.getX() + 1.5, p.getY(), p.getZ() + 4.0, 180, 0);
                    husk.setNoAi(true);
                    husk.setInvulnerable(true);
                    level.addFreshEntity(husk);
                    dummy = husk;
                }
            }
            case 300 -> { // bow: the dummy far away
                if (dummy != null) {
                    dummy.teleportTo(p.getX() + 1.0, p.getY(), p.getZ() + 12.0);
                }
            }
            case 380 -> {
                if (dummy != null) {
                    dummy.discard();
                    dummy = null;
                }
            }
            case 420 -> girl.handleActionRequest(p, com.trolmastercard.sexmod.entity.BaseGirlEntity.EQUIPMENT);
            case 470 -> p.closeContainer();
            case 560 -> girl.hurtServer((net.minecraft.server.level.ServerLevel) level, level.damageSources().generic(), 100.0F);
            default -> {
            }
        }
        if (stepTicks % 20 == 0) {
            com.mojang.logging.LogUtils.getLogger().info("[devCompanion] step {} action {} mode {} attacks {} pos {} dist {} health {}",
                    stepTicks, girl.getCurrentAction(), girl.getAttackMode(), girl.getAttackCount(), girl.position(),
                    girl.distanceTo(p), girl.getHealth());
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (OPTION == null) {
            return;
        }
        if (minecraft.player == null || minecraft.level == null) {
            if (++waitTicks % 200 == 0) { // say what is in the way of joining the world
                com.mojang.logging.LogUtils.getLogger().info("[devScene] waiting {} ticks, screen {}", waitTicks,
                        minecraft.screen == null ? "none" : minecraft.screen.getClass().getName() + " " + minecraft.screen.getTitle().getString());
            }
            return;
        }
        clientTicks++;
        if (COMPANION) {
            companionClient(minecraft);
            return;
        }
        BaseGirlEntity seen = minecraft.level.getEntitiesOfClass(BaseGirlEntity.class, minecraft.player.getBoundingBox().inflate(16)).stream().findFirst().orElse(null);
        if (seen != null && !joined && !seen.getCurrentAction().hasPlayer && minecraft.screen == null) {
            // Watch her until the scene turns the partner. Aiming any later races the server's turn:
            // the client would send its own rotation back and undo it.
            minecraft.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, seen.position().add(0, 0.9, 0));
        }
        if (clientTicks == 1100) {
            minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        } else if (clientTicks == 1600) {
            minecraft.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        for (int shot : SHOTS) {
            if (clientTicks == shot) {
                for (var girl : minecraft.level.getEntitiesOfClass(com.trolmastercard.sexmod.entity.BaseGirlEntity.class, minecraft.player.getBoundingBox().inflate(8))) {
                    com.mojang.logging.LogUtils.getLogger().info("[devScene] tick {} action {} girl {} yaw {} player {} eye {} yaw {}/{} (server {}/{}) pov {} camera {}",
                            shot, girl.getCurrentAction(), girl.position(), girl.getYRot(), minecraft.player.position(),
                            minecraft.player.getEyePosition(), minecraft.player.getYRot(), minecraft.player.getXRot(),
                            player == null ? "-" : player.getYRot(), player == null ? "-" : player.getXRot(),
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

    /** Keyed to the integrated server's {@link #stepTicks} (same JVM), so shots match the steps. */
    private static int lastShotTick;

    private static void companionClient(Minecraft minecraft) {
        BaseGirlEntity girl = minecraft.level.getEntitiesOfClass(BaseGirlEntity.class, minecraft.player.getBoundingBox().inflate(16)).stream().findFirst().orElse(null);
        if (girl != null && minecraft.screen == null) {
            // Look at her from where the player stands; the server's rotation is not synced to the camera.
            minecraft.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, girl.position().add(0, 0.9, 0));
        }
        int tick = stepTicks;
        if (tick >= 600 && minecraft.options.getCameraType().isFirstPerson()) {
            minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK); // over the shoulder at her lying down
        }
        for (int shot : COMPANION_SHOTS) {
            if (tick >= shot && lastShotTick < shot) {
                lastShotTick = shot;
                if (girl != null) {
                    com.mojang.logging.LogUtils.getLogger().info("[devCompanion] shot {} client action {} mode {} attacks {} dressed {} main {} off {}",
                            shot, girl.getCurrentAction(), girl.getAttackMode(), girl.getAttackCount(), girl.isDressed(),
                            girl.getMainHandItem(), girl.getOffhandItem());
                }
                Screenshot.grab(minecraft.gameDirectory, "companion-" + shot + ".png", minecraft.getMainRenderTarget(), 1, message -> {
                });
            }
        }
        if (tick >= 720) {
            minecraft.stop();
        }
    }
}
