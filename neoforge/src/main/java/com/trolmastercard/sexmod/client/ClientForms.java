package com.trolmastercard.sexmod.client;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.client.screen.FormMenuScreen;
import com.trolmastercard.sexmod.client.screen.FormPickerScreen;
import com.trolmastercard.sexmod.entity.Action;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.entity.GirlEquipment;
import com.trolmastercard.sexmod.entity.GoblinEntity;
import com.trolmastercard.sexmod.entity.GoblinLook;
import com.trolmastercard.sexmod.form.FormScenes;
import com.trolmastercard.sexmod.form.FormType;
import com.trolmastercard.sexmod.form.PlayerForm;
import com.trolmastercard.sexmod.form.PlayerForms;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderArmEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;

/**
 * Draws transformed players: every one of them has a girl of their type here that is in no level,
 * copies the player each tick and is drawn in their place. The state itself is the synced
 * {@link PlayerForm}; nothing here is sent anywhere.
 */
public final class ClientForms {
    /** How long a swing shows on girls that have a melee animation. */
    private static final int SWING_TICKS = 12;
    /** 1.12.2's hand box, 2 x 6 x 2, drawn at the size of an arm. */
    private static final ModelPart HAND = hand();

    private static final Map<Integer, Body> BODIES = new HashMap<>();
    /** The form each player's eye height was last set for. */
    private static final Map<Player, @Nullable FormType> EYES = new WeakHashMap<>();

