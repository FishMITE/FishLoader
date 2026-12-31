package net.minecraft.network.chat;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.ChatFormatting;

public final class MutableComponent extends Component {
    MutableComponent(JsonObject content) { super(content); }

    public MutableComponent append(Component text) {
        var child = text.content.deepCopy();
        if (!content.has("extra")) content.add("extra", new JsonArray());
        content.getAsJsonArray("extra").add(child);
        return this;
    }

    public MutableComponent append(String text) { return append(Component.literal(text)); }

    public MutableComponent withStyle(ChatFormatting color) {
        content.addProperty("color", color.name().toLowerCase(java.util.Locale.ROOT));
        return this;
    }

    public MutableComponent withHoverText(Component text) {
        var hover = new JsonObject();
        hover.addProperty("action", "show_text");
        hover.add("value", text.content.deepCopy());
        content.add("hover_event", hover);
        return this;
    }
}
