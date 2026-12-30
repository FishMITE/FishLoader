package net.minecraft.server.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.Collection;
import net.minecraft.ChatMessageComponent;
import net.minecraft.Enchantment;
import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.minecraft.ItemStack;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;

public final class EnchantCommand {
    public static final ResourceKey<Registry<Enchantment>> ENCHANTMENT_REGISTRY =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("enchantment"));
    private static final Dynamic2CommandExceptionType ERROR_LEVEL_TOO_HIGH =
            new Dynamic2CommandExceptionType((level, max) -> TranslatableMessage.of(
                    "commands.enchant.failed.level",
                    level + " is higher than the maximum level of " + max + " supported by that enchantment",
                    level,
                    max
            ));
    private static final DynamicCommandExceptionType ERROR_UNKNOWN =
            new DynamicCommandExceptionType(id -> TranslatableMessage.of(
                    "commands.enchant.failed.unknown",
                    "Unknown enchantment " + id,
                    id
            ));
    private static final SimpleCommandExceptionType ERROR_NOTHING_HAPPENED =
            new SimpleCommandExceptionType(TranslatableMessage.of(
                    "commands.enchant.failed",
                    "Nothing changed. The target is either not holding an item or the enchantment cannot be applied"
            ));

    private EnchantCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("enchant")
                .requires(Commands.hasPermission(Commands.LEVEL_DEV))
                .then(Commands.argument("targets", EntityArgument.entities())
                        .then(Commands.argument("enchantment", IdentifierArgument.id())
                                .suggests(SuggestionProviders.serverOnly((server, ctx, builder) -> {
                                    var prefix = builder.getRemaining();
                                    for (var id : BuiltInRegistries.ENCHANTMENT.keySet())
                                        if (id.toString().startsWith(prefix) || id.getPath().startsWith(prefix)) builder.suggest(id.toString());
                                    EnchantmentHelper.registries().lookupRegistry(Registries.ENCHANTMENT_DEFINITION).ifPresent(r -> {
                                        for (var id : r.keySet())
                                            if (id.toString().startsWith(prefix) || id.getPath().startsWith(prefix)) builder.suggest(id.toString());
                                    });
                                    return builder.buildFuture();
                                }))
                                .executes(ctx -> enchant(
                                        ctx.getSource(),
                                        EntityArgument.getEntities(ctx, "targets"),
                                        IdentifierArgument.getId(ctx, "enchantment"),
                                        1
                                ))
                                .then(Commands.argument("level", IntegerArgument.integer(1))
                                        .executes(ctx -> enchant(
                                                ctx.getSource(),
                                                EntityArgument.getEntities(ctx, "targets"),
                                                IdentifierArgument.getId(ctx, "enchantment"),
                                                IntegerArgument.getInteger(ctx, "level")
                                        ))))));
    }

    private static int enchant(
            CommandSourceStack source,
            Collection<? extends Entity> targets,
            Identifier id,
            int level
    ) throws CommandSyntaxException {
        var lookup = EnchantmentHelper.registries();
        var enchantment = BuiltInRegistries.ENCHANTMENT.getValue(id);
        var def = lookup.lookupRegistry(Registries.ENCHANTMENT_DEFINITION).map(r -> r.getValue(id)).orElse(null);
        if (enchantment == null && def == null) throw ERROR_UNKNOWN.create(id);
        int maxLevel = def != null ? def.maxLevel() : Math.max(1, enchantment.getNumLevels());
        if (level > maxLevel) {
            throw ERROR_LEVEL_TOO_HIGH.create(level, maxLevel);
        }
        int applied = 0;
        for (Entity entity : targets) {
            if (entity instanceof EntityLivingBase living) {
                ItemStack held = living.getHeldItemStack();
                if (held != null) {
                    if (def != null) {
                        if (!EnchantmentHelper.apply(lookup, held, id, level)) continue;
                    } else {
                        var definitions = lookup.lookupRegistry(Registries.ENCHANTMENT_DEFINITION).orElse(null);
                        if (definitions != null && EnchantmentHelper.getDataEnchantments(held,
                                held.getItem() == net.minecraft.Item.enchantedBook).levels().keySet().stream()
                                .filter(definitions::containsKey)
                                .anyMatch(other -> !EnchantmentHelper.compatible(lookup, id, other))) continue;
                        if (held.getItem() == net.minecraft.Item.enchantedBook)
                            net.minecraft.Item.enchantedBook.addEnchantment(held, new net.minecraft.EnchantmentData(enchantment, level));
                        else held.addEnchantment(enchantment, level);
                    }
                    applied++;
                }
            }
        }
        if (applied == 0) {
            throw ERROR_NOTHING_HAPPENED.create();
        }
        source.sendSuccess(() -> ChatMessageComponent.createFromTranslationKey("commands.enchant.success"), true);
        return applied;
    }
}
