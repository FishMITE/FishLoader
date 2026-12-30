package net.minecraft.client.gui.components;

import com.google.common.base.Strings;
import com.mojang.brigadier.Message;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.context.CommandContextBuilder;
import com.mojang.brigadier.context.ParsedArgument;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import net.minecraft.EnumChatFormatting;
import net.minecraft.FontRenderer;
import net.minecraft.Gui;
import net.minecraft.GuiScreen;
import net.minecraft.GuiTextField;
import net.minecraft.Minecraft;
import net.minecraft.NetClientHandler;
import net.minecraft.client.multiplayer.ClientSuggestionContext;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.commands.suggestions.SuggestionContext;
import org.lwjgl.input.Keyboard;
import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import org.moddedmite.fishloader.builtin.highway.game.commands.client.TextFieldHooks;
import org.moddedmite.fishloader.builtin.highway.game.commands.network.ClientCommandState;

/**
 * Modern Brigadier command suggestions, syntax highlighting, smart usage bar, and dropdown popup for MITE GuiChat.
 */
public class CommandSuggestions {
    private static final Pattern WHITESPACE_PATTERN = Pattern.compile("(\\s+)");
    private static final String UNPARSED_PREFIX = EnumChatFormatting.RED.toString();
    private static final String LITERAL_PREFIX = EnumChatFormatting.GRAY.toString();
    private static final String USAGE_PREFIX = EnumChatFormatting.GRAY.toString();
    private static final List<String> ARGUMENT_PREFIXES = List.of(
            EnumChatFormatting.AQUA.toString(),
            EnumChatFormatting.YELLOW.toString(),
            EnumChatFormatting.GREEN.toString(),
            EnumChatFormatting.LIGHT_PURPLE.toString(),
            EnumChatFormatting.GOLD.toString()
    );
    public static final int LINE_HEIGHT = 12;
    public static final int USAGE_OFFSET_FROM_BOTTOM = 27;

    private final Minecraft minecraft;
    private final GuiScreen screen;
    private final GuiTextField input;
    private final FontRenderer font;
    private final boolean commandsOnly;
    private final boolean onlyShowIfCursorPastError;
    private final int lineStartOffset;
    private final int suggestionLineLimit;
    private final boolean anchorToBottom;
    private final int fillColor;
    private final List<String> commandUsage = new ArrayList<>();
    private int commandUsagePosition;
    private int commandUsageWidth;
    @Nullable private SuggestionBox.Result currentParse;
    @Nullable private CompletableFuture<Suggestions> pendingSuggestions;
    @Nullable private SuggestionsList suggestions;
    private boolean allowSuggestions;
    private boolean keepSuggestions;
    private boolean allowHiding = true;
    private String lastText = "";
    private int lastCursor = -1;

    public CommandSuggestions(
            Minecraft minecraft,
            GuiScreen screen,
            GuiTextField input,
            FontRenderer font,
            boolean commandsOnly,
            boolean onlyShowIfCursorPastError,
            int lineStartOffset,
            int suggestionLineLimit,
            boolean anchorToBottom,
            int fillColor
    ) {
        this.minecraft = minecraft;
        this.screen = screen;
        this.input = input;
        this.font = font;
        this.commandsOnly = commandsOnly;
        this.onlyShowIfCursorPastError = onlyShowIfCursorPastError;
        this.lineStartOffset = lineStartOffset;
        this.suggestionLineLimit = suggestionLineLimit;
        this.anchorToBottom = anchorToBottom;
        this.fillColor = fillColor;
        if (input instanceof TextFieldHooks hooks) {
            hooks.fish$setFormatter(this::formatChat);
        }
    }

    public void setAllowSuggestions(boolean allowSuggestions) {
        this.allowSuggestions = allowSuggestions;
        if (!allowSuggestions) {
            this.suggestions = null;
        }
    }

    public void setAllowHiding(boolean allowHiding) {
        this.allowHiding = allowHiding;
    }

    public boolean isVisible() {
        return this.suggestions != null;
    }

    public void hide() {
        this.suggestions = null;
    }

