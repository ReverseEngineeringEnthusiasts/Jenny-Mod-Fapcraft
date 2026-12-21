package com.trolmastercard.sexmod.form;

import com.trolmastercard.sexmod.custom.GirlDesign;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.ModConfig;
import com.trolmastercard.sexmod.network.OpenFormPickerPayload;
import com.trolmastercard.sexmod.registry.ModAttachments;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Players transformed into one of the girls. The horny potion lets a player pick a form once; the
 * server keeps the form, everyone who sees the player is told, and the client draws the girl
 * ({@code client.ClientForms}). Eye height and flight follow the form.
 */
public final class PlayerForms {
    /** 1.12.2's strip: the outfit changes at tick 65 and she is done at tick 100. */
    public static final int CHANGE_TICK = 65, CHANGE_END = 100;
    private static final float PLAYER_EYES = 1.62F;
    private static final Identifier FLIGHT = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "form_flight");

    private PlayerForms() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(PlayerForms::onPlayerTick);
        bus.addListener(PlayerForms::onSize);
        FormScenes.register(bus);
    }

    public static @Nullable PlayerForm get(Player player) {
        return player.getExistingDataOrNull(ModAttachments.FORM);
    }

    static FormState state(ServerPlayer player) {
        return player.getData(ModAttachments.FORM_STATE);
    }

    // ------------------------------------------------------------------ changing form (server)

    /** The potion took effect: the player may pick a form, once. */
    public static void offerPick(ServerPlayer player) {
        state(player).mayPick = true;
        if (player.connection.hasChannel(OpenFormPickerPayload.TYPE)) {
            PacketDistributor.sendToPlayer(player, OpenFormPickerPayload.INSTANCE);
        }
    }

    /** A pick from the client: a form id, or "" for the player's own body. Only good once per potion. */
    public static void pick(ServerPlayer player, String id) {
        FormType type = FormType.byId(id);
        FormState state = state(player);
        if (!state.mayPick || type == null && !id.isEmpty() || FormScenes.isBusy(player)) {
            return;
        }
        state.mayPick = false;
        set(player, type);
    }

    /** Turns {@code player} into {@code type}, or back when null. */
    public static void set(ServerPlayer player, @Nullable FormType type) {
        state(player).changeTicks = -1;
        FormScenes.cancelRequest(player);
        if (type == null) {
            player.removeData(ModAttachments.FORM);
        } else {
            player.setData(ModAttachments.FORM, new PlayerForm(type, true, false, type.randomLook(player.getRandom()), List.of()));
        }
        player.refreshDimensions();
        updateFlight(player);
    }

    static void update(ServerPlayer player, PlayerForm form) {
        player.setData(ModAttachments.FORM, form);
    }

    /** The girl wand's editor; {@code custom.GirlEditing} has checked the request. */
    public static void redesign(ServerPlayer player, GirlDesign design) {
        PlayerForm form = get(player);
        if (form != null) {
            update(player, form.withDesign(design));
        }
    }

    /** The player asks to undress or dress. */
    public static void changeClothes(ServerPlayer player) {
        PlayerForm form = get(player);
        FormState state = state(player);
        if (form != null && form.type().undresses() && state.changeTicks < 0 && !FormScenes.isBusy(player)) {
            state.changeTicks = 0;
            update(player, form.withChanging(true));
        }
    }

    /** A scene of theirs is over: they stay as undressed as the girl that stood in for them. */
    public static void onSceneOver(ServerPlayer player, boolean dressed) {
        PlayerForm form = get(player);
        if (form != null) {
            update(player, form.withDressed(dressed));
        }
    }

    // ------------------------------------------------------------------ events

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        PlayerForm form = get(player);
        if (player.tickCount % 20 == 1) {
            updateFlight(player); // also after a login, a respawn or a config change
            if (player.tickCount == 1) {
                player.refreshDimensions();
            }
        }
        if (form == null) {
            return;
        }
        FormState state = state(player);
        if (state.changeTicks >= 0) {
            if (++state.changeTicks == CHANGE_TICK) {
                update(player, form.withDressed(!form.dressed()));
            } else if (state.changeTicks >= CHANGE_END) {
                state.changeTicks = -1;
                update(player, form.withChanging(false));
            }
        }
    }

    private static void updateFlight(ServerPlayer player) {
        AttributeInstance flight = player.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        PlayerForm form = get(player);
        boolean flies = form != null && form.type().flies && ModConfig.PLAYER_FORM_FLYING.get();
        if (flight == null || flight.hasModifier(FLIGHT) == flies) {
            return;
        }
        if (flies) {
            flight.addTransientModifier(new AttributeModifier(FLIGHT, 1.0, AttributeModifier.Operation.ADD_VALUE));
        } else {
            flight.removeModifier(FLIGHT);
            if (!player.mayFly() && player.getAbilities().flying) {
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
            }
        }
    }

    /** Eye height only, as in 1.12.2: the hitbox stays a player's. Lower poses are scaled alike. */
    private static void onSize(EntityEvent.Size event) {
        if (event.getEntity() instanceof Player player && event.getPose() != Pose.SLEEPING && event.getPose() != Pose.DYING) {
            PlayerForm form = get(player);
            if (form != null) {
                EntityDimensions size = event.getNewSize();
                event.setNewSize(size.withEyeHeight(size.eyeHeight() * form.type().eyeHeight / PLAYER_EYES));
            }
        }
    }
}
