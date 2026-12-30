package net.minecraft.commands.arguments.selector;

import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import javax.annotation.Nullable;
import net.minecraft.commands.arguments.RangeArgument;
import net.minecraft.commands.suggestions.SuggestionContext;

public final class EntitySelectorParser {
    public static final SimpleCommandExceptionType ERROR_INVALID_NAME_OR_UUID =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.entity.invalid", "Invalid name or UUID"));
    public static final DynamicCommandExceptionType ERROR_UNKNOWN_SELECTOR_TYPE =
            new DynamicCommandExceptionType(type -> TranslatableMessage.of(
                    "argument.entity.selector.unknown",
                    "Unknown selector type '" + type + "'",
                    type
            ));
    public static final SimpleCommandExceptionType ERROR_SELECTORS_NOT_ALLOWED =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.entity.selector.not_allowed", "Selector not allowed"));
    public static final SimpleCommandExceptionType ERROR_MISSING_SELECTOR_TYPE =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.entity.selector.missing", "Missing selector type"));
    public static final SimpleCommandExceptionType ERROR_EXPECTED_END_OF_OPTIONS =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.entity.options.unterminated", "Expected end of options"));
    public static final DynamicCommandExceptionType ERROR_UNKNOWN_OPTION =
            new DynamicCommandExceptionType(opt -> TranslatableMessage.of("argument.entity.options.unknown", "Unknown option '" + opt + "'", opt));
    public static final SimpleCommandExceptionType ERROR_LIMIT_TOO_SMALL =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.entity.options.limit.toosmall", "Limit must be at least 1"));

    private static final List<String> SELECTOR_OPTIONS = List.of("type=", "limit=", "distance=", "name=", "sort=", "x=", "y=", "z=");

    private final StringReader reader;
    private final boolean allowSelectors;
    private int maxResults = 1;
    private boolean includesEntities;
    private boolean worldLimited;
    private boolean currentEntity;
    @Nullable private String playerName;
    @Nullable private String entityType;
    private boolean invertEntityType;
    @Nullable private String nameFilter;
    private boolean invertNameFilter;
    private RangeArgument.DoubleRange distance = RangeArgument.DoubleRange.ANY;
    @Nullable private Double x;
    @Nullable private Double y;
    @Nullable private Double z;
    private EntitySelector.SortOrder sortOrder = EntitySelector.SortOrder.ARBITRARY;
    private BiFunction<SuggestionsBuilder, SuggestionContext, CompletableFuture<Suggestions>> suggestions =
            (builder, ctx) -> Suggestions.empty();

    public EntitySelectorParser(StringReader reader, boolean allowSelectors) {
        this.reader = reader;
        this.allowSelectors = allowSelectors;
    }

    public EntitySelector parse() throws CommandSyntaxException {
        this.suggestions = this::suggestNameOrSelector;
        if (this.reader.canRead() && this.reader.peek() == '@') {
            if (!this.allowSelectors) {
                throw ERROR_SELECTORS_NOT_ALLOWED.createWithContext(this.reader);
            }
            this.parseSelector();
        } else {
            this.parseName();
        }
        return new EntitySelector(
                this.maxResults,
                this.includesEntities,
                this.worldLimited,
                this.currentEntity,
                this.playerName,
                this.entityType,
                this.invertEntityType,
                this.nameFilter,
                this.invertNameFilter,
                this.distance,
                this.x,
                this.y,
                this.z,
                this.sortOrder
        );
    }

    private void parseSelector() throws CommandSyntaxException {
        this.suggestions = this::suggestSelector;
        this.reader.skip();
        if (!this.reader.canRead()) {
            throw ERROR_MISSING_SELECTOR_TYPE.createWithContext(this.reader);
        }
        int start = this.reader.getCursor();
        char type = this.reader.read();
        switch (type) {
            case 'p' -> {
                this.maxResults = 1;
                this.includesEntities = false;
                this.sortOrder = EntitySelector.SortOrder.NEAREST;
            }
            case 'a' -> {
                this.maxResults = Integer.MAX_VALUE;
                this.includesEntities = false;
                this.sortOrder = EntitySelector.SortOrder.ARBITRARY;
            }
            case 'r' -> {
                this.maxResults = 1;
                this.includesEntities = false;
                this.sortOrder = EntitySelector.SortOrder.RANDOM;
            }
            case 'e' -> {
                this.maxResults = Integer.MAX_VALUE;
                this.includesEntities = true;
                this.sortOrder = EntitySelector.SortOrder.ARBITRARY;
            }
            case 's' -> {
                this.maxResults = 1;
                this.includesEntities = true;
                this.currentEntity = true;
            }
            default -> {
                this.reader.setCursor(start);
                throw ERROR_UNKNOWN_SELECTOR_TYPE.createWithContext(this.reader, "@" + type);
            }
        }
        this.suggestions = this::suggestOpenOptions;
        if (this.reader.canRead() && this.reader.peek() == '[') {
            this.reader.skip();
            this.parseOptions();
        }
    }

