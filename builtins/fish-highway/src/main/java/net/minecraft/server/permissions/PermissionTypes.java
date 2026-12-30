package net.minecraft.server.permissions;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;

public final class PermissionTypes {
    public static final ResourceKey<Registry<MapCodec<? extends Permission>>> REGISTRY_KEY =
            Registries.PERMISSION_TYPE;

    public static final WritableRegistry<MapCodec<? extends Permission>> REGISTRY =
            new MappedRegistry<>(REGISTRY_KEY);

    static {
        Registry.register(REGISTRY, "atom", Permission.Atom.MAP_CODEC);
        Registry.register(REGISTRY, "command_level", Permission.HasCommandLevel.MAP_CODEC);
    }

    public static void bootstrap() {}

    private PermissionTypes() {}
}
