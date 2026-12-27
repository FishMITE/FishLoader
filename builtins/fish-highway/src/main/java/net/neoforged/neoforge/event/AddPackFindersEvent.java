package net.neoforged.neoforge.event;

import java.nio.file.Path;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

/** Fish server-data subset. A source is a directory containing data/ or a ZIP pack. */
public final class AddPackFindersEvent extends Event implements IModBusEvent {
    public enum Position { BOTTOM, TOP }
    public record Source(Identifier id, Path root, Position position) {
        public Source {
            Objects.requireNonNull(id);
            Objects.requireNonNull(root);
            Objects.requireNonNull(position);
        }
    }

    private final Consumer<Source> sources;
    public AddPackFindersEvent(Consumer<Source> sources) { this.sources = sources; }

    public void addRepositorySource(Identifier id, Path root, Position position) {
        sources.accept(new Source(id, root, position));
    }
}
