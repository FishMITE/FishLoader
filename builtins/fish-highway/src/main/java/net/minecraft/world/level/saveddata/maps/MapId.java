package net.minecraft.world.level.saveddata.maps;

import com.mojang.serialization.Codec;

public record MapId(int id) {
    public static final Codec<MapId> CODEC = Codec.intRange(0, Short.MAX_VALUE).xmap(MapId::new, MapId::id);

    public MapId {
        if (id < 0 || id > Short.MAX_VALUE) throw new IllegalArgumentException("Invalid R196 map id " + id);
    }
}
