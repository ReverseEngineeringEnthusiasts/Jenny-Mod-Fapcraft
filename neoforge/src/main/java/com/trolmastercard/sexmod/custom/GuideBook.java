package com.trolmastercard.sexmod.custom;

import com.trolmastercard.sexmod.ModConfig;
import com.trolmastercard.sexmod.registry.ModAttachments;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.ArrayList;
import java.util.List;

/** The in-game guide: a vanilla written book every player gets once per world, translated on the client. */
public final class GuideBook {
    /** Raise it when the pages change enough that everyone should get the new book. */
    public static final int VERSION = 1;
    /** {@code guide.sexmod.<1..PAGES>} in the translations. A page holds about 14 lines of 19 characters. */
    public static final int PAGES = 14;

    /** The reader's own keys, as %1$s, %2$s and %3$s in the pages. */
    private static final Component LEAVE = Component.keybind("key.sexmod.leave_scene"), GOBLIN = Component.keybind("key.sexmod.goblin_menu"),
            CLOTHES = Component.keybind("key.sexmod.form_clothes");

    private GuideBook() {
    }

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && ModConfig.GUIDE_BOOK.get()) {
            giveOnce(player);
        }
    }

    public static boolean giveOnce(ServerPlayer player) {
        if (player.getData(ModAttachments.GUIDE) >= VERSION) {
            return false;
        }
        player.setData(ModAttachments.GUIDE, VERSION);
        ItemStack book = create();
        if (!player.getInventory().add(book)) {
            player.drop(book, false);
        }
        return true;
    }

    public static ItemStack create() {
        List<Filterable<Component>> pages = new ArrayList<>();
        for (int page = 1; page <= PAGES; page++) {
            pages.add(Filterable.passThrough(Component.translatable("guide.sexmod." + page, LEAVE, GOBLIN, CLOTHES)));
        }
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough("Fapcraft Guide"), "Fapcraft", 0, pages, true));
        return book;
    }
}
