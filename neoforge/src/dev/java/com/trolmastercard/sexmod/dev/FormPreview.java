package com.trolmastercard.sexmod.dev;

import com.mojang.authlib.GameProfile;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.client.screen.FormPickerScreen;
import com.trolmastercard.sexmod.entity.LunaEntity;
import com.trolmastercard.sexmod.entity.SceneInput;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.form.FormScenes;
import com.trolmastercard.sexmod.form.FormType;
import com.trolmastercard.sexmod.form.PlayerForms;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * Dev-only: {@code -Psexmod.devScene=form-tour}. Every player form dressed, from the front, with a
 * sword, then in first person, the inventory and the picker, and a head pat between two players.
 */
@EventBusSubscriber(modid = Fapcraft.MOD_ID)
public final class FormPreview {
    private static final boolean ON = "form-tour".equals(System.getProperty("sexmod.devScene"));
    private static final int START = 80, STEP = 40, FORMS = FormType.values().length;
    private static @Nullable ServerPlayer player, other;
    private static int tick, shots;
    private static volatile int shot = -1, view;
    private static int lastShot = -1, lastView;

    private FormPreview() {
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (ON && player == null && event.getEntity() instanceof ServerPlayer serverPlayer) {
            player = serverPlayer;
            serverPlayer.setGameMode(GameType.CREATIVE);
        }
    }

    private static ServerPlayer second(ServerPlayer p) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "Partner"), false);
        ServerPlayer mock = new ServerPlayer(p.level().getServer(), p.level(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        p.level().getServer().getPlayerList().placeNewPlayer(connection, mock, cookie);
        mock.teleportTo(p.getX() + 1.5, p.getY(), p.getZ());
        return mock;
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
        }
        int step = (tick - START) / STEP, in = (tick - START) % STEP;
        if (tick < START) {
            return;
        }
        if (step < FORMS) {
            if (in == 0) {
                view = 1;
                PlayerForms.set(p, FormType.values()[step]);
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            } else if (in == 15) {
                shoot();
                view = 2;
                p.setItemInHand(InteractionHand.MAIN_HAND, step == 0 ? new ItemStack(Items.DIAMOND_SWORD) : ItemStack.EMPTY);
            } else if (in == 33) {
                shoot();
            }
        } else if (step == FORMS) {
            if (in == 0) {
                PlayerForms.set(p, FormType.JENNY);
                p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                view = 3;
            } else if (in == 25) {
                shoot();
                p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            } else if (in == 30) {
                view = 4;
            }
        } else if (step == FORMS + 1) {
            if (in == 15) {
                shoot();
                view = 0;
            } else if (in == 20) {
                other = second(p);
                PlayerForms.set(other, FormType.LUNA);
            }
        } else if (step == FORMS + 2) {
            if (in == 10) {
                shoot();
                FormScenes.ask(p, other, LunaEntity.HEAD_PAT);
            } else if (in == 14) {
                shoot();
                FormScenes.answer(other, p.getGameProfile().name(), true);
            }
        } else if (step < FORMS + 5) {
            if (in == 20) {
                shoot();
            } else if (step == FORMS + 4 && in == 30) {
                leave(p);
                PlayerForms.set(other, null);
                PlayerForms.set(p, FormType.LUNA);
                FormScenes.ask(other, p, LunaEntity.HEAD_PAT);
                FormScenes.answer(p, "Partner", true);
            }
        } else if (step < FORMS + 7) {
            if (in == 20) {
                shoot();
            } else if (step == FORMS + 6 && in == 25) {
                leave(p);
            } else if (step == FORMS + 6 && in == 35) {
                shoot();
            }
        } else {
            shot = 1000;
        }
    }

    private static void leave(ServerPlayer p) {
        for (BaseGirlEntity girl : p.level().getEntitiesOfClass(BaseGirlEntity.class, p.getBoundingBox().inflate(8))) {
            girl.handleSceneInput(p, SceneInput.LEAVE);
        }
    }

    private static void shoot() {
        Fapcraft.LOGGER.info("[form] shot {} tick {}", shots, tick);
        shot = shots++;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!ON) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (shot >= 0 && shot != lastShot) {
            lastShot = shot;
            if (lastShot == 1000) {
                mc.stop();
                return;
            }
            Screenshot.grab(mc.gameDirectory, "form-" + lastShot + ".png", mc.getMainRenderTarget(), 1, message -> { });
            return;
        }
        if (view != lastView) {
            lastView = view;
            switch (view) {
                case 1 -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                case 3 -> mc.setScreen(new InventoryScreen(mc.player));
                case 4 -> mc.setScreen(new FormPickerScreen());
                default -> {
                    mc.setScreen(null);
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                }
            }
        }
        if (view == 1 && mc.player != null) {
            mc.player.setXRot(5);
        }
    }
}
