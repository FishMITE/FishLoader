package net.minecraft.world.item.alchemy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.datafixers.util.Either;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;

/** Named formulas for the R196 brewing table. Delivery mode belongs to the bottle. */
public record Potion(int formula) {
    public Potion {
        if (formula < 0 || formula >= 0x4000) throw new IllegalArgumentException("Invalid R196 formula " + formula);
    }

    public static void bootstrap() {
        register("water", 0);
        register("awkward", 16);
        register("thick", 32);
        register("mundane", 64);
        recipe("regeneration", 1, true, true);
        recipe("swiftness", 2, true, true);
        recipe("fire_resistance", 3, true, false);
        recipe("poison", 4, true, true);
        recipe("healing", 5, false, true);
        recipe("night_vision", 6, true, false);
        recipe("weakness", 8, true, false);
        recipe("strength", 9, true, true);
        recipe("slowness", 10, true, false);
        recipe("harming", 12, false, true);
        recipe("invisibility", 14, true, false);
    }

    private static void recipe(String name, int index, boolean extended, boolean strong) {
        register(name, 8192 + index);
        if (extended) register("long_" + name, 8256 + index);
        if (strong) register("strong_" + name, 8224 + index);
    }

    private static void register(String name, int value) {
        Registry.register(BuiltInRegistries.POTION, Identifier.parse(name), new Potion(value));
    }

    public static Holder<Potion> fromNative(int value) {
        int key = (value & 0x4000) == 0 ? value : (value & 0x1fff) | 0x2000;
        for (var potion : BuiltInRegistries.POTION)
            if (potion.formula == key) return BuiltInRegistries.POTION.wrapAsHolder(potion);
        // Some intermediate brewing states have no standard name.
        return Holder.direct(new Potion(key));
    }

    private static DataResult<Holder<Potion>> resolve(Identifier id) {
        if (id.getNamespace().equals("mite") && id.getPath().startsWith("brewing/")) {
            try {
                int key = Integer.parseInt(id.getPath().substring(8));
                if (key >= 0 && key < 16384 && id.getPath().equals("brewing/" + key) && fromNative(key).unwrapKey().isEmpty())
                    return DataResult.success(fromNative(key));
            } catch (NumberFormatException ignored) {}
        }
        return DataResult.error(() -> "Unknown potion " + id);
    }

    private static final Codec<Holder<Potion>> INTERMEDIATE = Identifier.CODEC.comapFlatMap(Potion::resolve,
            h -> Identifier.parse("mite:brewing/" + h.value().formula));
    public static final Codec<Holder<Potion>> CODEC = Codec.either(RegistryCodecs.holder(Registries.POTION), INTERMEDIATE)
            .xmap(Either::unwrap, h -> h.unwrapKey().isPresent() ? Either.left(h) : Either.right(h));
}
