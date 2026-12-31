package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import java.util.Map;

public record BlockItemStateProperties(Map<String, String> properties) {
    public static final Codec<BlockItemStateProperties> CODEC = Codec.unboundedMap(Codec.STRING, Codec.STRING)
            .xmap(BlockItemStateProperties::new, BlockItemStateProperties::properties);

    public BlockItemStateProperties {
        properties = Map.copyOf(properties);
    }
}
