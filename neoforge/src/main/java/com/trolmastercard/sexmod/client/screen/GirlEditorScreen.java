package com.trolmastercard.sexmod.client.screen;

import com.trolmastercard.sexmod.client.ClientForms;
import com.trolmastercard.sexmod.client.GirlParts;
import com.trolmastercard.sexmod.custom.GirlDesign;
import com.trolmastercard.sexmod.custom.GirlEditing;
import com.trolmastercard.sexmod.custom.LookField;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.entity.GoblinEntity;
import com.trolmastercard.sexmod.entity.GoblinLook;
import com.trolmastercard.sexmod.entity.KoboldEntity;
import com.trolmastercard.sexmod.entity.KoboldLook;
import com.trolmastercard.sexmod.form.PlayerForm;
import com.trolmastercard.sexmod.form.PlayerForms;
import com.trolmastercard.sexmod.network.EditGirlPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The girl wand's editor: a goblin's or kobold's look, or the resource pack parts any other girl
 * wears. It works on a copy; "Done" sends the finished design to the server.
 */
public class GirlEditorScreen extends Screen {
    private static final int ROW = 18, ROWS = 9, WIDTH = 150;
    private final LivingEntity target;
    private final @Nullable BaseGirlEntity shown;
    private final List<LookField> fields;
    private GirlDesign design;
    private int page;
    private @Nullable Component message;

    /** @param target a girl, or the player for their own form */
    public GirlEditorScreen(LivingEntity target) {
        super(Component.translatable("screen.sexmod.girl_editor"));
        this.target = target;
        PlayerForm form = target instanceof Player player ? PlayerForms.get(player) : null;
        this.design = form != null ? form.design() : target instanceof BaseGirlEntity girl ? girl.getDesign() : GirlDesign.PLAIN;
        net.minecraft.client.multiplayer.ClientLevel level = (net.minecraft.client.multiplayer.ClientLevel) target.level();
        if (form != null) {
            this.shown = ClientForms.create(level, form.type(), form.look());
        } else {
            this.shown = target instanceof BaseGirlEntity girl ? (BaseGirlEntity) girl.getType().create(level, EntitySpawnReason.LOAD) : null;
        }
        if (this.shown != null) {
            var data = this.shown.getEntityData();
            data.set(BaseGirlEntity.DATA_DRESSED, form != null ? form.dressed() : ((BaseGirlEntity) target).isDressed());
            if (target instanceof BaseGirlEntity girl) {
                data.set(BaseGirlEntity.DATA_VARIANT, girl instanceof GoblinEntity || girl instanceof KoboldEntity ? girl.getVariant() : 0);
                for (EquipmentSlot slot : EquipmentSlot.values()) {
                    this.shown.setItemSlot(slot, girl.getItemBySlot(slot).copy());
                }
            }
        }
        this.fields = this.shown instanceof GoblinEntity ? GoblinLook.FIELDS
                : !(this.shown instanceof KoboldEntity) ? List.of()
                : form != null ? KoboldLook.FIELDS : KoboldLook.FIELDS.subList(2, KoboldLook.FIELDS.size());
        this.preview();
    }

    private void preview() {
        if (this.shown != null) {
            if (this.fields.isEmpty()) {
                this.shown.applyDesign(this.design);
            } else {
                this.shown.getEntityData().set(BaseGirlEntity.DATA_VARIANT, this.design.look());
            }
        }
    }

    private void change(GirlDesign design) {
        this.design = design;
        this.message = null;
        this.preview();
        this.rebuildWidgets();
    }

    private int left() {
        return this.width / 2 - 10;
    }

    private int top() {
        return Math.max(24, (this.height - ROW * (ROWS + 1) - 30) / 2);
    }

    /** What can be put on her, then whatever she wears that this client has no pack for. */
    private List<Identifier> choices() {
        if (this.shown == null || !this.shown.wearsParts()) {
            return List.of();
        }
        List<Identifier> choices = new ArrayList<>(GirlParts.fitting(this.shown));
        this.design.parts().stream().filter(id -> !choices.contains(id)).forEach(choices::add);
        return choices;
    }

