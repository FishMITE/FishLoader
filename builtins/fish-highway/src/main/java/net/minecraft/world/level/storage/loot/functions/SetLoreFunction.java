package net.minecraft.world.level.storage.loot.functions;

import net.minecraft.network.chat.Component;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.MutableDataComponentHolder;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class SetLoreFunction extends LootItemConditionalFunction {
    public static final MapCodec<SetLoreFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
            Component.CODEC.listOf().fieldOf("lore").forGetter(f -> f.lore),
            Codec.STRING.optionalFieldOf("mode", "append").forGetter(f -> f.mode),
            Codec.INT.optionalFieldOf("offset").forGetter(f -> f.offset),
            Codec.INT.optionalFieldOf("size").forGetter(f -> f.size),
            LootContext.EntityTarget.CODEC.optionalFieldOf("entity").forGetter(f -> f.resolutionContext)
    )).apply(i, SetLoreFunction::new));

    private final List<Component> lore;
    private final String mode;
    private final Optional<Integer> offset;
    private final Optional<Integer> size;
    private final Optional<LootContext.EntityTarget> resolutionContext;

    private SetLoreFunction(List<LootItemCondition> conditions, List<Component> lore, String mode,
                            Optional<Integer> offset, Optional<Integer> size,
                            Optional<LootContext.EntityTarget> resolutionContext) {
        super(conditions);
        this.lore = List.copyOf(lore);
        this.mode = mode;
        this.offset = offset;
        this.size = size;
        this.resolutionContext = resolutionContext;
    }

    public static LootItemConditionalFunction.Builder<?> setLore(List<String> lore, String mode) {
        return simpleBuilder(c -> new SetLoreFunction(c, lore.stream().map(Component::literal).toList(), mode, Optional.empty(), Optional.empty(), Optional.empty()));
    }

    public static LootItemConditionalFunction.Builder<?> setLore(List<String> lore, String mode, int offset, Integer size) {
        return simpleBuilder(c -> new SetLoreFunction(c, lore.stream().map(Component::literal).toList(), mode, Optional.of(offset), Optional.ofNullable(size), Optional.empty()));
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        return Runtime.run(stack, lore, mode, offset, size);
    }

    @Override
    public Set<ContextKey<?>> getReferencedContextParams() {
        return resolutionContext.map(t -> Set.<ContextKey<?>>of(t.getParam())).orElse(Set.of());
    }

    @Override public LootItemFunctionType<SetLoreFunction> getType() { return LootRegistries.SET_LORE; }

    private static final class Runtime {
        static ItemStack run(ItemStack stack, List<Component> addition, String mode,
                             Optional<Integer> offsetOpt, Optional<Integer> sizeOpt) {
            if (stack == null) return null;
            var holder = (MutableDataComponentHolder) stack;
            var lore = holder.get(DataComponents.LORE);
            List<Component> lines = lore == null ? List.of() : lore.lines();
            List<Component> next;
            switch (mode) {
                case "replace_all" -> next = new ArrayList<>(addition);
                case "insert" -> {
                    next = new ArrayList<>(lines);
                    int idx = Math.clamp(offsetOpt.orElse(0), 0, next.size());
                    next.addAll(idx, addition);
                }
                case "replace_section" -> {
                    next = new ArrayList<>(lines);
                    int start = Math.clamp(offsetOpt.orElse(0), 0, next.size());
                    int removeCount = Math.clamp(sizeOpt.orElse(addition.size()), 0, next.size() - start);
                    next.subList(start, start + removeCount).clear();
                    next.addAll(start, addition);
                }
                default -> { // "append"
                    next = new ArrayList<>(lines);
                    next.addAll(addition);
                }
            }

            holder.set(DataComponents.LORE, new DataComponents.ItemLore(next));
            return stack;
        }
    }
}
