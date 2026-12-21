package com.trolmastercard.sexmod.client.screen;

import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.client.ClientTribe;
import com.trolmastercard.sexmod.item.DragonStaffItem;
import com.trolmastercard.sexmod.network.StaffCommandPayload;
import com.trolmastercard.sexmod.network.TribeInfoPayload;
import com.trolmastercard.sexmod.tribe.Tribe;
import com.trolmastercard.sexmod.tribe.TribeTask;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * The Dragon Staff's command wheel, as in 1.12.2: hold use, move to a field, let go. It shows what
 * the block the player looks at allows, but only sends the command; the server decides.
 */
public class StaffWheelScreen extends Screen {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Fapcraft.MOD_ID, "textures/gui/command.png");
    private static final int FIELD = 64, SHEET = 256, GAP = 6;
    private static final int[] FRAME = {0, 0}, AXE = {64, 0}, PICKAXE = {128, 0}, CHEST = {192, 0}, BED = {0, 64}, FOLLOW = {64, 64},
            CROSS = {128, 64}, GLASS = {192, 64};

    /** @param command what to send, or null for the looking glass, which only changes this client's view */
    private record Field(int column, int row, int[] icon, boolean on, String label, Tribe.@Nullable Command command) {
    }

    private List<Field> fields = List.of();
    private final long opened = net.minecraft.util.Util.getMillis();

    public StaffWheelScreen() {
        super(Component.translatable("item.sexmod.dragon_staff"));
    }

    @Override
    protected void init() {
        this.update();
    }

    private void update() {
        TribeInfoPayload tribe = ClientTribe.info();
        java.util.ArrayList<Field> now = new java.util.ArrayList<>();
        now.add(new Field(0, 0, FOLLOW, tribe.following(), tribe.following() ? "stay" : "follow", Tribe.Command.FOLLOW));
        now.add(new Field(1, 1, GLASS, ClientTribe.showMembers, ClientTribe.showMembers ? "hide" : "show", null));
        if (this.minecraft.player.pick(this.minecraft.player.blockInteractionRange(), 1.0F, false) instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = hit.getBlockPos();
            BlockState state = this.minecraft.level.getBlockState(pos);
            if (state.getBlock() instanceof BedBlock) {
                boolean marked = tribe.beds().contains(pos) || tribe.beds().contains(pos.relative(BedBlock.getConnectedDirection(state)));
                now.add(new Field(0, 1, BED, marked, marked ? "unmark" : "bed", Tribe.Command.MARK));
            } else if (state.getBlock() instanceof ChestBlock) {
                boolean marked = tribe.chests().contains(pos);
                now.add(new Field(0, 1, CHEST, marked, marked ? "unmark" : "chest", Tribe.Command.MARK));
            } else if (TribeTask.isLog(state) || TribeTask.isDiggable(state)) {
                boolean marked = tribe.targets().contains(pos), log = TribeTask.isLog(state);
                now.add(new Field(1, 0, log ? AXE : PICKAXE, marked, marked ? "cancel" : log ? "fell" : "mine", Tribe.Command.WORK));
            }
        }
        this.fields = List.copyOf(now);
    }

    @Override
    public void tick() {
        if (!DragonStaffItem.isHeldBy(this.minecraft.player)) {
            this.onClose();
            return;
        }
        this.update();
    }

    private @Nullable Field at(double mouseX, double mouseY) {
        double dx = mouseX - this.width / 2.0, dy = mouseY - this.height / 2.0;
        if (Math.abs(dx) < GAP / 2.0 && Math.abs(dy) < GAP / 2.0) {
            return null;
        }
        for (Field field : this.fields) {
            if (field.column == (dx < 0 ? 0 : 1) && field.row == (dy < 0 ? 0 : 1)) {
                return field;
            }
        }
        return null;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        Field field = this.at(event.x(), event.y());
        if (field != null) {
            if (field.command == null) {
                ClientTribe.showMembers = !ClientTribe.showMembers;
            } else {
                ClientPacketDistributor.sendToServer(new StaffCommandPayload(field.command.id()));
            }
        }
        this.onClose();
        return true;
    }

    /** The world stays visible: the player needs to see what they point at. */
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        Field hovered = this.at(mouseX, mouseY);
        float pop = easeOutBack(Math.min(1.0F, (net.minecraft.util.Util.getMillis() - this.opened) / 200.0F));
        for (Field field : this.fields) {
            float scale = pop * (field == hovered ? 1.15F : 1.0F);
            var pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(this.width / 2.0F + (field.column == 0 ? -1 : 1) * (FIELD + GAP) / 2.0F,
                    this.height / 2.0F + (field.row == 0 ? -1 : 1) * (FIELD + GAP) / 2.0F);
            pose.scale(scale, scale);
            icon(graphics, FRAME);
            icon(graphics, field.icon);
            if (field.on) {
                icon(graphics, CROSS);
            }
            pose.popMatrix();
        }
        if (hovered != null) {
            graphics.centeredText(this.font, Component.translatable("screen.sexmod.staff." + hovered.label), this.width / 2,
                    this.height / 2 + FIELD + GAP + 14, 0xFFFFFFFF);
        }
    }

    private static void icon(GuiGraphicsExtractor graphics, int[] uv) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, -FIELD / 2, -FIELD / 2, uv[0], uv[1], FIELD, FIELD, SHEET, SHEET);
    }

    private static float easeOutBack(float t) {
        float u = t - 1.0F;
        return 1.0F + 2.70158F * u * u * u + 1.70158F * u * u;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
