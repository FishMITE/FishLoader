package org.moddedmite.fishloader.builtin.legacy.game.mixin.registry;

import net.minecraft.Entity;
import net.minecraft.EntityList;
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

import java.util.Collections;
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
            fishloader$recordEntity(namespaces, keys, type, namespace, name, id);
            addMapping(type, name, id);
        }, (type, namespace, name, id, primary, secondary) -> {
            fishloader$recordEntity(namespaces, keys, type, namespace, name, id);
            addMapping(type, name, id, primary, secondary);
        }));
        EntityUtil.initEntityNamespaceMap(Collections.unmodifiableMap(namespaces));
    }

    @Unique
    private static void fishloader$recordEntity(Map<Class<? extends Entity>, WriteLockField<String>> namespaces,
                                                LegacyTypeNames keys, Class<? extends Entity> type, String namespace, String name, int id) {
        var previous = namespaces.get(type);
        if (previous != null) {
            throw new IllegalArgumentException("Duplicate entity " + type.getName() + " in namespaces "
                    + previous.get() + " and " + namespace + " (ID " + id + ")");
        }
        if (id <= 0 || id > Short.MAX_VALUE || EntityList.getClassFromID(id) != null
                || classToStringMapping.containsKey(type) || stringToClassMapping.containsKey(name)) {
            throw new IllegalArgumentException("Invalid or occupied entity mapping " + name + " at ID " + id);
        }
        var key = keys.resolve(namespace, name);
        if (stringToClassMapping.containsKey(key.toString())) throw new IllegalArgumentException("Occupied " + key);
        LegacyTypes.of(Entity.class).register(type, key, name, id);
        namespaces.put(type, WriteLockField.createLocked(namespace));
        stringToClassMapping.put(key.toString(), type);
    }
}
