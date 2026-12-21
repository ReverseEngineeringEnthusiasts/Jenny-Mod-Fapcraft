package com.trolmastercard.sexmod.client.render;

import net.minecraft.world.entity.EquipmentSlot;

import java.util.List;
import java.util.Map;

/**
 * Which bones of a girl's rig show each armor piece, and which of her own bones it covers
 * (1.12.2's {@code IGirlModelInfo}: {@code HeadArmor}/{@code Attachments}, {@code TopArmor}/
 * {@code Top}, {@code BottomArmor}/{@code Bottom}, {@code ShoesArmor}/{@code Shoes}).
 *
 * @param armor bones drawn while the slot holds armor
 * @param flesh bones hidden while it does
 */
public record ArmorBones(Map<EquipmentSlot, List<String>> armor, Map<EquipmentSlot, List<String>> flesh) {
    public static final ArmorBones NONE = new ArmorBones(Map.of(), Map.of());

    /** From 1.12.2's {@code JennyNpcModel}. Only her dressed model has armor bones. */
    public static final ArmorBones JENNY = new ArmorBones(
            Map.of(
                    EquipmentSlot.HEAD, List.of("armorHelmet"),
                    EquipmentSlot.CHEST, List.of("armorShoulderR", "armorShoulderL", "armorChest", "armorBoobs"),
                    EquipmentSlot.LEGS, List.of("armorBootyR", "armorBootyL", "armorPantsLowL", "armorPantsLowR",
                            "armorPantsUpR", "armorPantsUpL", "armorHip"),
                    EquipmentSlot.FEET, List.of("armorShoesL", "armorShoesR")),
            Map.of(
                    EquipmentSlot.CHEST, List.of("boobsFlesh", "upperBodyL", "upperBodyR"),
                    EquipmentSlot.LEGS, List.of("fleshL", "fleshR", "vagina", "curvesL", "curvesR", "kneeL", "kneeR")));

    /**
     * From 1.12.2's {@code EllieNpcModel}: Jenny's armor bones, plus her headband (hidden under a
     * helmet) and her hotpants and slip (hidden under leggings). Only her dressed model has them.
     */
    public static final ArmorBones ELLIE = new ArmorBones(
            JENNY.armor,
            Map.of(
                    EquipmentSlot.HEAD, List.of("headband"),
                    EquipmentSlot.CHEST, List.of("boobsFlesh", "upperBodyL", "upperBodyR"),
                    EquipmentSlot.LEGS, List.of("fleshL", "fleshR", "vagina", "hotpants", "slip", "curvesL", "curvesR", "kneeL", "kneeR")));

    /**
     * From 1.12.2's {@code BiaNpcModel}: Jenny's armor bones; her leaves are hidden under a helmet
     * and she wears a bra and a slip.
     */
    public static final ArmorBones BIA = new ArmorBones(
            JENNY.armor,
            Map.of(
                    EquipmentSlot.HEAD, List.of("leaf7", "leaf8"),
                    EquipmentSlot.CHEST, List.of("bra", "upperBodyR", "upperBodyL"),
                    EquipmentSlot.LEGS, List.of("slip", "fleshL", "fleshR", "vagina", "curvesL", "curvesR", "kneeL", "kneeR")));

    /** From 1.12.2's {@code SlimeNpcModel}; she has no companion menu, so it only matters for mobs' gear. */
    public static final ArmorBones SLIME = new ArmorBones(
            JENNY.armor,
            Map.of(
                    EquipmentSlot.HEAD, List.of("bigblob"),
                    EquipmentSlot.CHEST, List.of("boobsFlesh", "upperBodyL", "upperBodyR", "cloth"),
                    EquipmentSlot.LEGS, List.of("fleshL", "fleshR", "vagina", "curvesL", "curvesR", "kneeL", "kneeR")));

    /**
     * From 1.12.2's {@code CatNpcModel} (Luna): Jenny's armor bones; her clothes are hidden under a
     * chestplate or leggings. Her one model has the armor bones whether she is dressed or not.
     */
    public static final ArmorBones LUNA = new ArmorBones(
            JENNY.armor,
            Map.of(
                    EquipmentSlot.CHEST, List.of("boobsFlesh", "cloth"),
                    EquipmentSlot.LEGS, List.of("fleshL", "fleshR", "vagina", "curvesL", "curvesR", "kneeL", "kneeR", "cloth")));

    /** From 1.12.2's {@code GoblinNpcModel}; {@link GoblinLayer} draws her body and always leaves out what the clothes cover. */
    public static final ArmorBones GOBLIN = new ArmorBones(
            Map.of(
                    EquipmentSlot.CHEST, List.of("armorBoobL", "armorBoobR"),
                    EquipmentSlot.LEGS, List.of("armorCheekR", "armorCheekL", "armorLegL", "armorLegR", "armorShinL", "armorShinR", "armorTorso"),
                    EquipmentSlot.FEET, List.of("armorFootL", "armorFootR")),
            Map.of());

    /** From 1.12.2's {@code KoboldNpcModel}, without the chest piece {@link KoboldLayer} leaves out as well. */
    public static final ArmorBones KOBOLD = new ArmorBones(
            Map.of(
                    EquipmentSlot.HEAD, List.of("armorHelmet"),
                    EquipmentSlot.CHEST, List.of("armorShoulderR", "armorShoulderL", "armorChest"),
                    EquipmentSlot.LEGS, List.of("armorBootyR", "armorBootyL", "armorPantsLowL", "armorPantsLowR",
                            "armorPantsUpR", "armorPantsUpL", "armorHip", "armorKneeL", "armorKneeR"),
                    EquipmentSlot.FEET, List.of("armorShoesL", "armorShoesR")),
            Map.of());

    public List<String> armor(EquipmentSlot slot) {
        return this.armor.getOrDefault(slot, List.of());
    }

    public List<String> flesh(EquipmentSlot slot) {
        return this.flesh.getOrDefault(slot, List.of());
    }
}
