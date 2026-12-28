package org.moddedmite.fishloader.builtin.highway.game.entity;

import net.minecraft.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.event.entity.*;
import org.moddedmite.fishloader.api.event.ModEvents;

public final class LivingAttributes {
    private static volatile LivingAttributes active;
    private final Map<EntityType<?>, Map<Attribute, Double>> defaults = new LinkedHashMap<>();
    private final Set<EntityType<?>> created = new HashSet<>();
    private final Set<Map.Entry<EntityType<?>, Attribute>> overrides = new HashSet<>();
    private Thread owner = Thread.currentThread();
    private boolean creating = true;
    private LivingAttributes() {}

    public static void initialize() {
        var names = new TreeMap<String, Attribute>(String.CASE_INSENSITIVE_ORDER);
        for (var a : BuiltInRegistries.ATTRIBUTE) {
            String name = a.getAttributeUnlocalizedName();
            if (name.isBlank() || a.getShouldWatch() && name.length() > 64 || !Double.isFinite(a.getDefaultValue())
                    || a.clampValue(a.getDefaultValue()) != a.getDefaultValue())
                throw new IllegalArgumentException("Invalid attribute " + name);
            checkName(names, name, a);
            if (a instanceof RangedAttribute r && r.func_111116_f() != null) checkName(names, r.func_111116_f(), a);
        }
        var data = new LivingAttributes();
        var classes = new IdentityHashMap<Object, Class<?>>();
        VanillaEntityBindings.collectBindings(classes);
        LegacyEntityBindings.collectBindings(classes);
        EntityBindings.collectBindings(classes);
        for (var type : BuiltInRegistries.ENTITY_TYPE)
            if (EntityLivingBase.class.isAssignableFrom(classes.getOrDefault(type, Object.class)))
                data.defaults.put(type, new LinkedHashMap<>());
        data.defaults.put(EntityTypes.PLAYER, new LinkedHashMap<>());
        try {
            ModEvents.broadcast(() -> new EntityAttributeCreationEvent(data));
            data.creating = false;
            ModEvents.broadcast(() -> new EntityAttributeModificationEvent(data));
        } finally { data.owner = null; }
        active = data;
    }

    private static void checkName(Map<String, Attribute> names, String name, Attribute a) {
        var old = names.putIfAbsent(name, a);
        if (old != null && old != a) throw new IllegalArgumentException("Attribute name collision " + name
                + ": " + BuiltInRegistries.ATTRIBUTE.getKey(old) + " / " + BuiltInRegistries.ATTRIBUTE.getKey(a));
    }

    public List<EntityType<?>> types() { return List.copyOf(defaults.keySet()); }
    public boolean has(EntityType<?> type, Attribute a) { return defaults.containsKey(type) && defaults.get(type).containsKey(a); }
    public void put(EntityType<?> type, AttributeSupplier values) {
        if (owner != Thread.currentThread() || !creating || !defaults.containsKey(type) || !created.add(type))
            throw new IllegalArgumentException("Invalid or duplicate attribute template " + type.key());
        values.values().forEach((a, v) -> {
            insert(type, a, v);
            overrides.add(Map.entry(type, a));
        });
    }
    public void add(EntityType<?> type, Attribute a, double value) {
        if (owner != Thread.currentThread() || creating) throw new IllegalStateException("Attribute modification closed");
        insert(type, a, value);
    }
    private void insert(EntityType<?> type, Attribute a, double value) {
        var map = defaults.get(type);
        if (map == null || BuiltInRegistries.ATTRIBUTE.getKey(a) == null || !Double.isFinite(value)
                || a.clampValue(value) != value || map.containsKey(a) && map.get(a) != value)
            throw new IllegalArgumentException("Invalid attribute " + a.getAttributeUnlocalizedName() + " on " + type.key());
        map.put(a, value);
    }

    public static void apply(EntityLivingBase entity, boolean initial) {
        var data = active;
        if (data == null) return;
        var type = EntityBindings.entity(entity.getClass());
        var values = data.defaults.get(type);
        if (values != null) values.forEach((a, v) -> {
            if (entity.getEntityAttribute(a) == null || initial && data.overrides.contains(Map.entry(type, a)))
                entity.setEntityAttribute(a, v);
        });
    }

    public static List<String> layout() {
        var rows = new TreeSet<String>();
        for (var a : BuiltInRegistries.ATTRIBUTE) if (a.getShouldWatch()) {
            var name = BuiltInRegistries.ATTRIBUTE.getKey(a) + "|" + a.getAttributeUnlocalizedName();
            rows.add(name + "|" + a.getDefaultValue() + "|" + a.clampValue(-Double.MAX_VALUE) + "|" + a.clampValue(Double.MAX_VALUE));
            active.defaults.forEach((type, map) -> {
                if (map.containsKey(a)) rows.add(name + "|" + type.key().identifier() + "|" + map.get(a)
                        + "|" + active.overrides.contains(Map.entry(type, a)));
            });
        }
        return List.copyOf(rows);
    }
}
