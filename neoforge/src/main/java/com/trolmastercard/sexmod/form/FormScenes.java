package com.trolmastercard.sexmod.form;

import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.registry.ModAttachments;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.jspecify.annotations.Nullable;

/**
 * SERVER: scenes between two real players, one of them transformed.
 * <p>
 * Nothing starts until both have agreed: one asks, the other gets a chat line with an accept and a
 * decline button, and only their own answer counts. A request runs out after {@value #EXPIRES}
 * ticks, someone who declined cannot be asked by the same player for {@value #DECLINED} ticks, and
 * {@code /fapcraft requests off} refuses them all. During the scene either player can leave.
 * <p>
 * The scene itself is played by a girl entity that stands in for the transformed player
 * ({@link BaseGirlEntity#playForm}) and is gone when it ends, so every rule of the NPC scenes holds.
 */
public final class FormScenes {
    public static final int EXPIRES = 600, DECLINED = 1200;
    public static final String COMMAND = "fapcraft";

    private FormScenes() {
    }

    static void register(IEventBus bus) {
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                cancelRequest(player);
            }
        });
    }

    /** Which of the two is the girl: the one who is asked, if both are. Null when neither has scenes. */
    public static @Nullable Player girlOf(Player from, Player to) {
        return hasScenes(to) ? to : hasScenes(from) ? from : null;
    }

    private static boolean hasScenes(Player player) {
        PlayerForm form = PlayerForms.get(player);
        return form != null && !form.type().scenes.isEmpty();
    }

    /** Whether {@code player} takes part in any scene right now, on either side. */
    public static boolean isBusy(ServerPlayer player) {
        return !player.level().getEntitiesOfClass(BaseGirlEntity.class, player.getBoundingBox().inflate(BaseGirlEntity.SCENE_LEASH + 4.0),
                girl -> girl.isPartner(player) || girl.isPlayedBy(player)).isEmpty();
    }

    static void cancelRequest(ServerPlayer player) {
        PlayerForms.state(player).request = null;
    }

    /** {@code from} asks {@code to} for {@code scene}. */
    public static void ask(ServerPlayer from, ServerPlayer to, String scene) {
        Player girl = girlOf(from, to);
        if (from == to || girl == null || !PlayerForms.get(girl).type().scenes.contains(scene)) {
            return;
        }
        long now = from.level().getGameTime();
        FormState state = PlayerForms.state(to);
        if (!canPlay(from, to)) {
            from.sendOverlayMessage(Component.translatable("message.sexmod.too_far"));
            return;
        }
        if (to.getData(ModAttachments.NO_REQUESTS) || state.declined.getOrDefault(from.getUUID(), 0L) > now) {
            from.sendOverlayMessage(Component.translatable("message.sexmod.request_unwanted", to.getDisplayName()));
            return;
        }
        if (isBusy(from) || isBusy(to) || state.request != null && state.request.expires() > now) {
            from.sendOverlayMessage(Component.translatable("message.sexmod.busy", to.getDisplayName()));
            return;
        }
        state.request = new FormState.Request(from.getUUID(), girl.getUUID(), scene, now + EXPIRES);
        from.sendOverlayMessage(Component.translatable("message.sexmod.request_sent", to.getDisplayName()));
        String name = from.getGameProfile().name();
        to.sendSystemMessage(Component.translatable("message.sexmod.request", from.getDisplayName(), Component.translatable("action.names." + scene))
                .append(" ").append(button("accept", name, ChatFormatting.GREEN))
                .append(" ").append(button("decline", name, ChatFormatting.RED)));
    }

    private static MutableComponent button(String answer, String name, ChatFormatting color) {
        String command = "/" + COMMAND + " " + answer + " " + name;
        return Component.literal("[").append(Component.translatable("message.sexmod.request." + answer)).append("]")
                .withStyle(style -> style.withColor(color).withClickEvent(new ClickEvent.RunCommand(command))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal(command))));
    }

    private static boolean canPlay(ServerPlayer a, ServerPlayer b) {
        return a.isAlive() && b.isAlive() && a.level() == b.level() && !a.isSpectator() && !b.isSpectator() && !a.isSleeping() && !b.isSleeping()
                && a.distanceToSqr(b) <= BaseGirlEntity.INTERACT_RANGE * BaseGirlEntity.INTERACT_RANGE;
    }

    /**
     * {@code to} answers the request of the player called {@code name}. Everything is checked again,
     * since either of them may have moved on. Returns whether there was a request to answer.
     */
    public static boolean answer(ServerPlayer to, String name, boolean accept) {
        FormState state = PlayerForms.state(to);
        FormState.Request request = state.request;
        long now = to.level().getGameTime();
        ServerPlayer from = request == null ? null : to.level().getServer().getPlayerList().getPlayer(request.from());
        if (from == null || request.expires() <= now || !from.getGameProfile().name().equalsIgnoreCase(name)) {
            return false;
        }
        state.request = null;
        if (!accept) {
            state.declined.put(from.getUUID(), now + DECLINED);
            from.sendOverlayMessage(Component.translatable("message.sexmod.request_declined", to.getDisplayName()));
            return true;
        }
        ServerPlayer girl = request.girl().equals(to.getUUID()) ? to : from;
        PlayerForm form = PlayerForms.get(girl);
        if (!canPlay(from, to)) {
            to.sendOverlayMessage(Component.translatable("message.sexmod.too_far"));
        } else if (isBusy(from) || isBusy(to) || form == null || !form.type().scenes.contains(request.scene())) {
            to.sendOverlayMessage(Component.translatable("message.sexmod.busy", from.getDisplayName()));
        } else {
            start(girl, form, girl == to ? from : to, request.scene());
        }
        return true;
    }

    private static void start(ServerPlayer owner, PlayerForm form, ServerPlayer partner, String scene) {
        BaseGirlEntity girl = form.type().entity().create(owner.level(), EntitySpawnReason.TRIGGERED);
        if (girl == null) {
            return;
        }
        owner.stopRiding();
        partner.stopRiding();
        PlayerForms.state(owner).changeTicks = -1;
        PlayerForms.update(owner, form.withChanging(false));
        girl.playForm(owner, form.dressed());
        girl.applyDesign(form.design());
        owner.level().addFreshEntity(girl);
        girl.startFormScene(partner, scene);
    }
}
