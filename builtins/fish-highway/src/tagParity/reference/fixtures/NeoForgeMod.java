package net.neoforged.neoforge.common;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.holdersets.*;

/** Register the upstream types in NeoForgeMod declaration order without starting FML. */
public final class NeoForgeMod {
    private static Holder<HolderSetType> register(String name, HolderSetType type) {
        return Registry.registerForHolder(NeoForgeRegistries.HOLDER_SET_TYPES, Identifier.parse("neoforge:" + name), type);
    }

    public static final Holder<HolderSetType> ANY_HOLDER_SET = register("any", new AnyHolderSet.Type());
    public static final Holder<HolderSetType> AND_HOLDER_SET = register("and", new AndHolderSet.Type());
    public static final Holder<HolderSetType> OR_HOLDER_SET = register("or", new OrHolderSet.Type());
    public static final Holder<HolderSetType> NOT_HOLDER_SET = register("not", new NotHolderSet.Type());
    static { NeoForgeRegistries.HOLDER_SET_TYPES.freeze(); }
}
