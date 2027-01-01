package za.co.neroland.neroeconomy.command;

import java.util.List;
import java.util.UUID;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
//? if >=26.4 {
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
//?}

import za.co.neroland.nerolandcore.command.CommandArguments;
import za.co.neroland.neroeconomy.company.Company;
import za.co.neroland.neroeconomy.company.CompanyResult;
import za.co.neroland.neroeconomy.company.CompanySection;
import za.co.neroland.neroeconomy.company.CompanyWork;
import za.co.neroland.neroeconomy.economy.EconomyStore;

/**
 * {@code /neroeconomy company list|rename|close}, for operators: a company with an unfit name can be renamed
 * or closed. Companies are named by id. What a command answers on the console ends up in the server's log, so
 * only a player who runs it is shown names, and nothing is broadcast to other operators.
 */
final class CompanyCommands {
    private static final int LISTED = 20;
    private static final SuggestionProvider<CommandSourceStack> IDS = (context, builder) -> {
        companies(context).all().forEach(one -> builder.suggest(one.id().toString()));
        return builder.buildFuture();
    };

    private CompanyCommands() { }

    static LiteralArgumentBuilder<CommandSourceStack> tree() {
        //? if >=26.4 {
        return Commands.literal("company").requires(Commands.hasPermission(new PermissionCheck.Require(
                        Permissions.COMMANDS_ADMIN)))
        //?} else {
        /*return Commands.literal("company").requires(Commands.hasPermission(Commands.LEVEL_ADMINS))
        *///?}
                .then(Commands.literal("list").executes(CompanyCommands::list))
                .then(Commands.literal("rename").then(Commands.argument("id", CommandArguments.word())
                        .suggests(CommandArguments.suggest(IDS))
                        .then(Commands.argument("name", CommandArguments.greedyString())
                                .executes(CompanyCommands::rename))))
                .then(Commands.literal("close").then(Commands.argument("id", CommandArguments.word())
                        .suggests(CommandArguments.suggest(IDS)).executes(CompanyCommands::close)));
    }

    private static CompanySection companies(CommandContext<CommandSourceStack> context) {
        return EconomyStore.get(context.getSource().getServer()).companies();
    }

    private static int list(CommandContext<CommandSourceStack> context) {
        List<Company> all = companies(context).all();
        boolean named = context.getSource().getPlayer() != null;
        context.getSource().sendSuccess(() -> Component.translatable("command.neroeconomy.company.list", all.size()), false);
        for (Company one : all.subList(0, Math.min(LISTED, all.size()))) {
            Component row = named
                    ? Component.translatable("command.neroeconomy.company.row", one.id().toString(),
                            Component.literal(one.name()), one.staff().size())
                    : Component.translatable("command.neroeconomy.company.row_id", one.id().toString(), one.staff().size());
            context.getSource().sendSuccess(() -> row, false);
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int rename(CommandContext<CommandSourceStack> context) {
        return answer(context, companies(context).rename(id(context), null, true,
                StringArgumentType.getString(context, "name"), CompanyWork.rules()), "command.neroeconomy.company.renamed");
    }

    private static int close(CommandContext<CommandSourceStack> context) {
        EconomyStore store = EconomyStore.get(context.getSource().getServer());
        return answer(context, store.companies().close(id(context), null, true, CompanyWork.windUp(store)),
                "command.neroeconomy.company.closed");
    }

    private static UUID id(CommandContext<CommandSourceStack> context) {
        try {
            return UUID.fromString(StringArgumentType.getString(context, "id"));
        } catch (IllegalArgumentException invalid) {
            return new UUID(0L, 0L);
        }
    }

    private static int answer(CommandContext<CommandSourceStack> context, CompanyResult result, String key) {
        if (!result.ok()) {
            context.getSource().sendFailure(Component.translatable(result.key()));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.translatable(key), false);
        return Command.SINGLE_SUCCESS;
    }
}
