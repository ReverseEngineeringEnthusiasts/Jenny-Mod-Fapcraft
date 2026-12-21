package com.trolmastercard.sexmod.registry;

import com.mojang.serialization.Codec;
import com.trolmastercard.sexmod.Fapcraft;
import com.trolmastercard.sexmod.form.FormState;
import com.trolmastercard.sexmod.form.FormType;
import com.trolmastercard.sexmod.form.PlayerForm;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.List;
import java.util.function.Supplier;

public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Fapcraft.MOD_ID);

    /** Only present on transformed players. Everyone who sees them gets it. */
    public static final Supplier<AttachmentType<PlayerForm>> FORM = ATTACHMENTS.register("player_form",
            () -> AttachmentType.builder(() -> new PlayerForm(FormType.JENNY, true, false, 0, List.of()))
                    .serialize(PlayerForm.CODEC).copyOnDeath().sync(PlayerForm.STREAM_CODEC).build());

    /** Set for players who never want to be asked for a scene. */
    public static final Supplier<AttachmentType<Boolean>> NO_REQUESTS = ATTACHMENTS.register("no_scene_requests",
            () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL.fieldOf("value")).copyOnDeath().build());

    public static final Supplier<AttachmentType<FormState>> FORM_STATE = ATTACHMENTS.register("form_state",
            () -> AttachmentType.builder(FormState::new).build());

    /** The version of the guide book the player last got in this world, 0 for none. */
    public static final Supplier<AttachmentType<Integer>> GUIDE = ATTACHMENTS.register("guide_book",
            () -> AttachmentType.builder(() -> 0).serialize(Codec.INT.fieldOf("version")).copyOnDeath().build());

    private ModAttachments() {
    }
}