    private void parseOptions() throws CommandSyntaxException {
        this.suggestions = this::suggestOptionsKey;
        this.reader.skipWhitespace();
        while (this.reader.canRead() && this.reader.peek() != ']') {
            this.reader.skipWhitespace();
            int keyStart = this.reader.getCursor();
            String key = this.reader.readString();
            this.reader.skipWhitespace();
            if (!this.reader.canRead() || this.reader.peek() != '=') {
                this.reader.setCursor(keyStart);
                throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.readerExpectedSymbol().createWithContext(this.reader, "=");
            }
            this.reader.skip();
            this.reader.skipWhitespace();
            applyOption(key, keyStart);
            this.reader.skipWhitespace();
            if (this.reader.canRead()) {
                if (this.reader.peek() == ',') {
                    this.reader.skip();
                    this.suggestions = this::suggestOptionsKey;
                    continue;
                }
                if (this.reader.peek() != ']') {
                    throw ERROR_EXPECTED_END_OF_OPTIONS.createWithContext(this.reader);
                }
                break;
            }
        }
        if (this.reader.canRead() && this.reader.peek() == ']') {
            this.reader.skip();
            this.suggestions = (builder, ctx) -> Suggestions.empty();
        } else {
            throw ERROR_EXPECTED_END_OF_OPTIONS.createWithContext(this.reader);
        }
    }

    private void applyOption(String key, int keyStart) throws CommandSyntaxException {
        switch (key) {
            case "limit" -> {
                int limit = this.reader.readInt();
                if (limit < 1) {
                    throw ERROR_LIMIT_TOO_SMALL.createWithContext(this.reader);
                }
                this.maxResults = limit;
            }
            case "distance" -> {
                this.distance = RangeArgument.DoubleRange.parse(this.reader);
                this.worldLimited = true;
            }
            case "x" -> {
                this.x = this.reader.readDouble();
                this.worldLimited = true;
            }
            case "y" -> {
                this.y = this.reader.readDouble();
                this.worldLimited = true;
            }
            case "z" -> {
                this.z = this.reader.readDouble();
                this.worldLimited = true;
            }
            case "name" -> {
                boolean invert = readInvert();
                this.nameFilter = this.reader.readString();
                this.invertNameFilter = invert;
            }
            case "type" -> {
                boolean invert = readInvert();
                this.entityType = readIdentifierToken();
                this.invertEntityType = invert;
                this.includesEntities = true;
            }
            case "sort" -> {
                String value = this.reader.readUnquotedString();
                this.sortOrder = switch (value) {
                    case "nearest" -> EntitySelector.SortOrder.NEAREST;
                    case "furthest" -> EntitySelector.SortOrder.FURTHEST;
                    case "random" -> EntitySelector.SortOrder.RANDOM;
                    case "arbitrary" -> EntitySelector.SortOrder.ARBITRARY;
                    default -> throw ERROR_UNKNOWN_OPTION.createWithContext(this.reader, "sort=" + value);
                };
            }
            default -> {
                this.reader.setCursor(keyStart);
                throw ERROR_UNKNOWN_OPTION.createWithContext(this.reader, key);
            }
        }
    }

    private boolean readInvert() {
        if (this.reader.canRead() && this.reader.peek() == '!') {
            this.reader.skip();
            this.reader.skipWhitespace();
            return true;
        }
        return false;
    }

    private String readIdentifierToken() {
        int start = this.reader.getCursor();
        while (this.reader.canRead()) {
            char c = this.reader.peek();
            if (c == ',' || c == ']' || Character.isWhitespace(c)) {
                break;
            }
            this.reader.skip();
        }
        return this.reader.getString().substring(start, this.reader.getCursor());
    }

    private void parseName() throws CommandSyntaxException {
        int start = this.reader.getCursor();
        String name = this.reader.readString();
        if (name.isEmpty()) {
            this.reader.setCursor(start);
            throw ERROR_INVALID_NAME_OR_UUID.createWithContext(this.reader);
        }
        this.playerName = name;
        this.includesEntities = false;
        this.maxResults = 1;
    }

    public CompletableFuture<Suggestions> fillSuggestions(SuggestionsBuilder builder, SuggestionContext context) {
        return this.suggestions.apply(builder.createOffset(this.reader.getCursor()), context);
    }

    private CompletableFuture<Suggestions> suggestNameOrSelector(SuggestionsBuilder builder, SuggestionContext context) {
        if (this.allowSelectors) {
            fillSelectorSuggestions(builder);
        }
        return SuggestionContext.suggest(context.onlinePlayerNames(), builder);
    }

    private CompletableFuture<Suggestions> suggestSelector(SuggestionsBuilder builder, SuggestionContext context) {
        SuggestionsBuilder atBuilder = builder.createOffset(builder.getStart() - 1);
        fillSelectorSuggestions(atBuilder);
        return atBuilder.buildFuture();
    }

    private CompletableFuture<Suggestions> suggestOpenOptions(SuggestionsBuilder builder, SuggestionContext context) {
        builder.suggest("[");
        return builder.buildFuture();
    }

    private CompletableFuture<Suggestions> suggestOptionsKey(SuggestionsBuilder builder, SuggestionContext context) {
        return SuggestionContext.suggest(SELECTOR_OPTIONS, builder);
    }

    private static void fillSelectorSuggestions(SuggestionsBuilder builder) {
        builder.suggest("@p", TranslatableMessage.of("argument.entity.selector.nearestPlayer", "Nearest player"));
        builder.suggest("@a", TranslatableMessage.of("argument.entity.selector.allPlayers", "All players"));
        builder.suggest("@r", TranslatableMessage.of("argument.entity.selector.randomPlayer", "Random player"));
        builder.suggest("@s", TranslatableMessage.of("argument.entity.selector.self", "Current entity"));
        builder.suggest("@e", TranslatableMessage.of("argument.entity.selector.allEntities", "All entities"));
    }
}
