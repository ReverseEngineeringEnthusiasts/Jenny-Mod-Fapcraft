package com.trolmastercard.sexmod.registry;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.trolmastercard.sexmod.custom.GirlEditing;
import com.trolmastercard.sexmod.entity.GoblinEntity;
import com.trolmastercard.sexmod.form.FormScenes;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Comparator;

/** 1.12.2's commands, and the answers to scene requests. */
public final class ModCommands {
    public static final String LOCATE_LAIR = "locatenearestgoblinlair", SET_MODEL_CODE = "setmodelcode";

    private ModCommands() {
    }

    static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal(LOCATE_LAIR).executes(context -> locateLair(context.getSource())));
        event.getDispatcher().register(setModelCode());
        event.getDispatcher().register(Commands.literal(FormScenes.COMMAND)
                .then(answer("accept", true)).then(answer("decline", false))
                .then(Commands.literal("requests").then(requests("on", true)).then(requests("off", false))));
    }

    /** Gives the girl the player looks at, or their own form, the design of a model code. Same rules as the wand. */
    private static LiteralArgumentBuilder<CommandSourceStack> setModelCode() {
        return Commands.literal(SET_MODEL_CODE).then(Commands.argument("code", StringArgumentType.greedyString())
                .executes(context -> GirlEditing.editLookedAt(context.getSource().getPlayerOrException(), StringArgumentType.getString(context, "code")) ? 1 : 0));
    }

    /** What the buttons of a scene request run ({@link FormScenes}). */
    private static LiteralArgumentBuilder<CommandSourceStack> answer(String name, boolean accept) {
        return Commands.literal(name).then(Commands.argument("player", StringArgumentType.word()).executes(context -> {
            if (FormScenes.answer(context.getSource().getPlayerOrException(), StringArgumentType.getString(context, "player"), accept)) {
                return 1;
            }
            context.getSource().sendFailure(Component.translatable("message.sexmod.request_gone"));
            return 0;
        }));
    }

    /** Whether other players may ask this one for a scene. */
    private static LiteralArgumentBuilder<CommandSourceStack> requests(String name, boolean on) {
        return Commands.literal(name).executes(context -> {
            context.getSource().getPlayerOrException().setData(ModAttachments.NO_REQUESTS, !on);
            context.getSource().sendSuccess(() -> Component.translatable("commands.sexmod.requests." + name), false);
            return 1;
        });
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
