package com.trolmastercard.sexmod.client.render;

import com.geckolib.animatable.GeoAnimatable;
import com.geckolib.cache.model.BakedGeoModel;
import com.geckolib.cache.model.GeoBone;
import com.geckolib.constant.dataticket.DataTicket;
import com.geckolib.renderer.base.GeoRenderState;
import com.geckolib.renderer.base.GeoRenderer;
import com.geckolib.renderer.base.PerBoneRender;
import com.geckolib.renderer.base.RenderPassInfo;
import com.geckolib.renderer.layer.GeoRenderLayer;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.entity.BaseGirlEntity;
import com.trolmastercard.sexmod.entity.GoblinEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;

/**
 * Her armor, drawn on the rig's own {@code armor*} bones as 1.12.2 did: the bones of a worn
 * piece show, the bones it covers ({@link ArmorBones#flesh}) hide, and the material picks a band
 * of her texture, side by side to the right of the armor UVs: diamond and anything else at the
 * bones' own UVs, gold 72 px to the right, iron 144 px, chainmail 216 px, leather 288 px, tinted
 * with its dye. Bones of empty slots stay hidden.
 * <p>
 * 1.12.2 drew chainmail with the iron band; the texture has a chainmail band of its own, so it is
 * used here.
 */
public class ArmorLayer<T extends GeoAnimatable, R extends GeoRenderState> extends GeoRenderLayer<T, Void, R> {
    private static final DataTicket<WornArmor> WORN = DataTicket.create(Fapcraft.MOD_ID + "_worn_armor", WornArmor.class);
    private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    /** 1.12.2's band width: 72 px of the 4096 px wide girl texture. */
    private static final float BAND = 72F / 4096F;
    private static final Map<BakedGeoModel, List<String>> ALL_ARMOR_BONES = Collections.synchronizedMap(new WeakHashMap<>());

    private final ArmorBones bones;
    private final Identifier texture;

    public ArmorLayer(GeoRenderer<T, Void, R> renderer, ArmorBones bones, Identifier texture) {
        super(renderer);
        this.bones = bones;
        this.texture = texture;
    }

    @Override
    public void addRenderData(T animatable, @Nullable Void relatedObject, R renderState, float partialTick) {
        if (!(animatable instanceof BaseGirlEntity girl) || girl instanceof GoblinEntity goblin && GoblinLayer.hiddenFromCarrier(goblin)) {
            return;
        }
        Map<EquipmentSlot, Look> looks = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            Look look = look(girl.getItemBySlot(slot));
            if (look != null) {
                looks.put(slot, look);
            }
        }
        renderState.addGeckolibData(WORN, new WornArmor(looks));
    }

    /** How a piece looks on her, or null if the slot shows nothing. */
    static @Nullable Look look(ItemStack stack) {
        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
        if (stack.isEmpty() || equippable == null) {
            return null;
        }
        ResourceKey<EquipmentAsset> asset = equippable.assetId().orElse(null);
        if (asset == EquipmentAssets.GOLD) {
            return new Look(1, -1);
        }
        if (asset == EquipmentAssets.IRON) {
            return new Look(2, -1);
        }
        if (asset == EquipmentAssets.CHAINMAIL) {
            return new Look(3, -1);
        }
        if (asset == EquipmentAssets.LEATHER) {
            return new Look(4, DyedItemColor.getOrDefault(stack, DyedItemColor.LEATHER_COLOR));
        }
        return new Look(0, -1);
    }

    @Override
    public void preRender(RenderPassInfo<R> pass, SubmitNodeCollector renderTasks) {
        if (!pass.willRender()) {
            return;
        }
        WornArmor worn = this.worn(pass);
        List<String> armorBones = ALL_ARMOR_BONES.computeIfAbsent(pass.model(), ArmorLayer::armorBones);
        pass.addBoneUpdater((info, snapshots) -> {
            // The main pass never draws armor bones; the per-bone tasks below draw the worn ones.
            for (String bone : armorBones) {
                snapshots.get(bone).ifPresent(snapshot -> snapshot.skipRender(true).skipChildrenRender(true));
            }
            for (EquipmentSlot slot : worn.looks.keySet()) {
                if (this.bones.armor(slot).stream().noneMatch(armorBones::contains)) {
                    continue; // this model shows no armor for the slot (her nude model): keep her body whole
                }
                for (String bone : this.bones.flesh(slot)) {
                    snapshots.get(bone).ifPresent(snapshot -> snapshot.skipRender(true).skipChildrenRender(true));
                }
            }
        });
    }

    @Override
    public void addPerBoneRender(RenderPassInfo<R> pass, BiConsumer<GeoBone, PerBoneRender<R>> consumer) {
        if (!pass.willRender()) {
            return;
        }
        for (Map.Entry<EquipmentSlot, Look> entry : this.worn(pass).looks.entrySet()) {
            Look look = entry.getValue();
            for (String name : this.bones.armor(entry.getKey())) {
                pass.model().getBone(name).ifPresent(bone -> consumer.accept(bone, (p, b, tasks) -> this.submit(p, b, look, tasks)));
            }
        }
    }

    private WornArmor worn(RenderPassInfo<R> pass) {
        WornArmor worn = pass.getGeckolibData(WORN);
        return worn == null ? WornArmor.NONE : worn;
    }

    private void submit(RenderPassInfo<R> pass, GeoBone bone, Look look, SubmitNodeCollector renderTasks) {
        List<RigCubes.Posed> cubes = new ArrayList<>();
        RigCubes.collect(bone, pass.poseStack(), b -> b.name().startsWith("armorNipple"), cubes);
        if (cubes.isEmpty()) {
            return;
        }
        int light = pass.packedLight();
        int overlay = pass.packedOverlay();
        int color = look.tint == -1 ? pass.renderColor() : ARGB.multiply(pass.renderColor(), ARGB.opaque(look.tint));
        float uOffset = BAND * look.bands;
        renderTasks.submitCustomGeometry(pass.poseStack(), RenderTypes.entityCutout(this.texture),
                (pose, buffer) -> RigCubes.emit(cubes, buffer, light, overlay, color, uOffset, quad -> true));
    }

    private static List<String> armorBones(BakedGeoModel model) {
        List<String> names = new ArrayList<>();
        ArrayDeque<GeoBone> queue = new ArrayDeque<>(List.of(model.topLevelBones()));
        while (!queue.isEmpty()) {
            GeoBone bone = queue.poll();
            if (bone.name().startsWith("armor")) {
                names.add(bone.name());
            }
            queue.addAll(List.of(bone.children()));
        }
        return List.copyOf(names);
    }

    /** @param bands texture bands right of the bones' own UVs; @param tint RGB dye, or -1 */
    record Look(int bands, int tint) {
    }

    private record WornArmor(Map<EquipmentSlot, Look> looks) {
        static final WornArmor NONE = new WornArmor(Map.of());
    }
}
