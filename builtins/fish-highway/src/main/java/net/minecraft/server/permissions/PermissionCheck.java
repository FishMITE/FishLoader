package net.minecraft.server.permissions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.function.Function;

public sealed interface PermissionCheck permits PermissionCheck.AlwaysPass, PermissionCheck.Require {
    Codec<PermissionCheck> CODEC = PermissionCheckTypes.REGISTRY.byNameCodec()
            .dispatch(PermissionCheck::codec, Function.identity());

    boolean check(PermissionSet permissions);

    MapCodec<? extends PermissionCheck> codec();

    final class AlwaysPass implements PermissionCheck {
        public static final AlwaysPass INSTANCE = new AlwaysPass();
        public static final MapCodec<AlwaysPass> MAP_CODEC = MapCodec.unit(INSTANCE);

        private AlwaysPass() {}

        @Override
        public boolean check(PermissionSet permissions) {
            return true;
        }

        @Override
        public MapCodec<AlwaysPass> codec() {
            return MAP_CODEC;
        }
    }

    record Require(Permission permission) implements PermissionCheck {
        public static final MapCodec<Require> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Permission.CODEC.fieldOf("permission").forGetter(Require::permission)
        ).apply(i, Require::new));

        @Override
        public boolean check(PermissionSet permissions) {
            return permissions.hasPermission(this.permission);
        }

        @Override
        public MapCodec<Require> codec() {
            return MAP_CODEC;
        }
    }
}
