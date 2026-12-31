package net.minecraft.world.level.storage.loot.functions;

import net.minecraft.network.chat.Component;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.MutableDataComponentHolder;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class SetNameFunction extends LootItemConditionalFunction {
    public enum Target {
        CUSTOM_NAME("custom_name"),
        ITEM_NAME("item_name");

        private final String name;
        public static final Codec<Target> CODEC = Codec.STRING.comapFlatMap(s -> {
            for (var v : values()) if (v.name.equals(s)) return DataResult.success(v);
            return DataResult.error(() -> "Unknown name target: " + s);
        }, t -> t.name);

        Target(String name) { this.name = name; }
    }

    public static final MapCodec<SetNameFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
            Component.CODEC.optionalFieldOf("name").forGetter(f -> f.name),
            LootContext.EntityTarget.CODEC.optionalFieldOf("entity").forGetter(f -> f.resolutionContext),
            Target.CODEC.optionalFieldOf("target", Target.CUSTOM_NAME).forGetter(f -> f.target)
    )).apply(i, SetNameFunction::new));

    private final Optional<Component> name;
    private final Optional<LootContext.EntityTarget> resolutionContext;
    private final Target target;

    private SetNameFunction(List<LootItemCondition> conditions, Optional<Component> name,
                            Optional<LootContext.EntityTarget> resolutionContext, Target target) {
        super(conditions);
        this.name = name;
        this.resolutionContext = resolutionContext;
        this.target = target;
    }

    public static LootItemConditionalFunction.Builder<?> setName(String name, Target target) {
        return simpleBuilder(c -> new SetNameFunction(c, Optional.of(Component.literal(name)), Optional.empty(), target));
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        return Runtime.run(stack, name, target);
    }

    private static final class Runtime {
        static ItemStack run(ItemStack stack, Optional<Component> name, Target target) {
            if (stack == null || name.isEmpty()) return stack;
            var type = target == Target.ITEM_NAME ? DataComponents.ITEM_NAME : DataComponents.CUSTOM_NAME;
            ((MutableDataComponentHolder) stack).set(type, name.get());
            return stack;
        }
    }

    @Override
    public Set<ContextKey<?>> getReferencedContextParams() {
        return resolutionContext.map(t -> Set.<ContextKey<?>>of(t.getParam())).orElse(Set.of());
    }

    @Override public LootItemFunctionType<SetNameFunction> getType() { return LootRegistries.SET_NAME; }
}
