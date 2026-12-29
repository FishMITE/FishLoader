package net.neoforged.neoforge.event;

import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ParseBox;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/** Server command after parsing. An empty parse can still be handled by the R196 command handler. */
public final class CommandEvent extends Event implements ICancellableEvent {
    private final CommandSourceStack executionContext;
    private ParseBox.Result parse;
    @Nullable private Throwable exception;

    public CommandEvent(CommandSourceStack executionContext, ParseBox.Result parse) {
        this.executionContext = Objects.requireNonNull(executionContext);
        this.parse = Objects.requireNonNull(parse);
    }

    public CommandSourceStack getExecutionContext() { return executionContext; }
    public ParseBox.Result getParseResults() { return parse; }
    public void setParseResults(ParseBox.Result parse) { this.parse = Objects.requireNonNull(parse); }
    @Nullable public Throwable getException() { return exception; }
    public void setException(@Nullable Throwable exception) { this.exception = exception; }
}
