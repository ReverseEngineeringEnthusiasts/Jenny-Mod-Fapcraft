package com.trolmastercard.sexmod.custom;

import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * What the girl wand edits, and the "model code" players share: a goblin's or kobold's look and the
 * ids of the custom parts a girl wears, written as {@code <look in hex>$<part>,<part>}.
 * <p>
 * The parts live in resource packs, so the server only knows their ids (like
 * {@code minecraft:item_model}). A client without the pack draws the girl without them.
 */
public record GirlDesign(int look, List<Identifier> parts) {
    public static final int MAX_PARTS = 16, MAX_ID = 100, MAX_CODE = 1024;
    public static final GirlDesign PLAIN = new GirlDesign(0, List.of());

    public GirlDesign {
        parts = List.copyOf(parts);
    }

    /** The design {@code code} stands for, or null if it is not a valid code. Codes come from clients. */
    public static @Nullable GirlDesign parse(String code) {
        int split = code.indexOf('$');
        if (split < 0 || code.length() > MAX_CODE) {
            return null;
        }
        String look = code.substring(0, split);
        List<Identifier> parts = parseParts(code.substring(split + 1));
        if (parts == null || !look.matches("[0-9a-f]{0,8}")) {
            return null;
        }
        return new GirlDesign(look.isEmpty() ? 0 : Integer.parseUnsignedInt(look, 16), parts);
    }

    /** The ids in a comma-separated list, or null if one is malformed or there are too many. */
    public static @Nullable List<Identifier> parseParts(String list) {
        if (list.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<Identifier> parts = new LinkedHashSet<>();
        for (String id : list.split(",", MAX_PARTS + 1)) {
            Identifier part = id.length() > MAX_ID || id.indexOf(':') < 1 ? null : Identifier.tryParse(id);
            if (part == null) {
                return null;
            }
            parts.add(part);
        }
        return parts.size() > MAX_PARTS ? null : List.copyOf(parts);
    }

    public String partList() {
        return String.join(",", this.parts.stream().map(Identifier::toString).toList());
    }

    public String code() {
        return (this.look == 0 ? "" : Integer.toHexString(this.look)) + "$" + this.partList();
    }

    public GirlDesign withLook(int look) {
        return new GirlDesign(look, this.parts);
    }

    public GirlDesign withParts(List<Identifier> parts) {
        return new GirlDesign(this.look, parts);
    }

    /** With {@code part} put on or taken off; {@code replaced} come off when it is put on. */
    public GirlDesign toggle(Identifier part, List<Identifier> replaced) {
        List<Identifier> parts = new ArrayList<>(this.parts);
        if (!parts.remove(part)) {
            parts.removeAll(replaced);
            if (parts.size() < MAX_PARTS) {
                parts.add(part);
            }
        }
        return this.withParts(parts);
    }
}
