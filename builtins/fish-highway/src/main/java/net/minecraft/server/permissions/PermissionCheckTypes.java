package net.minecraft.server.permissions;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;

public final class PermissionCheckTypes {
    public static final ResourceKey<Registry<MapCodec<? extends PermissionCheck>>> REGISTRY_KEY =
            Registries.PERMISSION_CHECK_TYPE;

    public static final WritableRegistry<MapCodec<? extends PermissionCheck>> REGISTRY =
            new MappedRegistry<>(REGISTRY_KEY);

    static {
        Registry.register(REGISTRY, "always_pass", PermissionCheck.AlwaysPass.MAP_CODEC);
        Registry.register(REGISTRY, "require", PermissionCheck.Require.MAP_CODEC);
    }

    public static void bootstrap() {}

    private PermissionCheckTypes() {}
}
