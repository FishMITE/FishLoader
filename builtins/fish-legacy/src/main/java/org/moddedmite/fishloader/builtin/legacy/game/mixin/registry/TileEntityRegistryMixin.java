package org.moddedmite.fishloader.builtin.legacy.game.mixin.registry;

import net.minecraft.TileEntity;
import net.xiaoyu233.fml.reload.event.RegistrationDispatcher;
import net.xiaoyu233.fml.reload.event.TileEntityRegisterEvent;
import org.moddedmite.fishloader.builtin.highway.api.LegacyTypes;
import org.moddedmite.fishloader.builtin.legacy.game.LegacyTypeNames;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

@Mixin(TileEntity.class)
public abstract class TileEntityRegistryMixin {
    @Shadow private static Map<String, Class<?>> nameToClassMap;
    @Shadow private static Map<Class<?>, String> classToNameMap;

    @Shadow
    protected static void addMapping(Class<?> par0Class, String par1Str) {

    }

    @Inject(method = "<clinit>", at = @At("RETURN"))
    private static void injectRegister(CallbackInfo callbackInfo){
        var keys = new LegacyTypeNames("block-entities");
        RegistrationDispatcher.post(new TileEntityRegisterEvent(new TileEntityRegisterEvent.TileEntityRegisterer() {
            @Override
            public <E extends TileEntity> void register(Class<E> clazz, String name) {
                var key = keys.resolve("legacy", name);
                if (classToNameMap.containsKey(clazz) || nameToClassMap.containsKey(name)
                        || nameToClassMap.containsKey(key.toString())) {
                    throw new IllegalArgumentException("Occupied block entity mapping " + name);
                }
                LegacyTypes.of(TileEntity.class).register(clazz, key, name, -1);
                addMapping(clazz, name);
                nameToClassMap.put(key.toString(), clazz);
            }
        }));
    }
}
