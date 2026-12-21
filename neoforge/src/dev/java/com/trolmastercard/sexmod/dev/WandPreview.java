package com.trolmastercard.sexmod.dev;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.client.screen.GirlEditorScreen;
import com.trolmastercard.sexmod.custom.GirlEditing;
import com.trolmastercard.sexmod.custom.GuideBook;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.form.FormType;
import com.trolmastercard.sexmod.form.PlayerForms;
import com.trolmastercard.sexmod.registry.ModEntities;
import com.trolmastercard.sexmod.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Dev-only: {@code -Psexmod.devScene=wand-tour}, with {@code examples/girl-parts} copied to
 * {@code run/resourcepacks}. The parts on several girls and a player's form, the wand, the editor for
 * a girl, a goblin and a kobold, and every page of the guide book.
 */
@EventBusSubscriber(modid = Fapcraft.MOD_ID)
public final class WandPreview {
    private static final boolean ON = "wand-tour".equals(System.getProperty("sexmod.devScene"));
    private static final String CODE = "$girlparts_example:top_hat,girlparts_example:bracelets,missing:part";
    private static @Nullable ServerPlayer player;
    private static final BaseGirlEntity[] GIRLS = new BaseGirlEntity[6];
    private static int tick, clientTick;
    private static boolean packOn;
    private static volatile boolean ownForm;

    private WandPreview() {
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (ON && player == null && event.getEntity() instanceof ServerPlayer serverPlayer) {
            player = serverPlayer;
            serverPlayer.setGameMode(GameType.CREATIVE);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        ServerPlayer p = player;
        if (!ON || p == null) {
            return;
        }
        tick++;
        if (tick == 1) {
            p.level().getServer().getCommands().performPrefixedCommand(p.level().getServer().createCommandSourceStack(), "time set noon");
            p.teleportTo(p.getX() + 30, p.getY(), p.getZ() + 30);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.GIRL_WAND.get()));
        } else if (tick == 5) {
            var types = List.of(ModEntities.JENNY.get(), ModEntities.ELLIE.get(), ModEntities.SLIME_GIRL.get(), ModEntities.LUNA.get(), ModEntities.GOBLIN.get(), ModEntities.KOBOLD.get());
            for (int i = 0; i < GIRLS.length; i++) {
                BaseGirlEntity girl = types.get(i).create(p.level(), EntitySpawnReason.COMMAND);
                girl.snapTo(p.getX() + (i - 2.5) * 1.2, p.getY(), p.getZ() + 3.2, 180, 0);
                girl.setYBodyRot(180);
                girl.setYHeadRot(180);
                girl.setNoAi(true);
                p.level().addFreshEntity(girl);
                GirlEditing.edit(p, girl.getId(), i < 4 ? CODE : "2a5f31$");
                GIRLS[i] = girl;
            }
            p.connection.teleport(p.getX(), p.getY(), p.getZ(), 0, 10);
        } else if (ownForm && PlayerForms.get(p) == null) {
            for (BaseGirlEntity girl : GIRLS) {
                girl.discard();
            }
            PlayerForms.set(p, FormType.JENNY);
            GirlEditing.edit(p, p.getId(), CODE);
        }
    }

    private static void shoot(Minecraft mc, int number) {
        Screenshot.grab(mc.gameDirectory, "wand-" + number + ".png", mc.getMainRenderTarget(), 1, message -> { });
    }

    private static void edit(Minecraft mc, int girl) {
        if (mc.level.getEntity(GIRLS[girl].getId()) instanceof BaseGirlEntity shown) {
            mc.setScreen(new GirlEditorScreen(shown));
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!ON || mc.player == null || mc.getOverlay() != null) {
            return;
        }
        if (!packOn) {
            packOn = true;
            mc.getResourcePackRepository().reload();
            Fapcraft.LOGGER.info("[wand] example pack on: {}", mc.getResourcePackRepository().addPack("file/girl-parts"));
            mc.reloadResourcePacks();
            return;
        }
        if (tick < 60 || mc.screen instanceof net.minecraft.client.gui.screens.LevelLoadingScreen) {
            return;
        }
        int step = clientTick / 12, in = clientTick % 12;
        clientTick++;
        if (in == 8 && step < 14) {
            shoot(mc, step);
        } else if (in == 0) {
            switch (step) {
                case 1 -> edit(mc, 0);
                case 2 -> edit(mc, 4);
                case 3 -> edit(mc, 5);
                case 4, 5, 6, 7, 8, 9, 10 -> {
                    if (step == 4) {
                        mc.setScreen(new BookViewScreen(BookViewScreen.BookAccess.fromItem(GuideBook.create())));
                    }
                    ((BookViewScreen) mc.screen).setPage(step - 4);
                }
                case 11 -> mc.setScreen(null);
                default -> {
                }
            }
        }
        // the other half of the book, then the player's own form from the front
        if (step >= 14 && step < 21) {
            if (in == 0) {
                if (step == 14) {
                    mc.setScreen(new BookViewScreen(BookViewScreen.BookAccess.fromItem(GuideBook.create())));
                }
                ((BookViewScreen) mc.screen).setPage(step - 7);
            } else if (in == 8) {
                shoot(mc, step);
            }
        } else if (step == 21 && in == 0) {
            ownForm = true;
            mc.setScreen(null);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        } else if (step == 23 && in == 0) {
            shoot(mc, step);
            mc.setScreen(new GirlEditorScreen(mc.player));
        } else if (step == 24 && in == 0) {
            shoot(mc, step);
        } else if (step == 25) {
            mc.stop();
        }
    }
}
