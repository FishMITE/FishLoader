package net.neoforged.neoforge.common;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.SharedRegistries;
import net.neoforged.neoforge.registries.holdersets.HolderSetType;

/** Built-in holder-set registrations shared by the game and standalone data generation. */
public final class NeoForgeMod {
    private NeoForgeMod() {}

    public static final Holder<HolderSetType> ANY_HOLDER_SET = holderSet("any");
    public static final Holder<HolderSetType> AND_HOLDER_SET = holderSet("and");
    public static final Holder<HolderSetType> OR_HOLDER_SET = holderSet("or");
    public static final Holder<HolderSetType> NOT_HOLDER_SET = holderSet("not");

    private static Holder<HolderSetType> holderSet(String name) {
        return SharedRegistries.HOLDER_SET_TYPES.get(Identifier.fromNamespaceAndPath("neoforge", name)).orElseThrow();
    }
}
