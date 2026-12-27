package net.neoforged.neoforge.event;

import net.minecraft.ICommandSender;
import net.neoforged.bus.api.*;

/** Runs before R196 parsing and legacy HandleChatCommandEvent. Cancel to consume the command. */
public final class CommandEvent extends Event implements ICancellableEvent {
    private final ICommandSender sender;
    private final String command;
    private int result;
    public CommandEvent(ICommandSender sender, String command) {
        this.sender = sender;
        this.command = command;
    }
    public ICommandSender getSender() { return sender; }
    public String getCommand() { return command; }
    public int getResult() { return result; }
    public void setResult(int result) { this.result = result; }
}
