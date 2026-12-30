package net.minecraft.world.level.biome;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import net.minecraft.BiomeGenBase;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries;

public interface Biome {
    record Native(BiomeGenBase biome) implements Biome {}
    private static Native nativeBiome(Identifier id) {
        var value = BiomeRules.legacyBiomes().get(id);
        if (value == null) throw new IllegalArgumentException("Unknown native biome " + id);
        return new Native(value);
    }
    Codec<Native> NATIVE = Identifier.CODEC.xmap(Biome::nativeBiome, entry -> BiomeRules.idOf(entry.biome()))
            .fieldOf("fish:legacy_biome").codec();

    Codec<Biome> DIRECT_CODEC = Codec.either(NATIVE, WorldgenRegistries.BIOME.codec())
            .xmap(entry -> entry.map(value -> value, value -> value),
                    value -> value instanceof Native legacy ? Either.left(legacy) : Either.right((WorldgenRegistries.Biome) value));
}
