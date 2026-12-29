package net.minecraft.world.level.storage.loot.functions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.MutableDataComponentHolder;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class SetLoreFunction extends LootItemConditionalFunction {
    public static final MapCodec<SetLoreFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
            Codec.STRING.listOf().fieldOf("lore").forGetter(f -> f.lore),
            Codec.STRING.optionalFieldOf("mode", "append").forGetter(f -> f.mode),
            Codec.INT.optionalFieldOf("offset").forGetter(f -> f.offset),
            Codec.INT.optionalFieldOf("size").forGetter(f -> f.size),
            LootContext.EntityTarget.CODEC.optionalFieldOf("entity").forGetter(f -> f.resolutionContext)
    )).apply(i, SetLoreFunction::new));

    private final List<String> lore;
    private final String mode;
    private final Optional<Integer> offset;
    private final Optional<Integer> size;
    private final Optional<LootContext.EntityTarget> resolutionContext;

    private SetLoreFunction(List<LootItemCondition> conditions, List<String> lore, String mode,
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
        return simpleBuilder(c -> new SetLoreFunction(c, lore, mode, Optional.empty(), Optional.empty(), Optional.empty()));
    }

    public static LootItemConditionalFunction.Builder<?> setLore(List<String> lore, String mode, int offset, Integer size) {
        return simpleBuilder(c -> new SetLoreFunction(c, lore, mode, Optional.of(offset), Optional.ofNullable(size), Optional.empty()));
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        return Runtime.run(stack, lore, mode, offset, size);
    }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        return resolutionContext.map(t -> Set.<LootContextParam<?>>of(t.getParam())).orElse(Set.of());
    }

    @Override public LootItemFunctionType<SetLoreFunction> getType() { return LootRegistries.SET_LORE; }

    private static final class Runtime {
        static ItemStack run(ItemStack stack, List<String> addition, String mode,
                             Optional<Integer> offsetOpt, Optional<Integer> sizeOpt) {
            if (stack == null) return null;
            var holder = (MutableDataComponentHolder) stack;
            var existingData = holder.get(DataComponents.CUSTOM_DATA);
            var root = existingData != null ? existingData.copyTag() : new net.minecraft.NBTTagCompound();
            var display = root.hasKey("display") ? root.getCompoundTag("display") : new net.minecraft.NBTTagCompound();

            var lines = new ArrayList<String>();
            if (display.hasKey("Lore")) {
                var oldList = display.getTagList("Lore");
                for (int i = 0; i < oldList.tagCount(); i++) {
                    var entry = oldList.tagAt(i);
                    if (entry instanceof net.minecraft.NBTTagString str) lines.add(str.data);
                }
            }

            List<String> next;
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

            var newList = new net.minecraft.NBTTagList("Lore");
            for (var line : next) {
                newList.appendTag(new net.minecraft.NBTTagString("", line));
            }
            display.setTag("Lore", newList);
            root.setCompoundTag("display", display);
            holder.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
            return stack;
        }
    }
}