    public void checkInputChanged() {
        String text = this.input.getText();
        int cursor = this.input.getCursorPosition();
        if (!text.equals(this.lastText) || cursor != this.lastCursor) {
            boolean textChanged = !text.equals(this.lastText);
            this.lastText = text;
            this.lastCursor = cursor;
            if (textChanged && !this.keepSuggestions) {
                this.allowSuggestions = true;
            }
            this.updateCommandInfo();
        }
    }

    public boolean keyPressed(int keyCode) {
        boolean visible = this.suggestions != null;
        if (visible && this.suggestions.keyPressed(keyCode)) {
            return true;
        }
        if (keyCode == Keyboard.KEY_TAB && this.input.isFocused()) {
            this.showSuggestions();
            if (this.suggestions != null) {
                this.suggestions.useSuggestion();
            }
            return true;
        }
        return false;
    }

    public boolean mouseScrolled(int mouseX, int mouseY, int wheelDelta) {
        if (this.suggestions != null && wheelDelta != 0) {
            int step = wheelDelta > 0 ? 1 : -1;
            return this.suggestions.mouseScrolled(mouseX, mouseY, step);
        }
        return false;
    }

    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        return this.suggestions != null && this.suggestions.mouseClicked(mouseX, mouseY, button);
    }

    public void showSuggestions() {
        if (this.pendingSuggestions != null && this.pendingSuggestions.isDone()) {
            Suggestions result = this.pendingSuggestions.join();
            if (!result.isEmpty()) {
                int maxWidth = 0;
                for (Suggestion suggestion : result.getList()) {
                    maxWidth = Math.max(maxWidth, this.font.getStringWidth(suggestion.getText()));
                }
                int x = getScreenX(result.getRange().getStart(), maxWidth);
                int y = this.anchorToBottom ? this.screen.height - 12 : 72;
                this.suggestions = new SuggestionsList(x, y, maxWidth, sortSuggestions(result));
            }
        }
    }

    private int getScreenX(int startPos, int maxWidth) {
        int rawX = this.input instanceof TextFieldHooks hooks ? hooks.fish$getScreenX(startPos) : 4;
        int innerWidth = this.input instanceof TextFieldHooks hooks ? hooks.fish$getInnerWidth() : this.input.getWidth();
        int baseX = this.input instanceof TextFieldHooks hooks ? hooks.fish$getScreenX(0) : 4;
        int maxX = Math.max(baseX + innerWidth - maxWidth, 0);
        return Math.max(0, Math.min(rawX, maxX));
    }

    private List<Suggestion> sortSuggestions(Suggestions suggestions) {
        return sortSuggestionsForInput(this.input.getText(), this.input.getCursorPosition(), suggestions);
    }

    public static List<Suggestion> sortSuggestionsForInput(String input, int cursor, Suggestions suggestions) {
        int safeCursor = Math.max(0, Math.min(cursor, input.length()));
        String partial = input.substring(0, safeCursor);
        int lastWordIndex = getLastWordIndex(partial);
        String lastWord = partial.substring(lastWordIndex).toLowerCase(Locale.ROOT);
        List<Suggestion> exact = new ArrayList<>();
        List<Suggestion> partialMatches = new ArrayList<>();
        for (Suggestion suggestion : suggestions.getList()) {
            String lower = suggestion.getText().toLowerCase(Locale.ROOT);
            if (lower.startsWith(lastWord) || lower.startsWith("minecraft:" + lastWord)) {
                exact.add(suggestion);
            } else {
                partialMatches.add(suggestion);
            }
        }
        exact.addAll(partialMatches);
        return exact;
    }

    public void updateCommandInfo() {
        String command = this.input.getText();
        if (this.currentParse != null && !this.currentParse.parseResults().getReader().getString().equals(command)) {
            this.currentParse = null;
        }
        if (!this.keepSuggestions) {
            setInputSuggestion(null);
            this.suggestions = null;
        }
        this.commandUsage.clear();
        StringReader reader = new StringReader(command);
        boolean startsWithSlash = reader.canRead() && reader.peek() == '/';
        if (startsWithSlash) {
            reader.skip();
        }
        boolean isCommand = this.commandsOnly || startsWithSlash;
        int cursor = this.input.getCursorPosition();
        NetClientHandler connection = this.minecraft.thePlayer != null ? this.minecraft.thePlayer.sendQueue : null;
        if (connection == null) {
            this.pendingSuggestions = null;
            return;
        }
        SuggestionContext sugContext = new ClientSuggestionContext(connection, this.minecraft);
        if (isCommand) {
            SuggestionBox box = connection instanceof ClientCommandState.Holder holder
                    ? holder.fish$commandState().suggestionBox()
                    : SuggestionBox.EMPTY;
            if (this.currentParse == null) {
                this.currentParse = box.parse(reader, sugContext);
            }
            int parseStart = this.onlyShowIfCursorPastError ? reader.getCursor() : 1;
            if (cursor >= parseStart && (this.suggestions == null || !this.keepSuggestions)) {
                CompletableFuture<Suggestions> future = this.currentParse.computeSuggestions(cursor);
                this.pendingSuggestions = future;
                SuggestionBox.Result parseSnapshot = this.currentParse;
                future.thenAccept(result -> {
                    if (this.pendingSuggestions == future && future.isDone() && !future.isCancelled()) {
                        this.updateUsageInfo(box, sugContext, parseSnapshot.parseResults(), result);
                    }
                });
            }
        } else if (!command.isBlank()) {
            String partial = command.substring(0, Math.min(cursor, command.length()));
            int lastWord = getLastWordIndex(partial);
            Collection<String> names = sugContext.customTabSuggestions();
            this.pendingSuggestions = SuggestionContext.suggest(names, new SuggestionsBuilder(partial, lastWord));
        } else {
            this.pendingSuggestions = null;
        }
    }

    public static int getLastWordIndex(String text) {
        if (Strings.isNullOrEmpty(text)) {
            return 0;
        }
        int result = 0;
        Matcher matcher = WHITESPACE_PATTERN.matcher(text);
        while (matcher.find()) {
            result = matcher.end();
        }
        return result;
    }

    private static String getExceptionMessage(CommandSyntaxException e) {
        String msg = TranslatableMessage.formatClient(e.getRawMessage());
        String context = e.getContext();
        if (context == null) {
            return EnumChatFormatting.RED + msg;
        }
        String formatted = TranslatableMessage.of(
                "command.context.parse_error",
                msg + " at position " + e.getCursor() + ": " + context,
                msg,
                e.getCursor(),
                context
        ).translateClient();
        return EnumChatFormatting.RED + formatted;
    }

    private void updateUsageInfo(
            SuggestionBox box,
            SuggestionContext sugContext,
            ParseResults<? extends SuggestionContext> parse,
            Suggestions result
    ) {
        this.commandUsage.clear();
        boolean trailing = false;
        if (this.input.getCursorPosition() == this.input.getText().length()) {
            if (result.isEmpty() && !parse.getExceptions().isEmpty()) {
                int literals = 0;
                for (Map.Entry<? extends CommandNode<?>, CommandSyntaxException> entry : parse.getExceptions().entrySet()) {
                    CommandSyntaxException ex = entry.getValue();
                    if (ex.getType() == CommandSyntaxException.BUILT_IN_EXCEPTIONS.literalIncorrect()) {
                        literals++;
                    } else {
                        this.commandUsage.add(getExceptionMessage(ex));
                    }
                }
                if (literals > 0) {
                    this.commandUsage.add(getExceptionMessage(
                            CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownArgument().createWithContext(parse.getReader())
                    ));
                }
            } else if (parse.getReader().canRead()) {
                trailing = true;
            }
        }

        com.mojang.brigadier.context.SuggestionContext<? extends SuggestionContext> atCursor =
                parse.getContext().findSuggestionContext(this.input.getCursorPosition());
        if (this.commandUsage.isEmpty()) {
            List<String> usageEntries = fillNodeUsage(box, sugContext, atCursor);
            if (usageEntries.isEmpty() && trailing) {
                CommandSyntaxException ex = Commands.getParseException(parse);
                if (ex != null) {
                    this.commandUsage.add(getExceptionMessage(ex));
                }
            }
            this.commandUsage.addAll(usageEntries);
        }

        int longest = 0;
        for (String line : this.commandUsage) {
            longest = Math.max(longest, this.font.getStringWidth(line));
        }
        this.commandUsageWidth = longest;
        this.commandUsagePosition = this.commandUsage.isEmpty() ? 0 : getScreenX(atCursor.startPos, this.commandUsageWidth);

        this.suggestions = null;
        if (this.allowSuggestions) {
            this.showSuggestions();
        }
    }

    @SuppressWarnings("unchecked")
    private List<String> fillNodeUsage(
            SuggestionBox box,
            SuggestionContext sugContext,
            com.mojang.brigadier.context.SuggestionContext<? extends SuggestionContext> suggestionContext
    ) {
        Map<CommandNode<SuggestionContext>, String> usage =
                box.getSmartUsage((CommandNode<SuggestionContext>) suggestionContext.parent, sugContext);
        List<String> lines = new ArrayList<>();
        for (Map.Entry<CommandNode<SuggestionContext>, String> entry : usage.entrySet()) {
            if (!(entry.getKey() instanceof LiteralCommandNode)) {
                lines.add(USAGE_PREFIX + entry.getValue());
            }
        }
        return lines;
    }

    @Nullable
    private String formatChat(String text, int offset) {
        return this.currentParse != null ? formatText(this.currentParse.parseResults(), text, offset) : null;
    }

    public static String formatText(ParseResults<?> currentParse, String text, int offset) {
        StringBuilder out = new StringBuilder(text.length() + 16);
        int unformattedStart = 0;
        int nextColor = -1;
        CommandContextBuilder<?> context = currentParse.getContext().getLastChild();

        for (ParsedArgument<?, ?> argument : context.getArguments().values()) {
            if (++nextColor >= ARGUMENT_PREFIXES.size()) {
                nextColor = 0;
            }
            int start = Math.max(argument.getRange().getStart() - offset, 0);
            if (start >= text.length()) {
                break;
            }
            int end = Math.min(argument.getRange().getEnd() - offset, text.length());
            if (end > 0) {
                if (start > unformattedStart) {
                    out.append(LITERAL_PREFIX).append(text, unformattedStart, start);
                }
                if (end > start) {
                    out.append(ARGUMENT_PREFIXES.get(nextColor)).append(text, start, end);
                }
                unformattedStart = Math.max(unformattedStart, end);
            }
        }

        if (currentParse.getReader().canRead()) {
            int start = Math.max(currentParse.getReader().getCursor() - offset, 0);
            if (start < text.length()) {
                int end = Math.min(start + currentParse.getReader().getRemainingLength(), text.length());
                if (start > unformattedStart) {
                    out.append(LITERAL_PREFIX).append(text, unformattedStart, start);
                }
                if (end > start) {
                    out.append(UNPARSED_PREFIX).append(text, start, end);
                }
                unformattedStart = Math.max(unformattedStart, end);
            }
        }

        if (unformattedStart < text.length()) {
            out.append(LITERAL_PREFIX).append(text, unformattedStart, text.length());
        }
        return out.toString();
    }

    @Nullable
    public static String calculateSuggestionSuffix(String contents, String suggestion) {
        return suggestion.startsWith(contents) ? suggestion.substring(contents.length()) : null;
    }

    private void setInputSuggestion(@Nullable String suggestion) {
        if (this.input instanceof TextFieldHooks hooks) {
            hooks.fish$setSuggestion(suggestion);
        }
    }

    public void render(int mouseX, int mouseY) {
        this.checkInputChanged();
        if (this.suggestions != null) {
            this.suggestions.render(mouseX, mouseY);
        } else {
            this.renderUsage();
        }
    }

    public void renderUsage() {
        int y = 0;
        for (String line : this.commandUsage) {
            int lineY = this.anchorToBottom ? this.screen.height - USAGE_OFFSET_FROM_BOTTOM - LINE_HEIGHT * y : 72 + LINE_HEIGHT * y;
            Gui.drawRect(
                    this.commandUsagePosition - 1,
                    lineY,
                    this.commandUsagePosition + this.commandUsageWidth + 1,
                    lineY + LINE_HEIGHT,
                    this.fillColor
            );
            this.font.drawStringWithShadow(line, this.commandUsagePosition, lineY + 2, 0xFFFFFFFF);
            y++;
        }
    }

    public final class SuggestionsList {
        private final int x;
        private final int y;
        private final int width;
        private final int height;
        private final String originalContents;
        private final List<Suggestion> suggestionList;
        private int offset;
        private int current;
        private int lastMouseX = Integer.MIN_VALUE;
        private int lastMouseY = Integer.MIN_VALUE;
        private boolean tabCycles;

        private SuggestionsList(int x, int y, int width, List<Suggestion> suggestionList) {
            int visibleCount = Math.min(suggestionList.size(), CommandSuggestions.this.suggestionLineLimit);
            this.x = x - (CommandSuggestions.this.input.getEnableBackgroundDrawing() ? 0 : 1);
            this.height = visibleCount * LINE_HEIGHT;
            this.y = CommandSuggestions.this.anchorToBottom
                    ? y - 3 - this.height
                    : y - (CommandSuggestions.this.input.getEnableBackgroundDrawing() ? 1 : 0);
            this.width = width + 2;
            this.originalContents = CommandSuggestions.this.input.getText();
            this.suggestionList = suggestionList;
            this.select(0);
        }

        private boolean contains(int mx, int my) {
            return mx >= this.x && mx < this.x + this.width && my >= this.y && my < this.y + this.height;
        }

        public void render(int mouseX, int mouseY) {
            int limit = Math.min(this.suggestionList.size(), CommandSuggestions.this.suggestionLineLimit);
            boolean hasPrevious = this.offset > 0;
            boolean hasNext = this.suggestionList.size() > this.offset + limit;
            boolean limited = hasPrevious || hasNext;
            boolean mouseMoved = this.lastMouseX != mouseX || this.lastMouseY != mouseY;
            if (mouseMoved) {
                this.lastMouseX = mouseX;
                this.lastMouseY = mouseY;
            }

            if (limited) {
                Gui.drawRect(this.x, this.y - 1, this.x + this.width, this.y, CommandSuggestions.this.fillColor);
                Gui.drawRect(this.x, this.y + this.height, this.x + this.width, this.y + this.height + 1, CommandSuggestions.this.fillColor);
                if (hasPrevious) {
                    for (int dx = 0; dx < this.width; dx += 2) {
                        Gui.drawRect(this.x + dx, this.y - 1, this.x + dx + 1, this.y, 0xFFFFFFFF);
                    }
                }
                if (hasNext) {
                    for (int dx = 0; dx < this.width; dx += 2) {
                        Gui.drawRect(this.x + dx, this.y + this.height, this.x + dx + 1, this.y + this.height + 1, 0xFFFFFFFF);
                    }
                }
            }

            boolean hovered = false;
            for (int i = 0; i < limit; i++) {
                Suggestion suggestion = this.suggestionList.get(i + this.offset);
                int rowTop = this.y + LINE_HEIGHT * i;
                Gui.drawRect(this.x, rowTop, this.x + this.width, rowTop + LINE_HEIGHT, CommandSuggestions.this.fillColor);
                if (mouseX >= this.x && mouseX < this.x + this.width && mouseY >= rowTop && mouseY < rowTop + LINE_HEIGHT) {
                    if (mouseMoved) {
                        this.select(i + this.offset);
                    }
                    hovered = true;
                }
                int color = (i + this.offset == this.current) ? 0xFFFFFF00 : 0xFFAAAAAA;
                CommandSuggestions.this.font.drawStringWithShadow(suggestion.getText(), this.x + 1, rowTop + 2, color);
            }

            if (hovered) {
                Message tooltip = this.suggestionList.get(this.current).getTooltip();
                if (tooltip != null) {
                    String tip = TranslatableMessage.formatClient(tooltip);
                    int tipWidth = CommandSuggestions.this.font.getStringWidth(tip);
                    int tipX = Math.min(mouseX + 8, Math.max(0, CommandSuggestions.this.screen.width - tipWidth - 4));
                    int tipY = Math.max(2, mouseY - 14);
                    Gui.drawRect(tipX - 2, tipY - 2, tipX + tipWidth + 2, tipY + 10, 0xE0100010);
                    CommandSuggestions.this.font.drawStringWithShadow(tip, tipX, tipY, 0xFFFFFFFF);
                }
            }
        }

        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            if (button != 0 || !contains(mouseX, mouseY)) {
                return false;
            }
            int line = (mouseY - this.y) / LINE_HEIGHT + this.offset;
            if (line >= 0 && line < this.suggestionList.size()) {
                this.select(line);
                this.useSuggestion();
            }
            return true;
        }

        public boolean mouseScrolled(int mouseX, int mouseY, int direction) {
            if (contains(mouseX, mouseY)) {
                int maxOffset = Math.max(this.suggestionList.size() - CommandSuggestions.this.suggestionLineLimit, 0);
                this.offset = Math.max(0, Math.min(this.offset - direction, maxOffset));
                return true;
            }
            return false;
        }

        public boolean keyPressed(int keyCode) {
            if (keyCode == Keyboard.KEY_UP) {
                this.cycle(-1);
                this.tabCycles = false;
                return true;
            }
            if (keyCode == Keyboard.KEY_DOWN) {
                this.cycle(1);
                this.tabCycles = false;
                return true;
            }
            if (keyCode == Keyboard.KEY_TAB) {
                if (this.tabCycles) {
                    boolean shift = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
                    this.cycle(shift ? -1 : 1);
                }
                this.useSuggestion();
                return true;
            }
            if (keyCode == Keyboard.KEY_ESCAPE) {
                CommandSuggestions.this.hide();
                CommandSuggestions.this.setInputSuggestion(null);
                return true;
            }
            return false;
        }

        public void cycle(int direction) {
            this.select(this.current + direction);
            int first = this.offset;
            int last = this.offset + CommandSuggestions.this.suggestionLineLimit - 1;
            int maxOffset = Math.max(this.suggestionList.size() - CommandSuggestions.this.suggestionLineLimit, 0);
            if (this.current < first) {
                this.offset = Math.max(0, Math.min(this.current, maxOffset));
            } else if (this.current > last) {
                this.offset = Math.max(
                        0,
                        Math.min(this.current + CommandSuggestions.this.lineStartOffset - CommandSuggestions.this.suggestionLineLimit, maxOffset)
                );
            }
        }

        public void select(int index) {
            this.current = index;
            if (this.current < 0) {
                this.current += this.suggestionList.size();
            }
            if (this.current >= this.suggestionList.size()) {
                this.current -= this.suggestionList.size();
            }
            Suggestion suggestion = this.suggestionList.get(this.current);
            CommandSuggestions.this.setInputSuggestion(
                    calculateSuggestionSuffix(CommandSuggestions.this.input.getText(), suggestion.apply(this.originalContents))
            );
        }

        public void useSuggestion() {
            Suggestion suggestion = this.suggestionList.get(this.current);
            CommandSuggestions.this.keepSuggestions = true;
            CommandSuggestions.this.input.setText(suggestion.apply(this.originalContents));
            int end = suggestion.getRange().getStart() + suggestion.getText().length();
            CommandSuggestions.this.input.setCursorPosition(end);
            CommandSuggestions.this.input.setSelectionPos(end);
            CommandSuggestions.this.lastText = CommandSuggestions.this.input.getText();
            CommandSuggestions.this.lastCursor = CommandSuggestions.this.input.getCursorPosition();
            this.select(this.current);
            CommandSuggestions.this.keepSuggestions = false;
            this.tabCycles = true;
        }
    }
}
