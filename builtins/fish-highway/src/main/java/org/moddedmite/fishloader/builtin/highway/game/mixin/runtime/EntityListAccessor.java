package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.EntityList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Map;

@Mixin(EntityList.class)
public interface EntityListAccessor {
    @Accessor("stringToClassMapping")
    static Map<String, Class<?>> names() { throw new AssertionError(); }

    @Accessor("classToStringMapping")
    static Map<Class<?>, String> classes() { throw new AssertionError(); }

    @Invoker("addMapping")
    static void bind(Class<?> type, String name, int id) { throw new AssertionError(); }
}
