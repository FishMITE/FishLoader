package org.moddedmite.fishloader.builtin.highway.game.serialization;

/** A load failure that must never be interpreted as an empty stack or an absent chunk. */
public final class MissingRegistryEntryException extends RegistrySerializationException {
    public MissingRegistryEntryException(String message) {
        super(message);
    }

    public MissingRegistryEntryException(String message, Throwable cause) {
        super(message, cause);
    }
}
