package org.moddedmite.fishloader.builtin.highway.game.item;

import java.util.*;
import net.minecraft.*;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.item.component.*;
import static net.minecraft.core.component.DataComponents.*;
import static net.minecraft.core.registries.BuiltInRegistries.POTION;

/** Native R196 editors and recipes mutate nested lists directly. Translate at the stack boundary. */
final class SpecialItems {
    private SpecialItems() {}
    private static final List<String> BOOK = List.of("pages","title","author","generation","resolved");
    private static final List<String> KEYS = List.of("Fireworks","Explosion","CustomPotionEffects",
            "CustomPotionColor","HighwayPotion","Decorations");

    static void strip(NBTTagCompound root) {
        KEYS.forEach(root::removeTag);
        if (root.hasKey("pages")) BOOK.forEach(root::removeTag);
    }

    private static <T extends NBTBase> List<T> entries(NBTTagCompound root, String key, Class<T> type, int max) {
        if (!root.hasKey(key)) return List.of();
        if (!(root.getTag(key) instanceof NBTTagList list) || list.tagCount() > max)
            throw new IllegalArgumentException("Invalid list " + key);
        var result = new ArrayList<T>(list.tagCount());
        for (int i = 0; i < list.tagCount(); i++) {
            if (!type.isInstance(list.tagAt(i))) throw new IllegalArgumentException("Invalid " + key + " entry " + i);
            result.add(type.cast(list.tagAt(i)));
        }
        return result;
    }

    static void read(NBTTagCompound root, DataComponentMap.Builder out, int potionSubtype) {
        if (root.hasKey("pages")) {
            var pages = entries(root, "pages", NBTTagString.class, 100).stream().map(s -> s.data).toList();
            if (root.hasKey("title") || root.hasKey("author"))
                out.set(WRITTEN_BOOK_CONTENT, new WrittenBookContent(root.getString("title"), root.getString("author"),
                        root.getInteger("generation"), pages, root.getBoolean("resolved")));
            else out.set(WRITABLE_BOOK_CONTENT, new WritableBookContent(pages));
        }
        if (root.hasKey("Fireworks")) {
            var rocket = root.getCompoundTag("Fireworks");
            var stars = entries(rocket, "Explosions", NBTTagCompound.class, 256).stream().map(SpecialItems::star).toList();
            out.set(FIREWORKS, new Fireworks(rocket.getByte("Flight"), stars));
        }
        if (root.hasKey("Explosion")) out.set(FIREWORK_EXPLOSION, star(root.getCompoundTag("Explosion")));
        if (root.hasKey("Decorations")) {
            var markers = new LinkedHashMap<String, MapDecorations.Entry>();
            for (var tag : entries(root, "Decorations", NBTTagCompound.class, 256))
                markers.put(tag.getString("id"), new MapDecorations.Entry(tag.getByte("type") & 15,
                        tag.getDouble("x"), tag.getDouble("z"), tag.getDouble("rot")));
            out.set(MAP_DECORATIONS, new MapDecorations(markers));
        }
        if (root.hasKey("CustomPotionEffects") || root.hasKey("HighwayPotion") || root.hasKey("CustomPotionColor")) {
            var effects = new ArrayList<StatusEffect>();
            for (var tag : entries(root, "CustomPotionEffects", NBTTagCompound.class, 256)) {
                var potion = POTION.byId(tag.getByte("Id") & 255);
                if (potion == null) throw new IllegalArgumentException("Unknown potion effect");
                effects.add(new StatusEffect(POTION.getKey(potion), tag.getInteger("Duration"),
                        tag.getByte("Amplifier") & 255, tag.getBoolean("Ambient")));
            }
            // Native CustomPotionEffects replaces the recipe. A tint alone leaves the bottle's recipe intact.
            var formula = number(root, "HighwayPotion");
            if (formula.isEmpty() && potionSubtype >= 0 && !root.hasKey("CustomPotionEffects"))
                formula = Optional.of(potionSubtype);
            out.set(POTION_CONTENTS, new PotionContents(formula, number(root,"CustomPotionColor"), effects));
        }
    }

