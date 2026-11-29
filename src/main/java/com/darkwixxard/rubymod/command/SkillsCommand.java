package com.darkwixxard.rubymod.command;

import com.darkwixxard.rubymod.RubyMod;
import com.darkwixxard.rubymod.capability.IPlayerStats;
import com.darkwixxard.rubymod.capability.PlayerStatsProvider;
import com.darkwixxard.rubymod.capability.Skills;
import com.darkwixxard.rubymod.world.EventHandlers;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * /skills                 – zeigt Level, XP, Skillpunkte und Skills
 * /skills spend <skill>   – gibt einen Skillpunkt aus
 * /skills reset           – (OP) setzt alle Skills zurück und erstattet die Punkte
 * /skills addxp <menge>   – (OP) vergibt XP, z. B. zum Testen
 */
@Mod.EventBusSubscriber(modid = RubyMod.MODID)
public final class SkillsCommand {
    private SkillsCommand() {
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("skills")
                .executes(SkillsCommand::show)
                .then(Commands.literal("spend")
                        .then(Commands.argument("skill", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(Skills.ALL, builder))
                                .executes(SkillsCommand::spend)))
                .then(Commands.literal("reset")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(SkillsCommand::reset))
                .then(Commands.literal("addxp")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                .executes(SkillsCommand::addXp))));
    }

    private static int show(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        IPlayerStats cap = stats(player);
        if (cap == null) return 0;
        StringBuilder sb = new StringBuilder();
        sb.append("Level ").append(cap.getLevel())
                .append(" – XP ").append(cap.getExp()).append('/').append(cap.getExpToNext())
                .append(" – Skillpunkte: ").append(cap.getSkillPoints());
        for (String s : Skills.ALL) {
            sb.append("\n  ").append(s).append(": ").append(cap.getSkillLevel(s));
        }
        String text = sb.toString();
        ctx.getSource().sendSuccess(() -> Component.literal(text).withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    private static int spend(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String skill = StringArgumentType.getString(ctx, "skill");
        IPlayerStats cap = stats(player);
        if (cap == null) return 0;
        if (!Skills.isValid(skill)) {
            ctx.getSource().sendFailure(Component.literal("Unbekannter Skill: " + skill));
            return 0;
        }
        if (!cap.trySpendSkillPoint(skill)) {
            ctx.getSource().sendFailure(Component.literal("Keine Skillpunkte übrig."));
            return 0;
        }
        EventHandlers.applyAttributeModifiers(player);
        EventHandlers.syncTo(player);
        int newLevel = cap.getSkillLevel(skill);
        ctx.getSource().sendSuccess(() -> Component.literal(skill + " ist jetzt auf " + newLevel + ".")
                .withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    private static int reset(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        IPlayerStats cap = stats(player);
        if (cap == null) return 0;
        int refunded = cap.resetSkills();
        EventHandlers.applyAttributeModifiers(player);
        EventHandlers.syncTo(player);
        ctx.getSource().sendSuccess(() -> Component.literal("Skills zurückgesetzt, " + refunded + " Punkte erstattet."), false);
        return 1;
    }

    private static int addXp(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        EventHandlers.awardXp(player, IntegerArgumentType.getInteger(ctx, "amount"));
        return 1;
    }

    private static IPlayerStats stats(ServerPlayer player) {
        return player.getCapability(PlayerStatsProvider.PLAYER_STATS).resolve().orElse(null);
    }
}
