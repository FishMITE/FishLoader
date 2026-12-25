package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.TileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Map;

@Mixin(TileEntity.class)
public interface TileEntityAccessor {
    @Accessor("nameToClassMap")
    static Map<String, Class<?>> names() { throw new AssertionError(); }

    @Accessor("classToNameMap")
    static Map<Class<?>, String> classes() { throw new AssertionError(); }

    @Invoker("addMapping")
    static void bind(Class<?> type, String name) { throw new AssertionError(); }
}