    private static Optional<Integer> number(NBTTagCompound tag, String key) {
        return tag.hasKey(key) ? Optional.of(tag.getInteger(key)) : Optional.empty();
    }

    private static FireworkExplosion star(NBTTagCompound tag) {
        int type = tag.getByte("Type");
        var shapes = FireworkExplosion.Shape.values();
        if (type < 0 || type >= shapes.length) throw new IllegalArgumentException("Invalid firework shape");
        return new FireworkExplosion(shapes[type], Arrays.stream(tag.getIntArray("Colors")).boxed().toList(),
                Arrays.stream(tag.getIntArray("FadeColors")).boxed().toList(), tag.getBoolean("Trail"), tag.getBoolean("Flicker"));
    }

    private static NBTTagCompound star(FireworkExplosion star) {
        var tag = new NBTTagCompound();
        tag.setByte("Type", (byte)star.shape().ordinal());
        tag.setIntArray("Colors", star.colors().stream().mapToInt(Integer::intValue).toArray());
        if (!star.fadeColors().isEmpty()) tag.setIntArray("FadeColors", star.fadeColors().stream().mapToInt(Integer::intValue).toArray());
        if (star.hasTrail()) tag.setBoolean("Trail", true);
        if (star.hasTwinkle()) tag.setBoolean("Flicker", true);
        return tag;
    }

    static void write(NBTTagCompound root, DataComponentMap map, int potionSubtype) {
        var signed = map.get(WRITTEN_BOOK_CONTENT);
        var editable = map.get(WRITABLE_BOOK_CONTENT);
        if (signed != null || editable != null) {
            var pages = new NBTTagList("pages");
            for (String page : signed == null ? editable.pages() : signed.pages()) pages.appendTag(new NBTTagString("", page));
            root.setTag("pages", pages);
            if (signed != null) {
                root.setString("title", signed.title());
                root.setString("author", signed.author());
                root.setInteger("generation", signed.generation());
                root.setBoolean("resolved", signed.resolved());
            }
        }
        if (map.has(FIREWORK_EXPLOSION)) root.setCompoundTag("Explosion", star(map.get(FIREWORK_EXPLOSION)));
        var rocket = map.get(FIREWORKS);
        if (rocket != null) {
            var data = new NBTTagCompound();
            data.setByte("Flight", (byte)rocket.flightDuration());
            var explosions = new NBTTagList("Explosions");
            for (var star : rocket.explosions()) explosions.appendTag(star(star));
            if (explosions.tagCount() > 0) data.setTag("Explosions", explosions);
            root.setCompoundTag("Fireworks", data);
        }
        var markers = map.get(MAP_DECORATIONS);
        if (markers != null) {
            var list = new NBTTagList("Decorations");
            markers.decorations().forEach((id, marker) -> {
                var tag = new NBTTagCompound();
                tag.setString("id", id);
                tag.setByte("type", (byte)marker.type());
                tag.setDouble("x", marker.x());
                tag.setDouble("z", marker.z());
                tag.setDouble("rot", marker.rotation());
                list.appendTag(tag);
            });
            root.setTag("Decorations", list);
        }
        var potion = map.get(POTION_CONTENTS);
        if (potion != null && !potion.isBase(potionSubtype)) {
            potion.potion().ifPresent(v -> root.setInteger("HighwayPotion", v));
            potion.customColor().ifPresent(v -> root.setInteger("CustomPotionColor", v));
            var list = new NBTTagList("CustomPotionEffects");
            for (var effect : potion.customEffects())
                list.appendTag(effect.create().writeCustomPotionEffectToNBT(new NBTTagCompound()));
            root.setTag("CustomPotionEffects", list);
        }
    }
}
