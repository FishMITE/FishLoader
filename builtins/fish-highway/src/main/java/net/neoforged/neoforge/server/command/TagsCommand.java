/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.server.command;

import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.PrimitiveArguments;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
import net.minecraft.EnumChatFormatting;
import net.minecraft.ChatMessageComponent;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import com.mojang.brigadier.LiteralMessage;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.Holder;
import net.minecraft.core.Holder.Reference;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

/**
 * The {@code /neoforge tags} command for listing a registry's tags, getting the elements of tags, and querying the tags of a
 * registry object.
 *
 * <p>Each command is paginated, showing {@value PAGE_SIZE} entries at a time. When there are more than 0 entries,
 * the text indicating the amount of entries is highlighted and can be clicked to copy the list of all entries (across
 * all pages) to the clipboard. (This is reflected by the use of green text in brackets, mimicking the clickable
 * coordinates in the {@code /locate} command's message)</p>
 *
 * <p>The command has three subcommands:</p>
 * <ul>
 * <li>{@code /neoforge tags &lt;registry> list [page]} - Lists all available tags in the given registry.</li>
 * <li>{@code /neoforge tags &lt;registry> get &lt;tag> [page]} - Gets all elements of the given tag in the given registry.</li>
 * <li>{@code /neoforge tags &lt;registry> query &lt;element> [page]} - Queries for all tags in the given registry which
 * contain the given registry object.</li>
 * </ul>
 */
public class TagsCommand {
    // The limit of how long the clipboard text can be; no more elements are added to the text if they would push it over this limit
    // This is roughly below 32767, the default limit for UTF-8 strings in FriendlyByteBuf. When adjusting this, make sure to leave
    // ample room for the explanatory text (see #createMessage() below).
    private static final long PAGE_SIZE = 8;

    private static final DynamicCommandExceptionType UNKNOWN_REGISTRY = new DynamicCommandExceptionType(key -> new LiteralMessage(translate("commands.neoforge.tags.error.unknown_registry", key.toString())));
    private static final Dynamic2CommandExceptionType UNKNOWN_TAG = new Dynamic2CommandExceptionType((tag, registry) -> new LiteralMessage(translate("commands.neoforge.tags.error.unknown_tag", tag.toString(), registry.toString())));
    private static final Dynamic2CommandExceptionType UNKNOWN_ELEMENT = new Dynamic2CommandExceptionType((tag, registry) -> new LiteralMessage(translate("commands.neoforge.tags.error.unknown_element", tag.toString(), registry.toString())));

    private static SuggestionProvider<CommandSourceStack> getSuggestion(String argument) {
        ServerOnlyCustomSuggestion provider = (context, builder) -> {
            var lookup = HighwayResourceReload.currentRegistries();
            Stream<Identifier> names;
            if (argument.equals("registry")) {
                names = lookup.listRegistries().map(r -> r.key().identifier());
            } else {
                var registry = lookup.lookupRegistry(ResourceKey.createRegistryKey(IdentifierArgument.getId(context, "registry")));
                if (registry.isEmpty()) return builder.buildFuture();
                names = argument.equals("tag") ? registry.get().listTagIds().map(TagKey::location) : registry.get().keySet().stream();
            }
            names.filter(id -> SuggestionContext.matchesIdentifier(builder.getRemainingLowerCase(), id))
                    .forEach(id -> builder.suggest(id.toString()));
            return builder.buildFuture();
        };
        return provider.toBrigadier();
    }

