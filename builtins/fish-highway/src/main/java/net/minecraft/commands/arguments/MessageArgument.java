package net.minecraft.commands.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.ChatMessageComponent;
import net.minecraft.Entity;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.commands.arguments.selector.EntitySelectorParser;
import net.minecraft.server.permissions.Permissions;

public final class MessageArgument implements SerializableArgument<MessageArgument.Message> {
    public static final MessageArgument INSTANCE = new MessageArgument();
    public static final SerializableArgument.Type<MessageArgument> TYPE = SerializableArgument.singletonType(INSTANCE);
    private static final List<String> EXAMPLES = List.of("Hello world!", "foo", "@e", "Hello @p :)");

    private MessageArgument() {}

    public static ArgumentType<Message> message() {
        return INSTANCE.toBrigadier();
    }

    public static ChatMessageComponent getMessage(CommandContext<CommandSourceStack> context, String name)
            throws CommandSyntaxException {
        return context.getArgument(name, Message.class).toComponent(context.getSource());
    }

    @Override
    public Message parse(StringReader reader, ParseContext context) throws CommandSyntaxException {
        int start = reader.getCursor();
        String text = reader.getString().substring(start);
        if (!context.allowsSelectors()) {
            reader.setCursor(reader.getTotalLength());
            return new Message(text, List.of());
        }
        List<Part> parts = new ArrayList<>();
        while (reader.canRead()) {
            if (reader.peek() == '@') {
                int partStart = reader.getCursor();
                try {
                    EntitySelector selector = new EntitySelectorParser(reader, true).parse();
                    parts.add(new Part(partStart - start, reader.getCursor() - start, selector));
                } catch (CommandSyntaxException e) {
                    reader.setCursor(partStart + 1);
                }
            } else {
                reader.skip();
            }
        }
        return new Message(text, List.copyOf(parts));
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    @Override
    public SerializableArgument.Type<MessageArgument> type() {
        return TYPE;
    }

    public record Part(int start, int end, EntitySelector selector) {
        public String toText(CommandSourceStack source) throws CommandSyntaxException {
            List<? extends Entity> entities = new ArrayList<>(this.selector.findEntities(source));
            if (entities.isEmpty()) {
                return "";
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < entities.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(entities.get(i).getEntityName());
            }
            return sb.toString();
        }
    }

    public record Message(String text, List<Part> parts) {
        public ChatMessageComponent toComponent(CommandSourceStack source) throws CommandSyntaxException {
            if (this.parts.isEmpty() || !source.hasPermission(Permissions.COMMANDS_ENTITY_SELECTORS)) {
                return ChatMessageComponent.createFromText(this.text);
            }
            StringBuilder sb = new StringBuilder();
            int cursor = 0;
            for (Part part : this.parts) {
                if (part.start > cursor) {
                    sb.append(this.text, cursor, part.start);
                }
                sb.append(part.toText(source));
                cursor = part.end;
            }
            if (cursor < this.text.length()) {
                sb.append(this.text, cursor, this.text.length());
            }
            return ChatMessageComponent.createFromText(sb.toString());
        }
    }
}
