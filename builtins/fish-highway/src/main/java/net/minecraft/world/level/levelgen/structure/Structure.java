package net.minecraft.world.level.levelgen.structure;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import net.minecraft.ComponentScatteredFeatureSwampHut;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries;

public interface Structure {
    enum Native implements Structure {
        SWAMP_HUT;
        public Class<ComponentScatteredFeatureSwampHut> pieceType() { return ComponentScatteredFeatureSwampHut.class; }
    }
    Codec<Native> NATIVE = Codec.STRING.comapFlatMap(
            name -> "swamp_hut".equals(name) ? com.mojang.serialization.DataResult.success(Native.SWAMP_HUT)
                    : com.mojang.serialization.DataResult.error(() -> "Unknown native structure " + name),
            value -> "swamp_hut").fieldOf("fish:legacy_structure").codec();

    Codec<Structure> DIRECT_CODEC = Codec.either(NATIVE, WorldgenRegistries.STRUCTURE.codec())
            .xmap(entry -> entry.map(value -> value, value -> value),
                    value -> value instanceof Native legacy ? Either.left(legacy) : Either.right((WorldgenRegistries.Structure) value));
}
