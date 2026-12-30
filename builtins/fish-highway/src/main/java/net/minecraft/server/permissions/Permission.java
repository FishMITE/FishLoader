package net.minecraft.server.permissions;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.function.Function;
import net.minecraft.resources.Identifier;

public sealed interface Permission permits Permission.Atom, Permission.HasCommandLevel {
    Codec<Permission> FULL_CODEC = PermissionTypes.REGISTRY.byNameCodec()
            .dispatch(Permission::codec, Function.identity());

    Codec<Permission> CODEC = Codec.either(Identifier.CODEC, FULL_CODEC).xmap(
            either -> either.map(Atom::new, Function.identity()),
            permission -> permission instanceof Atom atom ? Either.left(atom.id()) : Either.right(permission)
    );

    MapCodec<? extends Permission> codec();

    record Atom(Identifier id) implements Permission {
        public static final MapCodec<Atom> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Identifier.CODEC.fieldOf("id").forGetter(Atom::id)
        ).apply(i, Atom::new));

        public static Atom create(String path) {
            return new Atom(Identifier.withDefaultNamespace(path));
        }

        @Override
        public MapCodec<Atom> codec() {
            return MAP_CODEC;
        }
    }

    record HasCommandLevel(PermissionLevel level) implements Permission {
        public static final MapCodec<HasCommandLevel> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                PermissionLevel.CODEC.fieldOf("level").forGetter(HasCommandLevel::level)
        ).apply(i, HasCommandLevel::new));

        @Override
        public MapCodec<HasCommandLevel> codec() {
            return MAP_CODEC;
        }
    }
}
