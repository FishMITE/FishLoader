package org.moddedmite.fishloader.builtin.highway.game;

import com.mojang.serialization.JsonOps;
import java.io.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.xiaoyu233.fml.FishLoader;
import org.moddedmite.fishloader.builtin.highway.api.AdvancementDefinition;
import org.moddedmite.fishloader.builtin.highway.api.AdvancementDefinition.Display;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

/** Server-owned progress. Parents describe the tree, not prerequisites. */
public final class AdvancementPacks {
    private static final Set<String> enabled = new TreeSet<>();
    private record Goal(Identifier id, AdvancementDefinition definition, String name) {}
    private static final Map<Item,List<Goal>> inventory = new IdentityHashMap<>();
    private static final Map<Identifier,List<Goal>> crafted = new HashMap<>();

    private static Map<Identifier,AdvancementDefinition> definitions = Map.of();
    private static List<Identifier> order = List.of();
    public static Map<Identifier,AdvancementDefinition> definitions() { return definitions; }
    public static List<Identifier> order() { return order; }

    public static List<String> manifest() {
        var result = new ArrayList<String>();
        result.add("fish:advancements/2");
        definitions.forEach((id, value) -> {
            result.add(id.toString());
            result.add(AdvancementDefinition.CODEC.encodeStart(JsonOps.INSTANCE, value).getOrThrow().toString());
        });
        return result;
    }

    private AdvancementPacks() {}

    public static void enable(String mod) {
        RegistryBootstrap.checkWritable();
        enabled.add(Objects.requireNonNull(mod));
    }

    static void install() {
        if (enabled.isEmpty()) return;
        var roots = FishLoader.dataRoots();
        var values = new TreeMap<Identifier, AdvancementDefinition>();
        for (var mod : enabled) {
            if (!roots.containsKey(mod)) throw new IllegalArgumentException("Missing data root for " + mod);
            for (var root : roots.get(mod)) {
                try {
                    DataFiles.read(mod, root, "advancement", (id, origin, json) -> {
                        var codec = AdvancementDefinition.CODEC;
                        var value = codec.parse(JsonOps.INSTANCE, json).getOrThrow();
                        // A hand-written display may explicitly specify the defaults omitted by DFU.
                        var canonical = codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow().getAsJsonObject();
                        var display = canonical.getAsJsonObject("display");
                        var input = json.getAsJsonObject("display");
                        if (input.has("frame")) display.addProperty("frame", value.display().frame().key());
                        if (input.has("hidden")) display.addProperty("hidden", value.display().hidden());
                        if (input.has("show_toast")) display.addProperty("show_toast", value.display().showToast());
                        if (input.has("announce_to_chat")) display.addProperty("announce_to_chat", value.display().announceToChat());
                        if (!canonical.equals(json))
                            throw new IllegalArgumentException("Unsupported advancement fields " + id);
                        if (values.putIfAbsent(id, value) != null) throw new IllegalArgumentException("Duplicate " + id);
                    });
                } catch (IOException ex) { throw new UncheckedIOException(ex); }
            }
        }
        AdvancementDefinition.validate(values);
        values.forEach((id, value) -> {
            value.display().icon().ifPresent(ITEM::getValueOrThrow);
            for (var recipe : value.recipes()) if (!CraftingPacks.hasRecipe(recipe))
                throw new IllegalArgumentException(id + " unlocks missing recipe " + recipe);
            value.criteria().forEach((name, c) -> {
                var goal = new Goal(id, value, name);
                if (c.trigger().equals("minecraft:inventory_changed")) {
                    inventory.computeIfAbsent(ITEM.getValueOrThrow(c.target()), k -> new ArrayList<>()).add(goal);
                } else {
                    if (!CraftingPacks.craftable(c.target())) throw new IllegalArgumentException(id + " requires crafting " + c.target());
                    crafted.computeIfAbsent(c.target(), k -> new ArrayList<>()).add(goal);
                }
            });
        });
        definitions = Collections.unmodifiableMap(values);
        order = List.copyOf(values.keySet());
    }

    public interface Holder { Progress highway$progress(); }

    public static final class Progress {
        private static final String KEY = "fish:advancements";
        private NBTTagCompound data = new NBTTagCompound();

        private boolean initial = true;
        private final Set<Identifier> dirty = new LinkedHashSet<>();
        private final Set<Identifier> toasts = new HashSet<>();

