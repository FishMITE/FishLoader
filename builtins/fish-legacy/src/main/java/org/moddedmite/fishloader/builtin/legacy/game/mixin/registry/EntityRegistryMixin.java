package org.moddedmite.fishloader.builtin.legacy.game.mixin.registry;

import net.minecraft.Entity;
import net.minecraft.EntityList;
import net.xiaoyu233.fml.FishLoader;
import net.xiaoyu233.fml.reload.event.EntityRegisterEvent;
import net.xiaoyu233.fml.reload.event.RegistrationDispatcher;
import net.xiaoyu233.fml.reload.utils.EntityUtil;
import net.xiaoyu233.fml.util.WriteLockField;
import org.moddedmite.fishloader.builtin.highway.api.LegacyTypes;
import org.moddedmite.fishloader.builtin.legacy.game.LegacyTypeNames;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.Map;

@Mixin(EntityList.class)
public class EntityRegistryMixin {
    @Shadow private static Map<String, Class<?>> stringToClassMapping;
    @Shadow private static Map<Class<?>, String> classToStringMapping;

    @Shadow
    private static void addMapping(Class par0Class, String par1Str, int par2) {}

    @Shadow
    private static void addMapping(Class par0Class, String par1Str, int par2, int par3, int par4) {}

    @Inject(method = "<clinit>",at = @At("RETURN"))
    private static void injectClinit(CallbackInfo ci){
        Map<Class<? extends Entity>, WriteLockField<String>> namespaces = new HashMap<>();
        var keys = new LegacyTypeNames("entities");
        RegistrationDispatcher.post(new EntityRegisterEvent((type, namespace, name, id) -> {
            LegacyTypes.of(Entity.class).checkOpen();
            int runtimeId = fishloader$nextRuntimeId();
            fishloader$recordEntity(namespaces, keys, type, name, runtimeId);
            addMapping(type, keys.resolve(type, name).toString(), runtimeId);
            stringToClassMapping.put(name, type);
        }, (type, namespace, name, id, primary, secondary) -> {
            LegacyTypes.of(Entity.class).checkOpen();
            int runtimeId = fishloader$nextRuntimeId();
            fishloader$recordEntity(namespaces, keys, type, name, runtimeId);
            addMapping(type, keys.resolve(type, name).toString(), runtimeId, primary, secondary);
            stringToClassMapping.put(name, type);
        }));
        EntityUtil.initEntityNamespaceMap(java.util.Collections.unmodifiableMap(namespaces));
    }

    @Unique
    private static int fishloader$nextRuntimeId() {
        for (int id = 541; id <= Short.MAX_VALUE; id++) {
            if (EntityList.getClassFromID(id) == null) return id;
        }
        throw new IllegalStateException("No free internal entity slot for a legacy registration");
    }

    @Unique
    private static void fishloader$recordEntity(Map<Class<? extends Entity>, WriteLockField<String>> namespaces,
                                                LegacyTypeNames keys, Class<? extends Entity> type, String name, int id) {
        var previous = namespaces.get(type);
        if (previous != null) {
            throw new IllegalArgumentException("Duplicate entity " + type.getName() + " in namespaces "
                    + previous.get() + " and " + FishLoader.getModIdForClass(type).orElse("unknown") + " (slot " + id + ")");
        }
        if (id <= 0 || id > Short.MAX_VALUE || EntityList.getClassFromID(id) != null
                || classToStringMapping.containsKey(type) || stringToClassMapping.containsKey(name)) {
            throw new IllegalArgumentException("Invalid or occupied entity mapping " + name + " at ID " + id);
        }
        var key = keys.resolve(type, name);
        if (stringToClassMapping.containsKey(key.toString())) throw new IllegalArgumentException("Occupied " + key);
        LegacyTypes.of(Entity.class).register(type, key, name, id);
        namespaces.put(type, WriteLockField.createLocked(key.getNamespace()));
        stringToClassMapping.put(key.toString(), type);
    }
}
