package net.minecraft.server.permissions;

import net.minecraft.resources.Identifier;

public sealed interface Permission permits Permission.Atom {
    record Atom(Identifier id) implements Permission {
        public static Atom create(String path) {
            return new Atom(Identifier.withDefaultNamespace(path));
        }
    }
}
