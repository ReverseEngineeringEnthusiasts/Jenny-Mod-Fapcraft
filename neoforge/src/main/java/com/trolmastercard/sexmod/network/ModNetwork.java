package com.trolmastercard.sexmod.network;

import com.trolmastercard.sexmod.custom.GirlEditing;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.form.FormScenes;
import com.trolmastercard.sexmod.form.PlayerForms;
import com.trolmastercard.sexmod.entity.KoboldEntity;
import com.trolmastercard.sexmod.tribe.Tribe;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.jspecify.annotations.Nullable;

/**
 * Payload registration and the server-side handlers.
 * <p>
 * Rules every handler follows (the 1.12.2 packets broke all of them):
 * <ul>
 *   <li>the acting player is {@code context.player()}, never an id from the payload;</li>
 *   <li>the target girl is looked up in the player's own level and must be within reach;</li>
 *   <li>the girl decides what the request means ({@link BaseGirlEntity#handleActionRequest},
 *       {@link BaseGirlEntity#handleSceneInput}); payloads never carry items, positions or
 *       raw state to apply.</li>
 * </ul>
 * Handlers run on the main thread (NeoForge's default).
 */
public final class ModNetwork {
    public static final String PROTOCOL_VERSION = "1";

    private ModNetwork() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        registrar.playToServer(RequestGirlActionPayload.TYPE, RequestGirlActionPayload.STREAM_CODEC, ModNetwork::onRequestGirlAction);
        registrar.playToServer(SceneInputPayload.TYPE, SceneInputPayload.STREAM_CODEC, ModNetwork::onSceneInput);
        registrar.playToServer(ClaimTribePayload.TYPE, ClaimTribePayload.STREAM_CODEC, ModNetwork::onClaimTribe);
        registrar.playToServer(StaffCommandPayload.TYPE, StaffCommandPayload.STREAM_CODEC, ModNetwork::onStaffCommand);
        registrar.playToServer(PickFormPayload.TYPE, PickFormPayload.STREAM_CODEC, ModNetwork::onPickForm);
        registrar.playToServer(FormActionPayload.TYPE, FormActionPayload.STREAM_CODEC, ModNetwork::onFormAction);
        registrar.playToServer(EditGirlPayload.TYPE, EditGirlPayload.STREAM_CODEC, ModNetwork::onEditGirl);
        registrar.playToClient(OpenFormPickerPayload.TYPE, OpenFormPickerPayload.STREAM_CODEC); // handled in FapcraftClient
        registrar.playToClient(TribeInfoPayload.TYPE, TribeInfoPayload.STREAM_CODEC); // handled in FapcraftClient
    }

    private static void onRequestGirlAction(RequestGirlActionPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            BaseGirlEntity girl = girlNear(player, payload.entityId(), BaseGirlEntity.INTERACT_RANGE);
            if (girl != null) {
                girl.handleActionRequest(player, payload.optionId());
            }
        }
    }

    private static void onSceneInput(SceneInputPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            BaseGirlEntity girl = girlNear(player, payload.entityId(), BaseGirlEntity.SCENE_LEASH);
            if (girl != null) {
                girl.handleSceneInput(player, payload.input());
            }
        }
    }

    private static void onClaimTribe(ClaimTribePayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player && player.level().getEntity(payload.entityId()) instanceof KoboldEntity kobold) {
            Tribe.claim(player, kobold, payload.name());
        }
    }

    private static void onStaffCommand(StaffCommandPayload payload, IPayloadContext context) {
        Tribe.Command command = Tribe.Command.byId(payload.command());
        if (context.player() instanceof ServerPlayer player && command != null) {
            Tribe.command(player, command);
        }
    }

    private static void onPickForm(PickFormPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            PlayerForms.pick(player, payload.form());
        }
    }

    private static void onFormAction(FormActionPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        if (payload.playerId() != player.getId()) {
            if (player.level().getEntity(payload.playerId()) instanceof ServerPlayer other) {
                FormScenes.ask(player, other, payload.option());
            }
        } else if (FormActionPayload.CLOTHES.equals(payload.option())) {
            PlayerForms.changeClothes(player);
        }
    }

    private static void onEditGirl(EditGirlPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            GirlEditing.edit(player, payload.entityId(), payload.code());
        }
    }

    private static @Nullable BaseGirlEntity girlNear(ServerPlayer player, int entityId, double range) {
        Entity entity = player.level().getEntity(entityId);
        if (entity instanceof BaseGirlEntity girl && girl.isAlive() && girl.distanceToSqr(player) <= range * range) {
            return girl;
        }
        return null;
    }
}
