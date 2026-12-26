package net.minecraft.network.protocol.game;

import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.Message;
import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.codec.StreamCodec;

public record ClientboundCommandSuggestionsPacket(int id, int start, int length, List<Entry> suggestions) {
    public static final StreamCodec<StreamCodec.IO, ClientboundCommandSuggestionsPacket> STREAM_CODEC = StreamCodec.ofIO(
            (out, packet) -> {
                out.writeInt(packet.id);
                out.writeInt(packet.start);
                out.writeInt(packet.length);
                out.writeInt(packet.suggestions.size());
                for (Entry entry : packet.suggestions) {
                    out.writeUTF(entry.text);
                    out.writeBoolean(entry.tooltip != null);
                    if (entry.tooltip != null) {
                        out.writeUTF(entry.tooltip);
                    }
                }
            },
            in -> {
                int id = in.readInt();
                int start = in.readInt();
                int length = in.readInt();
                int size = in.readInt();
                if (size < 0 || size > 10000) {
                    throw new IOException("Invalid suggestions count: " + size);
                }
                List<Entry> entries = new ArrayList<>(size);
                for (int i = 0; i < size; i++) {
                    String text = in.readUTF();
                    String tooltip = in.readBoolean() ? in.readUTF() : null;
                    entries.add(new Entry(text, tooltip));
                }
                return new ClientboundCommandSuggestionsPacket(id, start, length, List.copyOf(entries));
            }
    );

    public ClientboundCommandSuggestionsPacket {
        suggestions = List.copyOf(suggestions);
    }

    public static ClientboundCommandSuggestionsPacket from(int id, Suggestions suggestions) {
        StringRange range = suggestions.getRange();
        List<Entry> entries = new ArrayList<>(suggestions.getList().size());
        for (Suggestion suggestion : suggestions.getList()) {
            Message tooltip = suggestion.getTooltip();
            entries.add(new Entry(suggestion.getText(), tooltip != null ? tooltip.getString() : null));
        }
        return new ClientboundCommandSuggestionsPacket(id, range.getStart(), range.getLength(), entries);
    }

    public Suggestions toSuggestions() {
        StringRange range = StringRange.between(this.start, this.start + this.length);
        List<Suggestion> list = new ArrayList<>(this.suggestions.size());
        for (Entry entry : this.suggestions) {
            list.add(entry.tooltip != null
                    ? new Suggestion(range, entry.text, new LiteralMessage(entry.tooltip))
                    : new Suggestion(range, entry.text));
        }
        return new Suggestions(range, list);
    }

    public record Entry(String text, @Nullable String tooltip) {}
}
