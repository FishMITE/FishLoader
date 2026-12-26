package net.neoforged.neoforge.registries.datamaps;

import java.util.function.Consumer;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

public final class RegisterDataMapTypesEvent extends Event implements IModBusEvent {
    private final Consumer<DataMapType<?, ?>> registrar;

    public RegisterDataMapTypesEvent(Consumer<DataMapType<?, ?>> registrar) {
        this.registrar = registrar;
    }

    public <T, R> void register(DataMapType<R, T> type) { registrar.accept(type); }
}
