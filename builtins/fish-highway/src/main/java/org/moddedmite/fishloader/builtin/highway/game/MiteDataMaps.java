package org.moddedmite.fishloader.builtin.highway.game;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.builtin.Flammable;
import net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps;

public final class MiteDataMaps {
    private MiteDataMaps() {}

    public record Fuel(int burnTime, int heatLevel) {
        public static final Codec<Fuel> CODEC = Codec.mapPair(Codec.intRange(1, Integer.MAX_VALUE).fieldOf("burn_time"),
                Codec.intRange(1, 127).fieldOf("heat_level")).codec().xmap(
                p -> new Fuel(p.getFirst(), p.getSecond()), f -> Pair.of(f.burnTime, f.heatLevel));
    }
    public static final DataMapType<Item, Fuel> FUEL = DataMapType.builder(
            Identifier.parse("mite:fuel"), Registries.ITEM, Fuel.CODEC).synced(Fuel.CODEC, false).build();

    public static Fuel fuel(ItemStack stack) {
        if (stack == null || !RegistryBootstrap.frozen()) return null;
        var holder = BuiltInRegistries.ITEM.getHolder(stack.itemID).orElse(null);
        return holder == null ? null : holder.getData(FUEL);
    }

    public static Flammable fire(int slot) {
        if (!RegistryBootstrap.frozen()) return null;
        var holder = BuiltInRegistries.BLOCK.getHolder(slot).orElse(null);
        return holder == null ? null : holder.getData(NeoForgeDataMaps.FLAMMABLE);
    }
}
