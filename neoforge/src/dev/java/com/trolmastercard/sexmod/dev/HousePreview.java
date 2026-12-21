package com.trolmastercard.sexmod.dev;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.world.GirlHousePiece;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Dev-only: {@code -Psexmod.devScene=house-tour}. Builds the girls' houses and takes {@code house-<step>.png} of each. */
@EventBusSubscriber(modid = Fapcraft.MOD_ID)
public final class HousePreview {
    private static final boolean ON = "house-tour".equals(System.getProperty("sexmod.devScene"));
    private static final int STOP = 40;

    private record House(String girl, Vec3 at, BlockPos corner) {
    }

    /** What to look at, from where; relative to the house's corner. */
    private record View(int house, Vec3 from, Vec3 to) {
    }

    private static final List<House> HOUSES = List.of(
            new House("jenny", new Vec3(2.6, 1, 3.8), new BlockPos(20, 3, 0)),
            new House("ellie", new Vec3(17.45, 9, 10.08), new BlockPos(-10, 1, 30)),
            new House("bia", new Vec3(3.5, 1, 11.5), new BlockPos(-30, 1, 0)),
            new House("luna", new Vec3(1.33, 1, 6.09), new BlockPos(5, 1, -20)));
    private static final List<View> VIEWS = List.of(
            new View(0, new Vec3(-5, 5, -7), new Vec3(4.5, 1, 4.5)), new View(0, new Vec3(14, 5, 16), new Vec3(4.5, 1, 4.5)), new View(0, new Vec3(6.5, 1.1, 5.0), new Vec3(2.6, 2.3, 3.8)),
            new View(1, new Vec3(-12, 16, -14), new Vec3(13, 10, 14)), new View(1, new Vec3(38, 16, 42), new Vec3(13, 10, 14)), new View(1, new Vec3(13.5, 9.1, 7.5), new Vec3(17.45, 10, 10.08)),
            new View(2, new Vec3(-7, 7, -8), new Vec3(5, 3, 7)), new View(2, new Vec3(18, 7, 22), new Vec3(5, 3, 7)), new View(2, new Vec3(6.0, 1.1, 8.0), new Vec3(3.5, 2.0, 11.5)),
            new View(3, new Vec3(-7, 4, -3), new Vec3(1.5, 2, 5)), new View(3, new Vec3(9, 5, 14), new Vec3(1.5, 2, 5)));

    private static @Nullable ServerPlayer player;
    private static int ground, tick;
    private static volatile int step = -1;
    private static int lastShot = -1;

    private HousePreview() {
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (ON && event.getEntity() instanceof ServerPlayer serverPlayer) {
            player = serverPlayer;
            serverPlayer.setGameMode(GameType.SPECTATOR);
        }
    }

    private static Vec3 corner(House house) {
        return Vec3.atLowerCornerOf(house.corner).add(0, ground, 0);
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
            ground = p.blockPosition().getY() - 1;
            level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack(), "time set noon");
        }
        if (tick == 60) {
            for (House house : HOUSES) {
                Identifier id = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, house.girl);
                EntityType<?> type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(id);
                GirlHousePiece piece = new GirlHousePiece(level.getStructureManager(), id, house.corner.above(ground), type, house.at, house.girl.equals("luna"));
                BlockPos.betweenClosedStream(piece.getBoundingBox()).forEach(pos -> level.getChunk(pos));
                piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), piece.getBoundingBox().inflatedBy(4), p.chunkPosition(), house.corner.above(ground));
            }
        }
        int now = (tick - 100) / STOP;
        if (tick >= 100 && now < VIEWS.size() && (tick - 100) % STOP == 0) {
            View view = VIEWS.get(now);
            Vec3 corner = corner(HOUSES.get(view.house));
            Vec3 from = corner.add(view.from);
            p.teleportTo(from.x, from.y, from.z);
            p.lookAt(EntityAnchorArgument.Anchor.EYES, corner.add(view.to));
        }
        step = tick < 100 ? -1 : (tick - 100) % STOP == STOP - 3 ? now : step;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        int now = step;
        if (!ON || now < 0 || now == lastShot) {
            return;
        }
        lastShot = now;
        Minecraft mc = Minecraft.getInstance();
        if (now >= VIEWS.size()) {
            mc.stop();
            return;
        }
        Screenshot.grab(mc.gameDirectory, "house-" + now + ".png", mc.getMainRenderTarget(), 1, message -> Fapcraft.LOGGER.info("[house] {}", message.getString()));
    }
}
