package net.minecraft.core.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.EnumQuality;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.util.Unit;

public final class MiteDataComponents {
    private MiteDataComponents() {}

    public static final DataComponentType<Unit> ARTIFACT = DataComponents.flag();
    public static final DataComponentType<Integer> SUBTYPE = DataComponents.integer(0, Short.MAX_VALUE);
    public static final DataComponentType<EnumQuality> QUALITY = DataComponentType.<EnumQuality>builder()
            .persistent(Codec.STRING.comapFlatMap(name -> {
                try { return DataResult.success(EnumQuality.valueOf(name)); }
                catch (IllegalArgumentException ex) { return DataResult.error(() -> "Unknown quality " + name); }
            }, EnumQuality::name))
            .networkSynchronized(ByteBufCodecs.stringUtf8(32).map(EnumQuality::valueOf, EnumQuality::name)).build();

    static void bootstrap() {
        var registry = BuiltInRegistries.DATA_COMPONENT_TYPE;
        Registry.register(registry, "mite:quality", QUALITY);
        Registry.register(registry, "mite:artifact", ARTIFACT);
        Registry.register(registry, "mite:subtype", SUBTYPE);
    }
}
