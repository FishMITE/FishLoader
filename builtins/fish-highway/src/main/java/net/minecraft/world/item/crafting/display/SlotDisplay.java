package net.minecraft.world.item.crafting.display;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.common.crafting.IngredientComponents;
import net.neoforged.neoforge.fluids.FluidStack;
import static net.minecraft.core.registries.BuiltInRegistries.*;

/** Immutable recipe alternatives. Each resolution returns fresh stacks for the viewer. */
public record SlotDisplay(List<Entry> entries) {
    public record Entry(boolean fluid, Identifier id, DataComponentPatch components, int amount, int subtype) {
        public Entry(boolean fluid, Identifier id, DataComponentPatch components, int amount) {
            this(fluid,id,components,amount,0);
        }
        public Entry {
            if (amount <= 0) throw new IllegalArgumentException("Invalid display amount");
            if (fluid) FLUID.getValueOrThrow(id);
            else ITEM.getValueOrThrow(id);
        }
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(b -> b.group(
                Codec.BOOL.optionalFieldOf("fluid", false).forGetter(Entry::fluid),
                Identifier.CODEC.fieldOf("id").forGetter(Entry::id),
                IngredientComponents.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY).forGetter(Entry::components),
                Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("amount", 1).forGetter(Entry::amount),
                Codec.intRange(0,32767).optionalFieldOf("subtype",0).forGetter(Entry::subtype)
        ).apply(b, Entry::new));
    }
    public SlotDisplay { entries = List.copyOf(entries); }
    public static final Codec<SlotDisplay> CODEC = Entry.CODEC.listOf().xmap(SlotDisplay::new, SlotDisplay::entries);
    public static final StreamCodec<RegistryFriendlyByteBuf,SlotDisplay> STREAM_CODEC = ByteBufCodecs.fromCodecWithRegistries(CODEC);
    public static Entry item(Item item, DataComponentPatch patch) {
        return new Entry(false, ITEM.getResourceKeyOrThrow(item).identifier(), patch, 1);
    }
    public static Entry fluid(Fluid fluid, DataComponentPatch patch) {
        return new Entry(true, FLUID.getResourceKeyOrThrow(fluid).identifier(), patch, 1000);
    }
    public List<ItemStack> items() {
        return entries.stream().filter(e -> !e.fluid).map(e -> {
            var stack = new ItemStack(ITEM.getValueOrThrow(e.id), e.amount,e.subtype);
            stack.applyComponents(e.components);
            return stack;
        }).toList();
    }
    public List<FluidStack> fluids() {
        return entries.stream().filter(Entry::fluid)
                .map(e -> new FluidStack(FLUID.getValueOrThrow(e.id), e.amount, e.components)).toList();
    }
}
