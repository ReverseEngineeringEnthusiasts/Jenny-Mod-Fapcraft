package com.trolmastercard.sexmod.registry;

import com.trolmastercard.sexmod.entity.GoblinEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Comparator;

/** 1.12.2's commands. */
public final class ModCommands {
    public static final String LOCATE_LAIR = "locatenearestgoblinlair";

    private ModCommands() {
    }

    static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal(LOCATE_LAIR).executes(context -> locateLair(context.getSource())));
    }

    /** The nearest queen that is loaded, as in 1.12.2. */
    private static int locateLair(CommandSourceStack source) {
        if (source.getLevel().dimension() == Level.NETHER || source.getLevel().dimension() == Level.END) {
            source.sendFailure(Component.translatable("commands.sexmod.goblin_lair.dimension"));
            return 0;
        }
        return source.getLevel().getEntities(ModEntities.GOBLIN.get(), goblin -> goblin.getRole() == GoblinEntity.Role.QUEEN).stream()
                .min(Comparator.comparingDouble(goblin -> goblin.distanceToSqr(source.getPosition())))
                .map(queen -> {
                    BlockPos pos = queen.blockPosition();
                    source.sendSuccess(() -> Component.translatable("commands.sexmod.goblin_lair.found", pos.getX(), pos.getY(), pos.getZ())
                            .withStyle(ChatFormatting.YELLOW), false);
                    return 1;
                }).orElseGet(() -> {
                    source.sendFailure(Component.translatable("commands.sexmod.goblin_lair.none"));
                    return 0;
                });
    }
}