        public void read(NBTTagCompound player) {
            initial = true;
            dirty.clear();
            toasts.clear();
            data = (NBTTagCompound) player.getCompoundTag(KEY).copy();
        }

        public void write(NBTTagCompound player) {
            if (data.hasKey("version")) player.setCompoundTag(KEY, (NBTTagCompound)data.copy());
        }

        private int count(Identifier id) {
            if (data.getInteger("version") != 1) return 0;
            var entry = data.getCompoundTag("entries").getCompoundTag(id.toString());
            var groups = definitions.get(id).requirements();
            if (entry.getBoolean("done")) return groups.size();
            var earned = entry.getCompoundTag("criteria");
            return (int)groups.stream().filter(group -> group.stream().anyMatch(earned::getBoolean)).count();
        }

        public void flush(Consumer<Packet250CustomPayload> send) {
            if (order.isEmpty() || (!initial && dirty.isEmpty())) return;
            AdvancementSync.send(initial ? order : dirty, this::count, toasts, send);
            initial = false;
            dirty.clear();
            toasts.clear();
        }

        public boolean unlocked(Identifier recipe) {
            return data.getInteger("version") == 1 && data.getCompoundTag("recipes").getBoolean(recipe.toString());
        }

        public void obtained(Item item, Consumer<String> notify) { grant(inventory.get(item), display -> notify.accept(display.title())); }
        public void crafted(IRecipe recipe, Consumer<String> notify) {
            grant(crafted.get(CraftingPacks.recipeId(recipe)), display -> notify.accept(display.title()));
        }

        private static NBTTagCompound child(NBTTagCompound tag, String key) {
            if (!tag.hasKey(key)) tag.setCompoundTag(key, new NBTTagCompound());
            return tag.getCompoundTag(key);
        }

        private void grant(List<Goal> goals, Consumer<Display> announce) {
            if (goals == null) return;
            if (!data.hasKey("version")) data.setInteger("version", 1);
            if (data.getInteger("version") != 1) return;
            for (var goal : goals) {
                var entry = child(child(data, "entries"), goal.id.toString());
                if (entry.getBoolean("done")) continue;
                var earned = child(entry, "criteria");
                if (earned.getBoolean(goal.name)) continue;
                earned.setBoolean(goal.name, true);
                dirty.add(goal.id);
                var names = new HashSet<String>();
                for (var name : goal.definition.criteria().keySet()) if (earned.getBoolean(name)) names.add(name);
                if (!goal.definition.complete(names)) continue;
                entry.setBoolean("done", true);
                for (var recipe : goal.definition.recipes()) child(data, "recipes").setBoolean(recipe.toString(), true);
                var display = goal.definition.display();
                if (display.showToast()) toasts.add(goal.id);
                if (display.announceToChat()) announce.accept(display);
            }
        }
    }

    private static void announce(EntityPlayer player, Display display) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        var title = ChatMessageComponent.createFromText("[" + display.title() + "]")
                .setColor(display.frame() == AdvancementDefinition.Frame.CHALLENGE
                        ? EnumChatFormatting.DARK_PURPLE : EnumChatFormatting.GREEN);
        String key = "chat.type.advancement." + display.frame().key();
        var message = ChatMessageComponent.createFromTranslationWithSubstitutions(key, player.getEntityName(), title);
        var server = serverPlayer.mcServer;
        if (StatCollector.func_94522_b(key)) {
            server.getConfigurationManager().sendChatMsg(message);
        } else {
            // The dedicated console has no client language packs. Keep the translation key on the wire.
            server.sendChatToPlayer(ChatMessageComponent.createFromText(
                    player.getEntityName() + " earned " + display.frame().key() + " [" + display.title() + "]"));
            server.getConfigurationManager().sendPacketToAllPlayers(new Packet3Chat(message, true));
        }
    }

    public static void crafted(EntityPlayer player, IRecipe recipe) {
        if (player.onServer()) ((Holder)player).highway$progress().grant(crafted.get(CraftingPacks.recipeId(recipe)),
                display -> announce(player, display));
    }

    public static void scan(EntityPlayer player) {
        if (inventory.isEmpty() || !player.onServer()) return;
        var progress = ((Holder)player).highway$progress();
        for (var stack : player.inventory.mainInventory)
            if (stack != null && stack.stackSize > 0 && inventory.containsKey(stack.getItem()))
                progress.grant(inventory.get(stack.getItem()), display -> announce(player, display));
    }
}