    @Override
    protected void init() {
        int x = this.left(), y = this.top();
        for (LookField field : this.fields) {
            this.addRenderableWidget(Button.builder(Component.literal("<"), button -> this.change(this.design.withLook(field.turn(this.design.look(), -1))))
                    .bounds(x, y, ROW - 2, ROW - 2).build());
            this.addRenderableWidget(Button.builder(Component.literal(">"), button -> this.change(this.design.withLook(field.turn(this.design.look(), 1))))
                    .bounds(x + WIDTH - ROW + 2, y, ROW - 2, ROW - 2).build());
            y += ROW;
        }
        List<Identifier> choices = this.choices();
        int pages = Math.max(1, (choices.size() + ROWS - 1) / ROWS);
        this.page = Math.floorMod(this.page, pages);
        for (Identifier id : choices.subList(this.page * ROWS, Math.min(choices.size(), (this.page + 1) * ROWS))) {
            boolean worn = this.design.parts().contains(id), known = GirlParts.get(id) != null;
            Component name = known ? GirlParts.name(id) : Component.translatable("screen.sexmod.part_missing", id.toString());
            this.addRenderableWidget(Button.builder(Component.literal(worn ? "[x] " : "[ ] ").append(name).withStyle(worn ? ChatFormatting.GREEN : ChatFormatting.WHITE),
                    button -> this.change(this.design.toggle(id, GirlParts.replacedBy(id)))).bounds(x, y, WIDTH, ROW - 2).build());
            y += ROW;
        }
        if (pages > 1) {
            int pageY = this.top() + ROW * ROWS;
            this.addRenderableWidget(Button.builder(Component.literal("<"), button -> this.turn(-1)).bounds(x, pageY, ROW - 2, ROW - 2).build());
            this.addRenderableWidget(Button.builder(Component.literal(">"), button -> this.turn(1)).bounds(x + WIDTH - ROW + 2, pageY, ROW - 2, ROW - 2).build());
        }
        int bottom = this.top() + ROW * (ROWS + 1) + 4, step = 76, start = this.width / 2 - step * 2;
        this.addRenderableWidget(Button.builder(Component.translatable("screen.sexmod.copy_code"), button -> {
            this.minecraft.keyboardHandler.setClipboard(this.design.code());
            this.message = Component.translatable("message.sexmod.code_copied");
        }).bounds(start, bottom, step - 4, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("screen.sexmod.paste_code"), button -> {
            GirlDesign pasted = GirlDesign.parse(this.minecraft.keyboardHandler.getClipboard().trim());
            if (pasted == null) {
                this.message = Component.translatable("message.sexmod.bad_model_code");
            } else {
                this.change(pasted);
            }
        }).bounds(start + step, bottom, step - 4, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> {
            ClientPacketDistributor.sendToServer(new EditGirlPayload(this.target.getId(), this.design.code()));
            this.onClose();
        }).bounds(start + step * 2, bottom, step - 4, 20).build());
        this.addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), button -> this.onClose()).bounds(start + step * 3, bottom, step - 4, 20).build());
    }

    private void turn(int by) {
        this.page += by;
        this.rebuildWidgets();
    }

    /** The rules may turn against the player while the screen is open: she walks off, a scene starts. */
    @Override
    public void tick() {
        if (this.shown != null) {
            this.shown.tickCount++;
        }
        boolean gone = this.target instanceof BaseGirlEntity girl ? GirlEditing.refusal(this.minecraft.player, girl) != null
                : PlayerForms.get(this.minecraft.player) == null;
        if (gone) {
            this.onClose();
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int x = this.left(), y = this.top();
        graphics.centeredText(this.font, this.message != null ? this.message : this.title, this.width / 2, y - 14, 0xFFFFFFFF);
        for (LookField field : this.fields) {
            graphics.centeredText(this.font, Component.translatable("screen.sexmod.look." + field.name(), field.get(this.design.look()) + 1), x + WIDTH / 2, y + 4, 0xFFFFFFFF);
            y += ROW;
        }
        if (this.fields.isEmpty() && this.choices().isEmpty()) {
            graphics.textWithWordWrap(this.font, Component.translatable("screen.sexmod.no_parts"), x, y, WIDTH, 0xFFC0C0C0);
        }
        if (this.shown != null) {
            int size = (int) (105.0F / Math.max(1.0F, this.shown.getBbHeight()));
            InventoryScreen.extractEntityInInventoryFollowsMouse(graphics, x - 130, this.top(), x - 20, this.top() + ROW * ROWS, size, 0.0F, mouseX, mouseY, this.shown);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
