package org.moddedmite.fishloader.builtin.highway.game.item;

import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import static net.minecraft.core.registries.BuiltInRegistries.POTION;
import net.minecraft.server.network.Filterable;
import java.util.*;
import net.minecraft.*;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.item.component.*;
import static net.minecraft.core.component.DataComponents.*;
import static net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT;

/** Native R196 editors and recipes mutate nested lists directly. Translate at the stack boundary. */
final class SpecialItems {
    private SpecialItems() {}

    private static final List<String> MARKERS = List.of("player", "frame", "red_marker", "blue_marker",
            "target_x", "target_point", "player_off_map", "player_off_limits", "mansion", "monument",
            "banner_white", "banner_orange", "banner_magenta", "banner_light_blue", "banner_yellow", "banner_lime");

    private static final List<String> BOOK = List.of("pages","title","author","generation","resolved");
    private static final List<String> KEYS = List.of("Fireworks","Explosion","CustomPotionEffects",
            "CustomPotionColor","HighwayPotion","HighwayPotionName","Decorations");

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
            var pages = entries(root, "pages", NBTTagString.class, root.hasKey("author") ? Integer.MAX_VALUE : 100).stream().map(s -> s.data).toList();
            if (root.hasKey("title") || root.hasKey("author"))
                out.set(WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(root.getString("title")), root.getString("author"),
                        root.getInteger("generation"), pages.stream().map(Component::literal).map(Filterable::passThrough).toList(), root.getBoolean("resolved")));
            else out.set(WRITABLE_BOOK_CONTENT, new WritableBookContent(pages.stream().map(Filterable::passThrough).toList()));
        }
        if (root.hasKey("Fireworks")) {
            var rocket = root.getCompoundTag("Fireworks");
            var stars = entries(rocket, "Explosions", NBTTagCompound.class, 256).stream().map(SpecialItems::star).toList();
            out.set(FIREWORKS, new Fireworks(rocket.getByte("Flight") & 255, stars));
        }
        if (root.hasKey("Explosion")) out.set(FIREWORK_EXPLOSION, star(root.getCompoundTag("Explosion")));
        if (root.hasKey("Decorations")) {
            var markers = new LinkedHashMap<String, MapDecorations.Entry>();
            for (var tag : entries(root, "Decorations", NBTTagCompound.class, 256))
                markers.put(tag.getString("id"), new MapDecorations.Entry(net.minecraft.resources.Identifier.parse(tag.hasKey("marker")
                        ? tag.getString("marker") : MARKERS.get(tag.getByte("type") & 15)),
                        tag.getDouble("x"), tag.getDouble("z"), (float)tag.getDouble("rot")));
            out.set(MAP_DECORATIONS, new MapDecorations(markers));
        }
        if (root.hasKey("CustomPotionEffects") || root.hasKey("HighwayPotion") || root.hasKey("CustomPotionColor")) {
            var effects = new ArrayList<MobEffectInstance>();
            for (var tag : entries(root, "CustomPotionEffects", NBTTagCompound.class, 256)) {
                int slot = tag.getByte("Id") & 255;
                var potion = tag.hasKey("id") ? MOB_EFFECT.getValueOrThrow(Identifier.parse(tag.getString("id")))
                        : slot <= 23 ? MOB_EFFECT.byId(slot) : null;
                if (potion == null) throw new IllegalArgumentException("Unknown potion effect");
                effects.add(new MobEffectInstance(MOB_EFFECT.wrapAsHolder(potion), tag.getInteger("Duration"),
                        tag.getByte("Amplifier") & 255, tag.getBoolean("Ambient"),
                        !tag.hasKey("ShowParticles") || tag.getBoolean("ShowParticles"),
                        !tag.hasKey("ShowIcon") || tag.getBoolean("ShowIcon")));
            }
            // Native CustomPotionEffects replaces the recipe. A tint alone leaves the bottle's recipe intact.
            var base = root.getTag("HighwayPotion") instanceof NBTTagString name
                    ? Optional.of(POTION.wrapAsHolder(POTION.getValueOrThrow(Identifier.parse(name.data))))
                    : NativePotions.fromNative(number(root, "HighwayPotion").orElse(
                            root.hasKey("CustomPotionEffects") ? -1 : potionSubtype));
            out.set(POTION_CONTENTS, new PotionContents(base,
                    number(root,"CustomPotionColor"), effects, root.hasKey("HighwayPotionName")
                    ? Optional.of(root.getString("HighwayPotionName")) : Optional.empty()));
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
            if (signed == null) editable.pages().forEach(page -> pages.appendTag(new NBTTagString("", page.raw())));
            else signed.pages().forEach(page -> pages.appendTag(new NBTTagString("", page.raw().getString())));
            root.setTag("pages", pages);
            if (signed != null) {
                root.setString("title", signed.title().raw());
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
                tag.setString("marker", marker.type().toString());
                tag.setByte("type", (byte)Math.max(0, MARKERS.indexOf(marker.type().getPath())));
                tag.setDouble("x", marker.x());
                tag.setDouble("z", marker.z());
                tag.setDouble("rot", marker.rotation());
                list.appendTag(tag);
            });
            root.setTag("Decorations", list);
        }
        var potion = map.get(POTION_CONTENTS);
        if (potion != null && !potion.isBase(potionSubtype)) {
            potion.potion().ifPresent(v -> root.setString("HighwayPotion", POTION.getKey(v.value()).toString()));
            potion.customName().ifPresent(name -> root.setString("HighwayPotionName", name));
            potion.customColor().ifPresent(v -> root.setInteger("CustomPotionColor", v));
            var list = new NBTTagList("CustomPotionEffects");
            for (var effect : potion.customEffects()) {
                var tag = effect.writeCustomPotionEffectToNBT(new NBTTagCompound());
                tag.setString("id", MOB_EFFECT.getKey(effect.getEffect().value()).toString());
                tag.setInteger("Duration", effect.getDuration());
                tag.setBoolean("ShowParticles", effect.isVisible());
                tag.setBoolean("ShowIcon", effect.showIcon());
                list.appendTag(tag);
            }
            root.setTag("CustomPotionEffects", list);
        }
    }
}
