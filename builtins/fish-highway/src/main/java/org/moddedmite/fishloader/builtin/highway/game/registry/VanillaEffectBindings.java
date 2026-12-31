package org.moddedmite.fishloader.builtin.highway.game.registry;

import net.minecraft.Curse;
import net.minecraft.Enchantment;
import net.minecraft.MapColor;
import net.minecraft.Material;
import net.minecraft.MaterialLiquid;
import net.minecraft.Potion;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static net.minecraft.core.registries.BuiltInRegistries.CURSE;
import static net.minecraft.core.registries.BuiltInRegistries.NATIVE_ENCHANTMENT;
import static net.minecraft.core.registries.BuiltInRegistries.MATERIAL;
import static net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT;

/** Bind the already-created R196 effect objects without changing their numeric slots. */
final class VanillaEffectBindings {
    private static final Set<String> VANILLA_EFFECTS = Set.of("move_speed", "move_slowdown", "dig_speed",
            "dig_slowdown", "damage_boost", "heal", "harm", "jump", "confusion", "regeneration",
            "resistance", "fire_resistance", "water_breathing", "invisibility", "blindness", "night_vision",
            "hunger", "weakness", "poison", "wither");
    private static final Set<String> VANILLA_ENCHANTMENTS = Set.of("protection", "fire_protection",
            "feather_falling", "blast_protection", "projectile_protection", "respiration", "aqua_affinity",
            "thorns", "sharpness", "smite", "bane_of_arthropods", "knockback", "fire_aspect", "looting",
            "efficiency", "silk_touch", "unbreaking", "fortune", "power", "punch", "flame", "infinity");

    private VanillaEffectBindings() {}

    static void bootstrap() {
        bindMaterials();
        net.minecraft.world.item.alchemy.Potion.bootstrap();
        bindArray(Potion.class, Potion.potionTypes, MOB_EFFECT, "mob_effect", VANILLA_EFFECTS);
        bindArray(Enchantment.class, Enchantment.enchantmentsList, NATIVE_ENCHANTMENT, "enchantment", VANILLA_ENCHANTMENTS);
        bindArray(Curse.class, Curse.cursesList, CURSE, "curse", Set.of());
    }

    private static void bindMaterials() {
        var fields = fieldsByIdentity(Material.class);
        var seen = new HashSet<Material>();
        for (int id = 0; id < Material.num_materials; id++) {
            Material value = Material.materials[id];
            if (value == null || !seen.add(value)) continue;
            String rawName = value.toString();
            if (rawName == null || rawName.isEmpty()) rawName = canonicalField(fields.get(value));
            else rawName = snakeCase(rawName).toLowerCase(Locale.ROOT);
            if (rawName == null || rawName.isEmpty()) rawName = "material_" + id;
            Registry.register(MATERIAL, Identifier.fromNamespaceAndPath("mite", rawName), value);
        }
        Registry.register(MATERIAL, Identifier.fromNamespaceAndPath("fish", "liquid"),
                new MaterialLiquid("fish_liquid", MapColor.waterColor));
    }

    private static <T> void bindArray(Class<?> owner, T[] values, Registry<T> registry, String fallbackPrefix,
                                      Set<String> vanillaNames) {
        var fields = fieldsByIdentity(owner);
        var seen = new HashSet<T>();
        for (int id = 0; id < values.length; id++) {
            T value = values[id];
            if (value == null || numericId(value) != id || !seen.add(value)) continue;
            String fieldName = fields.get(value);
            String rawName = canonicalField(fieldName);
            if (rawName == null && value instanceof Potion potion) rawName = pathFromName(potion.getName(), "potion.");
            if (rawName == null && value instanceof Enchantment enchantment) rawName = pathFromName(enchantment.getName(), "enchantment.");
            if (rawName == null) rawName = fallbackPrefix + "_" + id;
            String namespace = vanillaNames.contains(rawName) ? "minecraft" : "mite";
            if (value instanceof Potion) rawName = switch (rawName) {
                case "move_speed" -> "speed";
                case "move_slowdown" -> "slowness";
                case "dig_speed" -> "haste";
                case "dig_slowdown" -> "mining_fatigue";
                case "damage_boost" -> "strength";
                case "heal" -> "instant_health";
                case "harm" -> "instant_damage";
                case "jump" -> "jump_boost";
                case "confusion" -> "nausea";
                default -> rawName;
            };
            Registry.register(registry, Identifier.fromNamespaceAndPath(namespace, rawName), value);
        }
    }

    private static int numericId(Object value) {
        if (value instanceof Potion potion) return potion.getId();
        if (value instanceof Enchantment enchantment) return enchantment.effectId;
        return ((Curse) value).id;
    }

    private static Map<Object, String> fieldsByIdentity(Class<?> owner) {
        var result = new HashMap<Object, String>();
        for (Field field : owner.getFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != owner) continue;
            try {
                Object value = field.get(null);
                if (value != null && !field.getName().startsWith("field_")) result.putIfAbsent(value, field.getName());
            } catch (IllegalAccessException exception) {
                throw new IllegalStateException("Cannot read built-in field " + field, exception);
            }
        }
        return result;
    }

    private static String canonicalField(String field) {
        if (field == null || field.startsWith("field_")) return null;
        return snakeCase(field).toLowerCase(Locale.ROOT);
    }

    private static String pathFromName(String name, String prefix) {
        if (name == null || !name.startsWith(prefix) || name.length() == prefix.length()) return null;
        return snakeCase(name.substring(prefix.length())).toLowerCase(Locale.ROOT);
    }

    private static String snakeCase(String name) {
        return name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").replace('.', '_').replace(' ', '_');
    }
}
