package net.minecraft.server.commands;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.arguments.StringArgument;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.*;
import net.minecraft.advancements.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementData;
import static net.minecraft.commands.Commands.*;

public class AdvancementCommands {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = literal("advancement").requires(hasPermission(LEVEL_GAMEMASTERS));
        for (String action : List.of("grant", "revoke")) {
            boolean grant = action.equals("grant");
            var targets = argument("targets", EntityArgument.players());
            for (String mode : List.of("only", "from", "until", "through")) {
                var id = argument("advancement", IdentifierArgument.id()).executes(ctx -> change(ctx, grant, mode, null));
                if (mode.equals("only")) id.then(argument("criterion", StringArgument.greedyString())
                        .executes(ctx -> change(ctx, grant, mode, StringArgument.getString(ctx, "criterion"))));
                targets.then(literal(mode).then(id));
            }
            targets.then(literal("everything").executes(ctx -> change(ctx, grant, "everything", null)));
            root.then(literal(action).then(targets));
        }
        dispatcher.register(root);
    }

    private static Collection<AdvancementHolder> select(CommandContext<CommandSourceStack> ctx, String mode) {
        var manager = AdvancementData.current().manager();
        if (mode.equals("everything")) return manager.getAllAdvancements();
        var target = manager.get(IdentifierArgument.getId(ctx, "advancement"));
        if (target == null) return List.of();
        var node = manager.tree().get(target);
        if (node == null || mode.equals("only")) return List.of(target);
        var result = new ArrayList<AdvancementHolder>();
        if (!mode.equals("from")) {
            for (var ancestor = node.parent(); ancestor != null; ancestor = ancestor.parent())
                result.add(ancestor.holder());
        }
        result.add(target);
        if (!mode.equals("until")) addChildren(node, result);
        return result;
    }

    private static void addChildren(AdvancementNode node, List<AdvancementHolder> result) {
        for (var child : node.children()) {
            result.add(child.holder());
            addChildren(child, result);
        }
    }

    private static int change(CommandContext<CommandSourceStack> ctx, boolean grant, String mode, String criterion)
            throws CommandSyntaxException {
        var holders = select(ctx, mode);
        int changed = 0;
        for (var target : EntityArgument.getPlayers(ctx, "targets")) {
            var player = target.getAdvancements();
            for (var holder : holders) {
                if (criterion == null && player.getOrStartProgress(holder).isDone() && grant) continue;
                boolean any = false;
                for (var name : criterion == null ? holder.value().criteria().keySet() : List.of(criterion))
                    any |= grant ? player.award(holder, name) : player.revoke(holder, name);
                if (any) changed++;
            }
        }
        return changed;
    }
}
