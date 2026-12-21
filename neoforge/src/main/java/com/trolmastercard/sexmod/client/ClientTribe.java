package com.trolmastercard.sexmod.client;

import com.trolmastercard.sexmod.entity.KoboldLook;
import com.trolmastercard.sexmod.item.DragonStaffItem;
import com.trolmastercard.sexmod.network.TribeInfoPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/**
 * What the server told the staff's holder about their tribe, drawn as boxes while they hold it: beds
 * blue, chests green, blocks to be broken red, and with the looking glass on the kobolds themselves.
 */
public final class ClientTribe {
    /** The server sends the info twice a second to whoever holds a staff. */
    private static final int STALE = 40;
    private static TribeInfoPayload info = TribeInfoPayload.NONE;
    private static int age = STALE;
    public static boolean showMembers;

    private ClientTribe() {
    }

    static void receive(TribeInfoPayload payload, IPayloadContext context) {
        info = payload;
        age = 0;
    }

    public static TribeInfoPayload info() {
        return age < STALE ? info : TribeInfoPayload.NONE;
    }

    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.isPaused()) {
            return;
        }
        age = Math.min(age + 1, STALE);
        if (minecraft.player == null || minecraft.level == null || !DragonStaffItem.isHeldBy(minecraft.player)) {
            return;
        }
        TribeInfoPayload tribe = info();
        boxes(tribe.beds(), 0x3060FF, false);
        boxes(tribe.chests(), 0x30C040, false);
        boxes(tribe.targets(), 0xE03030, false);
        if (showMembers) {
            boxes(tribe.members(), KoboldLook.tribeArgb(tribe.color()) & 0xFFFFFF, true);
        }
    }

    private static void boxes(List<BlockPos> blocks, int rgb, boolean throughWalls) {
        GizmoStyle style = GizmoStyle.strokeAndFill(0xFF000000 | rgb, 2.0F, 0x30000000 | rgb);
        for (BlockPos block : blocks) {
            var box = Gizmos.cuboid(block, 0.01F, style);
            if (throughWalls) {
                box.setAlwaysOnTop();
            }
        }
    }
}
