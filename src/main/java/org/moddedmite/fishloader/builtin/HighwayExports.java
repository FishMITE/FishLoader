package org.moddedmite.fishloader.builtin;

import java.util.Set;
import java.util.stream.Stream;

/** Exact external class names provided by fish-highway, never by the MITE jar. */
public final class HighwayExports {
    public static final Set<String> PARENT = Set.of(
            "org.moddedmite.fishloader.builtin.id_extend.api.PacketIds",
            "net.minecraft.resources.Identifier",
            "net.minecraft.resources.ResourceKey",
            "net.minecraft.core.IdMap",
            "net.minecraft.core.Registry",
            "net.minecraft.core.WritableRegistry",
            "net.minecraft.core.MappedRegistry");

    public static final Set<String> KNOT = Set.of(
            "net.minecraft.core.registries.Registries",
            "net.minecraft.core.registries.BuiltInRegistries");

    private HighwayExports() {}

    public static String family(String name) {
        int nested = name.indexOf('$');
        return nested < 0 ? name : name.substring(0, nested);
    }

    public static Stream<String> names() {
        return Stream.concat(PARENT.stream(), KNOT.stream());
    }
}
