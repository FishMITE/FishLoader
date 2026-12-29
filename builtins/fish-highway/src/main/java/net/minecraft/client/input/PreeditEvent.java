package net.minecraft.client.input;

import javax.annotation.Nullable;

/** SDL composition text and selection, separate from the subsequently committed characters. */
public record PreeditEvent(String text, int start, int length) {
    /** Implement on a screen to consume composition updates. A null event clears the composition. */
    public interface Handler {
        boolean preeditUpdated(@Nullable PreeditEvent event);
    }
}
