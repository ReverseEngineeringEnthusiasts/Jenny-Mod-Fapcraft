package com.trolmastercard.sexmod.client.scene;

import com.mojang.blaze3d.platform.InputConstants;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.client.ClientForms;
import com.trolmastercard.sexmod.entity.Action;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.entity.GoblinEntity;
import com.trolmastercard.sexmod.entity.SceneFx;
import com.trolmastercard.sexmod.entity.SceneInput;
import com.trolmastercard.sexmod.mixin.ClientInputAccessor;
import com.trolmastercard.sexmod.form.PlayerForms;
import com.trolmastercard.sexmod.network.FormActionPayload;
import com.trolmastercard.sexmod.network.SceneInputPayload;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec2;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Client side of girl scenes for the local player:
 * <ul>
 *   <li>{@link SceneFx}: dialogue in chat, the horny meter and the black wipe;</li>
 *   <li>controls: hold sneak to go faster (re-sent every {@value #FASTER_EVERY} ticks so the
 *       server keeps the fast loop running), jump with a full meter to finish, Right Shift
 *       (rebindable) to leave;</li>
 *   <li>movement lock and blocked attack/use clicks while in a scene;</li>
 *   <li>hiding the real body of every player who is drawn inside a girl's rig.</li>
 * </ul>
 * The server decides everything; this only sends inputs and draws.
 */
public final class ClientScene implements SceneFx {
    /** Lines from girls farther away than this are not shown. */
    private static final double CHAT_RANGE = 40;
    private static final int FASTER_EVERY = 8;

    private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "main"));
    public static final KeyMapping LEAVE_SCENE = new KeyMapping("key.sexmod.leave_scene", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, CATEGORY);

    /** 1.12.2's G key: what to do with the goblin on your shoulder. */
    public static final KeyMapping GOBLIN_MENU = new KeyMapping("key.sexmod.goblin_menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);

    /** Dress or undress while transformed (1.12.2 had a button in the inventory). */
    public static final KeyMapping FORM_CLOTHES = new KeyMapping("key.sexmod.form_clothes", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_L, CATEGORY);

    /** Entity ids of players currently drawn inside a girl's rig; their own model is hidden. */
    private final IntSet hiddenPlayers = new IntOpenHashSet();
    private int fasterCooldown;
    private boolean jumpWasDown;
    private boolean sneakDown;
    private boolean jumpDown;

    public static void register(IEventBus modBus) {
        ClientScene scene = new ClientScene();
        SceneFx.install(scene);
        modBus.addListener(RegisterKeyMappingsEvent.class, event -> {
            event.registerCategory(CATEGORY);
            event.register(LEAVE_SCENE);
            event.register(GOBLIN_MENU);
            event.register(FORM_CLOTHES);
        });
        modBus.addListener(RegisterGuiLayersEvent.class, event -> {
            event.registerAboveAll(Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "horny_meter"),
                    (graphics, delta) -> HornyMeter.render(graphics, delta, scene.sneakDown, scene.jumpDown));
            event.registerAboveAll(Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "scene_fade"), SceneFade::render);
            event.registerAboveAll(Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "galath_flight"), FlightHud::render);
        });
        NeoForge.EVENT_BUS.addListener(scene::onClientTick);
        NeoForge.EVENT_BUS.addListener(scene::onMovementInput);
        NeoForge.EVENT_BUS.addListener(scene::onInteractionKey);
        NeoForge.EVENT_BUS.addListener(scene::onRenderPlayer);
        NeoForge.EVENT_BUS.addListener(scene::onRenderHand);
    }

    // ------------------------------------------------------------------ SceneFx

    @Override
    public void say(BaseGirlEntity girl, Component line) {
        chatNear(girl, girl.getName(), line);
    }

    @Override
    public void partnerSays(BaseGirlEntity girl, Component line) {
        Player partner = girl.getPartner();
        if (partner != null) {
            chatNear(girl, partner.getName(), line);
        }
    }

    private static void chatNear(BaseGirlEntity girl, Component speaker, Component line) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player != null && player.distanceToSqr(girl) <= CHAT_RANGE * CHAT_RANGE) {
            minecraft.gui.getChat().addClientSystemMessage(Component.literal("<").append(speaker).append("> ").append(line));
        }
    }

    @Override
    public boolean isLocalPartner(BaseGirlEntity girl) {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && girl.isPartner(player);
    }

    @Override
    public void meterShow(BaseGirlEntity girl) {
        HornyMeter.show();
    }

    @Override
    public void meterHide(BaseGirlEntity girl) {
        HornyMeter.hide();
    }

    @Override
    public void meterReset(BaseGirlEntity girl) {
        HornyMeter.reset();
    }

    @Override
    public void meterAdd(BaseGirlEntity girl, double amount) {
        HornyMeter.add(amount);
    }

    @Override
    public void fadeToBlack(BaseGirlEntity girl) {
        SceneFade.start();
    }

    // ------------------------------------------------------------------ events

    private void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        this.hiddenPlayers.clear();
        if (player == null || level == null) {
            HornyMeter.hide();
            ScenePov.clear();
            return;
        }

        while (FORM_CLOTHES.consumeClick()) {
            if (PlayerForms.get(player) != null && minecraft.screen == null) {
                ClientPacketDistributor.sendToServer(new FormActionPayload(player.getId(), FormActionPayload.CLOTHES));
            }
        }
        while (GOBLIN_MENU.consumeClick()) {
            GoblinEntity goblin = GoblinEntity.carriedBy(player);
            if (goblin != null && minecraft.screen == null && goblin.refusalFor(player) == null) {
                BaseGirlEntity.openActionScreen.accept(goblin);
            }
        }

        BaseGirlEntity sceneGirl = null;
        boolean played = false;
        for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof BaseGirlEntity girl) {
                Player partner = girl.riggedPlayer();
                if (partner != null) {
                    this.hiddenPlayers.add(partner.getId());
                }
            }
            if (entity instanceof BaseGirlEntity girl && girl.playedBy() instanceof Player owner) {
                this.hiddenPlayers.add(owner.getId());
                if (owner == player) {
                    played = true;
                    if (LEAVE_SCENE.consumeClick()) {
                        send(girl, SceneInput.LEAVE);
                    }
                }
            }
            if (entity instanceof BaseGirlEntity girl && girl.isPartner(player) && girl.getCurrentAction() != Action.NULL) {
                sceneGirl = girl;
            }
        }

        this.watchFromOutside(minecraft, played);
        if (sceneGirl == null) {
            if (HornyMeter.isVisible()) {
                HornyMeter.hide();
            }
            if (!this.hiddenPlayers.contains(player.getId())) {
                ScenePov.clear(); // still in a rig without a scene: riding Galath
            }
            while (LEAVE_SCENE.consumeClick()) {
                // a press outside a scene must not leave the next one
            }
            this.sneakDown = this.jumpDown = this.jumpWasDown = false;
            this.fasterCooldown = 0;
            return;
        }

        boolean inGame = minecraft.screen == null;
        this.sneakDown = inGame && minecraft.options.keyShift.isDown();
        this.jumpDown = inGame && minecraft.options.keyJump.isDown();

        if (LEAVE_SCENE.consumeClick()) {
            send(sceneGirl, SceneInput.LEAVE);
            return;
        }
        if (!sceneGirl.getCurrentAction().hasPlayer) {
            this.jumpWasDown = this.jumpDown;
            return;
        }
        if (this.sneakDown) {
            if (this.fasterCooldown-- <= 0) {
                send(sceneGirl, SceneInput.FASTER);
                this.fasterCooldown = FASTER_EVERY;
            }
        } else {
            this.fasterCooldown = 0;
        }
        if (this.jumpDown && !this.jumpWasDown && HornyMeter.isFull()) {
            send(sceneGirl, SceneInput.FINISH);
            HornyMeter.finish();
        }
        this.jumpWasDown = this.jumpDown;
    }

    /** The camera a transformed player used before their scene, while it runs. */
    private @Nullable CameraType cameraBefore;

    /** A transformed player's own body is the girl in the scene: they watch it from behind. */
    private void watchFromOutside(Minecraft minecraft, boolean played) {
        if (played && this.cameraBefore == null) {
            this.cameraBefore = minecraft.options.getCameraType();
            minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        } else if (!played && this.cameraBefore != null) {
            minecraft.options.setCameraType(this.cameraBefore);
            this.cameraBefore = null;
        }
    }

    private static void send(BaseGirlEntity girl, SceneInput input) {
        ClientPacketDistributor.sendToServer(new SceneInputPayload(girl.getId(), input));
    }

    /** While in a scene the player stands still; sneak and jump are scene controls instead. */
    private void onMovementInput(MovementInputUpdateEvent event) {
        if (this.inScene()) {
            event.getInput().keyPresses = Input.EMPTY;
            ((ClientInputAccessor) event.getInput()).sexmod$setMoveVector(Vec2.ZERO);
        }
    }

    private void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (this.inScene()) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    private void onRenderPlayer(RenderPlayerEvent.Pre<?> event) {
        if (this.hiddenPlayers.contains(event.getRenderState().id) || ClientForms.draw(event)) {
            event.setCanceled(true);
        }
    }

    private void onRenderHand(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && this.hiddenPlayers.contains(player.getId())) {
            event.setCanceled(true);
        }
    }

    private boolean inScene() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && this.sceneGirl(player) != null;
    }

    private @Nullable BaseGirlEntity sceneGirl(LocalPlayer player) {
        for (BaseGirlEntity girl : player.level().getEntitiesOfClass(BaseGirlEntity.class, player.getBoundingBox().inflate(BaseGirlEntity.SCENE_LEASH))) {
            if (girl.isPartner(player) && girl.getCurrentAction() != Action.NULL || girl.isPlayedBy(player)) {
                return girl;
            }
        }
        return null;
    }
}