    private ClientForms() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(ClientForms::onClientTick);
        NeoForge.EVENT_BUS.addListener(ClientForms::onRenderArm);
        NeoForge.EVENT_BUS.addListener(ClientForms::onInteract);
    }

    private static final class Body {
        final Player player;
        final FormType type;
        final BaseGirlEntity girl;
        int swing;
        boolean swinging;

        Body(Player player, FormType type, BaseGirlEntity girl) {
            this.player = player;
            this.type = type;
            this.girl = girl;
        }
    }

    /** A girl to show: never added to the level. */
    public static @Nullable BaseGirlEntity create(ClientLevel level, FormType type, int look) {
        BaseGirlEntity girl = type.entity().create(level, EntitySpawnReason.LOAD);
        if (girl != null) {
            girl.getEntityData().set(BaseGirlEntity.DATA_VARIANT, look);
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                girl.setItemSlot(slot, clothes(type, slot, ItemStack.EMPTY));
            }
        }
        return girl;
    }

    /** What the player wears; goblins and kobolds have leather under it that never comes off. */
    private static ItemStack clothes(FormType type, EquipmentSlot slot, ItemStack worn) {
        return worn.isEmpty() && type.hasLook() ? GoblinEntity.leather(slot) : worn;
    }

    // ------------------------------------------------------------------ following the player

    private static void onClientTick(ClientTickEvent.Post event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            BODIES.clear();
            return;
        }
        BODIES.values().removeIf(body -> body.player.isRemoved() || body.player.level() != level || PlayerForms.get(body.player) == null);
        for (AbstractClientPlayer player : level.players()) {
            PlayerForm form = PlayerForms.get(player);
            Body body = BODIES.get(player.getId());
            boolean fresh = body == null || body.player != player || form != null && body.type != form.type();
            if (form != null && fresh) {
                BaseGirlEntity girl = create(level, form.type(), form.look());
                body = girl == null ? null : new Body(player, form.type(), girl);
                if (body != null) {
                    BODIES.put(player.getId(), body);
                }
            }
            if (form != null && body != null) {
                copy(body, form);
            }
            FormType type = form == null ? null : form.type();
            if (EYES.get(player) != type) {
                EYES.put(player, type);
                player.refreshDimensions(); // the eye height follows the form
            }
        }
    }

    private static void copy(Body body, PlayerForm form) {
        Player player = body.player;
        BaseGirlEntity girl = body.girl;
        girl.setPos(player.getX(), player.getY(), player.getZ());
        girl.xo = girl.xOld = player.xo;
        girl.yo = girl.yOld = player.yo;
        girl.zo = girl.zOld = player.zo;
        girl.setDeltaMovement(player.getDeltaMovement());
        girl.setYRot(player.getYRot());
        girl.setXRot(player.getXRot());
        girl.yRotO = player.yRotO;
        girl.xRotO = player.xRotO;
        girl.yBodyRot = player.yBodyRot;
        girl.yBodyRotO = player.yBodyRotO;
        girl.yHeadRot = player.yHeadRot;
        girl.yHeadRotO = player.yHeadRotO;
        girl.setOnGround(player.onGround());
        girl.setPose(player.getPose());
        girl.tickCount = player.tickCount;
        girl.hurtTime = player.hurtTime;
        girl.deathTime = player.deathTime;
        girl.setInvisible(player.isInvisible());
        girl.calculateEntityAnimation(false);

        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.isArmor() && slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR) {
                show(girl, slot, clothes(body.type, slot, player.getItemBySlot(slot)));
            }
        }
        ItemStack held = player.getMainHandItem();
        boolean bow = held.getItem() instanceof BowItem;
        show(girl, GirlEquipment.WEAPON.slot, held);
        show(girl, GirlEquipment.BOW.slot, bow ? held : player.getOffhandItem());

        var data = girl.getEntityData();
        data.set(BaseGirlEntity.DATA_ATTACK_MODE, held.isEmpty() ? 0 : bow ? 2 : 1);
        data.set(BaseGirlEntity.DATA_DRESSED, form.dressed());
        if (body.type.hasLook()) {
            data.set(BaseGirlEntity.DATA_VARIANT, form.look()); // free of the tribe's limits, unlike applyDesign
        } else {
            girl.applyDesign(form.design());
        }
        if (player.swinging && !body.swinging) {
            body.swing = SWING_TICKS;
            data.set(BaseGirlEntity.DATA_ATTACK_COUNT, girl.getAttackCount() + 1);
        }
        body.swinging = player.swinging;
        body.swing--;
        data.set(BaseGirlEntity.DATA_ACTION, action(body, form, bow).ordinal());
    }

    private static void show(BaseGirlEntity girl, EquipmentSlot slot, ItemStack stack) {
        if (!ItemStack.matches(girl.getItemBySlot(slot), stack)) {
            girl.setItemSlot(slot, stack.copy());
        }
    }

    /** What she does, if her rig has an animation for it. */
    private static Action action(Body body, PlayerForm form, boolean bow) {
        Action action = form.changing() ? Action.STRIP
                : body.player.isPassenger() ? Action.RIDE
                : bow && body.player.isUsingItem() ? Action.BOW
                : body.swing > 0 ? Action.ATTACK : Action.NULL;
        if (action == Action.RIDE && body.girl.animationFor(action) == null) {
            action = Action.SIT;
        }
        return body.girl.animationFor(action) == null ? Action.NULL : action;
    }

    // ------------------------------------------------------------------ drawing

    /** Draws the girl instead of the player. Returns false for players without a form. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean draw(RenderPlayerEvent.Pre<?> event) {
        LivingEntityRenderState shown = event.getRenderState();
        Body body = BODIES.get(event.getRenderState().id);
        if (body == null) {
            return false;
        }
        Minecraft minecraft = Minecraft.getInstance();
        EntityRenderer renderer = minecraft.getEntityRenderDispatcher().getRenderer(body.girl);
        EntityRenderState state = renderer.createRenderState(body.girl, event.getPartialTick());
        if (state instanceof LivingEntityRenderState living) {
            // the player's own screens turn them in the state only
            living.bodyRot = shown.bodyRot;
            living.yRot = shown.yRot;
            living.xRot = shown.xRot;
            living.isInvisible = shown.isInvisible;
            living.isInvisibleToPlayer = shown.isInvisibleToPlayer;
            living.hasRedOverlay = shown.hasRedOverlay;
        }
        state.lightCoords = shown.lightCoords;
        state.outlineColor = shown.outlineColor;
        state.isDiscrete = shown.isDiscrete;
        state.distanceToCameraSq = shown.distanceToCameraSq;
        state.nameTag = shown.nameTag;
        state.scoreText = shown.scoreText;
        state.nameTagAttachment = shown.nameTagAttachment;
        renderer.submit(state, event.getPoseStack(), event.getSubmitNodeCollector(), minecraft.gameRenderer.getGameRenderState().levelRenderState.cameraRenderState);
        return true;
    }

    private static ModelPart hand() {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("hand", CubeListBuilder.create().texOffs(0, 0).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 6.0F, 2.0F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 16, 16).bakeRoot().getChild("hand");
    }

    /** The girl's hand in first person, with 1.12.2's hand textures, where the player's arm would be. */
    private static void onRenderArm(RenderArmEvent event) {
        PlayerForm form = PlayerForms.get(event.getPlayer());
        if (form == null) {
            return;
        }
        event.setCanceled(true);
        boolean right = event.getArm() == HumanoidArm.RIGHT;
        HAND.setPos(right ? -5.5F : 5.5F, 0.0F, 0.0F);
        HAND.setRotation(0.0F, 0.0F, right ? 0.1F : -0.1F);
        HAND.xScale = HAND.zScale = 1.5F;
        HAND.yScale = 2.0F;
        String file = switch (form.type()) {
            case JENNY, ELLIE -> form.type().getSerializedName() + (form.dressed() ? "/hand" : "/hand_nude");
            case LUNA -> "cat/hand";
            case GOBLIN -> "kobold/hand";
            default -> form.type().getSerializedName() + "/hand";
        };
        int tint = switch (form.type()) {
            case GOBLIN -> GoblinLook.unpack(form.look()).skinArgb();
            case KOBOLD -> com.trolmastercard.sexmod.entity.KoboldLook.unpack(form.look()).bodyArgb();
            default -> -1;
        };
        event.getSubmitNodeCollector().submitModelPart(HAND, event.getPoseStack(),
                RenderTypes.entityTranslucent(Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "textures/entity/" + file + ".png")),
                event.getPackedLight(), OverlayTexture.NO_OVERLAY, null, tint, null);
    }

    // ------------------------------------------------------------------ menus

    /** Right-clicking a player with an empty hand, when one of the two is a girl with scenes. */
    private static void onInteract(PlayerInteractEvent.EntityInteract event) {
        Entity target = event.getTarget();
        if (event.getEntity() instanceof LocalPlayer player && target instanceof Player other && event.getHand() == InteractionHand.MAIN_HAND
                && event.getItemStack().isEmpty() && FormScenes.girlOf(player, other) != null) {
            Minecraft.getInstance().setScreen(new FormMenuScreen(other, Objects.requireNonNull(PlayerForms.get(FormScenes.girlOf(player, other))).type().scenes));
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    static void openPicker() {
        Minecraft.getInstance().setScreen(new FormPickerScreen());
    }
}
