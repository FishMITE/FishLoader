package org.moddedmite.fishloader.builtin.highway.game.serialization;

/** A persistence error that must propagate through MITE's recovery handlers. */
public class RegistrySerializationException extends IllegalStateException {
    public RegistrySerializationException(String message) {
        super(message);
    }

    public RegistrySerializationException(String message, Throwable cause) {
        super(message, cause);
    }
}
