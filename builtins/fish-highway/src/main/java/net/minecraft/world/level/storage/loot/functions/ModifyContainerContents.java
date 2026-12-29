package net.minecraft.world.level.storage.loot.functions;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.MutableDataComponentHolder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class ModifyContainerContents extends LootItemConditionalFunction {
    public static final MapCodec<ModifyContainerContents> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
            Identifier.CODEC.fieldOf("component").forGetter(f -> f.component),
            LootItemFunctions.ROOT_CODEC.fieldOf("modifier").forGetter(f -> f.modifier)
    )).apply(i, ModifyContainerContents::new));

    private final Identifier component;
    private final LootItemFunction modifier;

    private ModifyContainerContents(List<LootItemCondition> conditions, Identifier component, LootItemFunction modifier) {
        super(conditions);
        this.component = component;
        this.modifier = modifier;
    }

    public static LootItemConditionalFunction.Builder<?> modifyContents(Identifier component, LootItemFunction modifier) {
        return simpleBuilder(c -> new ModifyContainerContents(c, component, modifier));
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        return Runtime.run(stack, context, component, modifier);
    }

    @Override
    public void validate(ValidationContext context) {
        super.validate(context);
        modifier.validate(context.forChild(".modifier"));
    }

    @Override public LootItemFunctionType<ModifyContainerContents> getType() { return LootRegistries.MODIFY_CONTENTS; }

    private static final class Runtime {
        private static final Identifier CONTAINER_ID = Identifier.withDefaultNamespace("container");

        static ItemStack run(ItemStack stack, LootContext context, Identifier component, LootItemFunction modifier) {
            if (stack == null || !CONTAINER_ID.equals(component)) return stack;
            var holder = (MutableDataComponentHolder) stack;
            var existing = holder.get(DataComponents.CONTAINER);
            if (existing == null || existing.getSlots() == 0) return stack;
            var updated = new ArrayList<ItemStack>(existing.getSlots());
            for (int i = 0; i < existing.getSlots(); i++) {
                var slot = existing.copyStackInSlot(i);
                if (slot != null && slot.stackSize > 0) {
                    var modified = modifier.apply(slot, context);
                    updated.add(modified != null && modified.stackSize > 0 ? modified : null);
                } else {
                    updated.add(null);
                }
            }
            holder.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(updated));
            return stack;
        }
    }
}