    public static ArgumentBuilder<CommandSourceStack, ?> register() {
        /*
         * /neoforge tags <registry> list [page]
         * /neoforge tags <registry> get <tag> [page]
         * /neoforge tags <registry> query <element> [page]
         */
        return Commands.literal("tags")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.argument("registry", IdentifierArgument.id())
                        .suggests(getSuggestion("registry"))
                        .then(Commands.literal("list")
                                .executes(ctx -> listTags(ctx, 1))
                                .then(Commands.argument("page", PrimitiveArguments.integer(1))
                                        .executes(ctx -> listTags(ctx, PrimitiveArguments.getInteger(ctx, "page")))))
                        .then(Commands.literal("get")
                                .then(Commands.argument("tag", IdentifierArgument.id())
                                        .suggests(getSuggestion("tag"))
                                        .executes(ctx -> listTagElements(ctx, 1))
                                        .then(Commands.argument("page", PrimitiveArguments.integer(1))
                                                .executes(ctx -> listTagElements(ctx, PrimitiveArguments.getInteger(ctx, "page"))))))
                        .then(Commands.literal("query")
                                .then(Commands.argument("element", IdentifierArgument.id())
                                        .suggests(getSuggestion("element"))
                                        .executes(ctx -> queryElementTags(ctx, 1))
                                        .then(Commands.argument("page", PrimitiveArguments.integer(1))
                                                .executes(ctx -> queryElementTags(ctx, PrimitiveArguments.getInteger(ctx, "page")))))));
    }

    private static int listTags(final CommandContext<CommandSourceStack> ctx, final int page) throws CommandSyntaxException {
        final Identifier registryId = IdentifierArgument.getId(ctx, "registry");
        final Registry<?> registry = HighwayResourceReload.currentRegistries().lookupRegistry(ResourceKey.createRegistryKey(registryId))
                .orElseThrow(() -> UNKNOWN_REGISTRY.create(registryId));

        final long tagCount = registry.getTags().count();

        ctx.getSource().sendSuccess(() -> createMessage(
                translate("commands.neoforge.tags.registry_key", color(registryId.toString(), EnumChatFormatting.GOLD)),
                "commands.neoforge.tags.tag_count",
                tagCount,
                page,
                EnumChatFormatting.DARK_GREEN,
                () -> registry.getTags()
                        .map(s -> s.unwrap().map(k -> k.location().toString(), Object::toString))),
                false);

        return (int) tagCount;
    }

    private static <T> int listTagElements(final CommandContext<CommandSourceStack> ctx, final int page) throws CommandSyntaxException {
        final Identifier registryId = IdentifierArgument.getId(ctx, "registry");
        ResourceKey<Registry<T>> registryKey = ResourceKey.createRegistryKey(registryId);
        final Registry<T> registry = HighwayResourceReload.currentRegistries().lookupRegistry(registryKey)
                .orElseThrow(() -> UNKNOWN_REGISTRY.create(registryId));

        final Identifier tagLocation = IdentifierArgument.getId(ctx, "tag");
        final TagKey<T> tagKey = TagKey.create(registryKey, tagLocation);

        Optional<HolderSet.Named<T>> optional = registry.get(tagKey);
        final HolderSet.Named<?> tag = optional.orElseThrow(() -> UNKNOWN_TAG.create(tagLocation, registryId));

        ctx.getSource().sendSuccess(() -> createMessage(
                translate("commands.neoforge.tags.tag_key",
                        color(tagKey.registry().identifier().toString(), EnumChatFormatting.GOLD),
                        color(tagKey.location().toString(), EnumChatFormatting.DARK_GREEN)),
                "commands.neoforge.tags.element_count",
                tag.size(),
                page,
                EnumChatFormatting.YELLOW,
                () -> tag.stream().map(s -> s.unwrap().map(k -> k.identifier().toString(), Object::toString))), false);

        return tag.size();
    }

    private static <T> int queryElementTags(final CommandContext<CommandSourceStack> ctx, final int page) throws CommandSyntaxException {
        final Identifier registryId = IdentifierArgument.getId(ctx, "registry");
        ResourceKey<Registry<T>> registryKey = ResourceKey.createRegistryKey(registryId);
        final Registry<T> registry = HighwayResourceReload.currentRegistries().lookupRegistry(registryKey)
                .orElseThrow(() -> UNKNOWN_REGISTRY.create(registryId));

        final Identifier elementLocation = IdentifierArgument.getId(ctx, "element");
        final ResourceKey<T> elementKey = ResourceKey.create(registryKey, elementLocation);

        final Optional<Reference<T>> elementHolderOpt = registry.get(elementKey);
        final Holder<?> elementHolder = elementHolderOpt.orElseThrow(() -> UNKNOWN_ELEMENT.create(elementLocation, registryId));

        final long containingTagsCount = elementHolder.tags().count();

        ctx.getSource().sendSuccess(() -> createMessage(
                translate("commands.neoforge.tags.element",
                        color(registryId.toString(), EnumChatFormatting.GOLD),
                        color(elementLocation.toString(), EnumChatFormatting.YELLOW)),
                "commands.neoforge.tags.containing_tag_count",
                containingTagsCount,
                page,
                EnumChatFormatting.DARK_GREEN,
                () -> elementHolder.tags().map(k -> k.location().toString())), false);

        return (int) containingTagsCount;
    }

    private static String color(String value, EnumChatFormatting color) {
        return color + value + EnumChatFormatting.RESET;
    }

    private static ChatMessageComponent createMessage(String header, String containsText, long count, long currentPage,
                                                       EnumChatFormatting elementColor, Supplier<Stream<String>> names) {
        long totalPages = (count - 1) / PAGE_SIZE + 1;
        long page = Math.clamp(currentPage, 1, totalPages);
        var contains = translate(containsText, count);
        if (count > 0) contains = translate("commands.neoforge.tags.page_info",
                color("[" + contains + "]", EnumChatFormatting.GREEN), page, totalPages);
        var message = new StringBuilder(header).append('\n').append(contains);
        names.get().sorted().skip(PAGE_SIZE * (page - 1)).limit(PAGE_SIZE)
                .forEach(name -> message.append("\n - ").append(color(name, elementColor)));
        return ChatMessageComponent.createFromText(message.toString());
    }

    private static String translate(String key, Object... args) {
        String value = net.minecraft.Translator.get(key);
        if (value == null || value.equals(key)) value = switch (key) {
            case "commands.neoforge.tags.error.unknown_registry" -> "Unknown registry '%s'";
            case "commands.neoforge.tags.error.unknown_tag" -> "Unknown tag '%s' in registry '%s'";
            case "commands.neoforge.tags.error.unknown_element" -> "Unknown element '%s' in registry '%s'";
            case "commands.neoforge.tags.registry_key" -> "%s";
            case "commands.neoforge.tags.tag_count" -> "Tags: %s";
            case "commands.neoforge.tags.element_count" -> "Elements: %s";
            case "commands.neoforge.tags.tag_key" -> "%s / %s";
            case "commands.neoforge.tags.containing_tag_count" -> "Containing tags: %s";
            case "commands.neoforge.tags.element" -> "%s : %s";
            case "commands.neoforge.tags.page_info" -> "%s <page %s / %s>";
            default -> key;
        };
        return value.formatted(args);
    }
}
