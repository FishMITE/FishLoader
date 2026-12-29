package net.minecraft.world.level.storage.loot.functions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.MutableDataComponentHolder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemState;

public final class CopyBlockState extends LootItemConditionalFunction {
    public static final MapCodec<CopyBlockState> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
            Identifier.CODEC.fieldOf("block").forGetter(f -> f.block),
            Codec.STRING.listOf().fieldOf("properties").forGetter(f -> f.properties)
    )).apply(i, CopyBlockState::new));

    private final Identifier block;
    private final List<String> properties;

    private CopyBlockState(List<LootItemCondition> conditions, Identifier block, List<String> properties) {
        super(conditions);
        this.block = block;
        this.properties = List.copyOf(properties);
    }

    public static LootItemConditionalFunction.Builder<?> copyState(Identifier block, List<String> properties) {
        return simpleBuilder(c -> new CopyBlockState(c, block, properties));
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        return Runtime.run(stack, context, block, properties);
    }

    @Override public Set<LootContextParam<?>> getReferencedContextParams() { return Set.of(LootContextParams.BLOCK_STATE); }
    @Override public LootItemFunctionType<CopyBlockState> getType() { return LootRegistries.COPY_STATE; }

    private static final class Runtime {
        static ItemStack run(ItemStack stack, LootContext context, Identifier block, List<String> requested) {
            if (stack == null || requested.isEmpty()) return stack;
            var state = context.getOptionalParameter(LootContextParams.BLOCK_STATE);
            if (state == null || state.isAir() || !block.equals(state.identifier())) return stack;
            var def = StateDefinition.forBlock(state.getBlock());
            if (def == null) return stack;
            var wanted = new LinkedHashSet<>(requested);
            var props = new net.minecraft.NBTTagCompound();
            boolean any = false;
            for (var prop : def.getProperties()) {
                if (wanted.contains(prop.getName())) {
                    props.setString(prop.getName(), formatValue(state, prop));
                    any = true;
                }
            }
            if (!any) return stack;
            var holder = (MutableDataComponentHolder) stack;
            var existing = holder.get(DataComponents.CUSTOM_DATA);
            var root = existing != null ? existing.copyTag() : new net.minecraft.NBTTagCompound();
            var tag = new net.minecraft.NBTTagCompound();
            tag.setString("Name", state.identifier().toString());
            tag.setCompoundTag("Properties", props);
            root.setCompoundTag(BlockItemState.TAG, tag);
            holder.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
            return stack;
        }

        private static <T extends Comparable<T>> String formatValue(BlockState state, Property<T> prop) {
            return prop.getName(state.getValue(prop));
        }
    }
}
