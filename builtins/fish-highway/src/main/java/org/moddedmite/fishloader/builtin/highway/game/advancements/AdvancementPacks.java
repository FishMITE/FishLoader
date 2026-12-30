package org.moddedmite.fishloader.builtin.highway.game.advancements;

import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;

import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ConditionDiagnostics;
import org.moddedmite.fishloader.builtin.highway.api.AdvancementDefinition;
import org.moddedmite.fishloader.builtin.highway.api.AdvancementDefinition.Display;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

/** Server-owned progress. Parents describe the tree, not prerequisites. */
public final class AdvancementPacks {
    private static final Set<String> enabled = new TreeSet<>();
    private record Goal(Identifier id, AdvancementDefinition definition, String name) {}
    public record State(Map<Identifier,AdvancementDefinition> definitions, List<Identifier> order,
                 Map<Item,List<Goal>> inventory, Map<Identifier,List<Goal>> crafted) {}
    private static final State EMPTY = new State(Map.of(), List.of(), Map.of(), Map.of());
    static State state() {
        var game = HighwayResourceReload.game();
        return game == null ? EMPTY : game.advancements();
    }

    public static Map<Identifier,AdvancementDefinition> definitions() { return state().definitions; }
    public static List<Identifier> order() { return state().order; }

    public static List<String> manifest() {
        var result = new ArrayList<String>();
        result.add("fish:advancements/2");
        definitions().forEach((id, value) -> {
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

    public static State prepare(HighwayResourceManager resources, ConditionDiagnostics report, CraftingPacks.State recipes,
                                net.neoforged.neoforge.common.conditions.ConditionalOps<com.google.gson.JsonElement> context) throws IOException {
        var values = new TreeMap<Identifier, AdvancementDefinition>();
        var inventory = new IdentityHashMap<Item,List<Goal>>();
        var crafted = new HashMap<Identifier,List<Goal>>();
        resources.definitions("advancement", enabled, report, context, (id, origin, json) -> {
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
        AdvancementDefinition.validate(values);
        values.forEach((id, value) -> {
            value.display().icon().ifPresent(ITEM::getValueOrThrow);
            for (var recipe : value.recipes()) if (!recipes.results().containsKey(recipe))
                throw new IllegalArgumentException(id + " unlocks missing recipe " + recipe);
            value.criteria().forEach((name, c) -> {
                var goal = new Goal(id, value, name);
                if (c.trigger().equals("minecraft:inventory_changed")) {
                    inventory.computeIfAbsent(ITEM.getValueOrThrow(c.target()), k -> new ArrayList<>()).add(goal);
                } else {
                    if (!recipes.craftingIds().contains(c.target())) throw new IllegalArgumentException(id + " requires crafting " + c.target());
                    crafted.computeIfAbsent(c.target(), k -> new ArrayList<>()).add(goal);
                }
            });
        });
        inventory.replaceAll((item, goals) -> List.copyOf(goals));
        crafted.replaceAll((id, goals) -> List.copyOf(goals));
        return new State(Collections.unmodifiableMap(values), List.copyOf(values.keySet()),
                Collections.unmodifiableMap(inventory), Collections.unmodifiableMap(crafted));
    }

    public interface Holder { Progress highway$progress(); }

    public static final class Progress {
        private static final String KEY = "fish:advancements";
        private NBTTagCompound data = new NBTTagCompound();

        private State version;
        private boolean initial = true;
        private boolean reset;

        private void refresh() {
            var next = state();
            if (version == next) return;
            reset |= version != null;
            version = next;
            initial = true;
            dirty.clear();
            toasts.clear();
        }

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
            var groups = version.definitions.get(id).requirements();
            if (entry.getBoolean("done")) return groups.size();
            var earned = entry.getCompoundTag("criteria");
            return (int)groups.stream().filter(group -> group.stream().anyMatch(earned::getBoolean)).count();
        }

        public void flush(Consumer<Packet250CustomPayload> send) {
            refresh();
            if (!initial && dirty.isEmpty()) return;
            if (reset) AdvancementSync.reset(send);
            reset = false;
            var order = version.order;
            AdvancementSync.send(order, initial ? order : dirty, this::count, toasts, send);
            initial = false;
            dirty.clear();
            toasts.clear();
        }

        public boolean unlocked(Identifier recipe) {
            return data.getInteger("version") == 1 && data.getCompoundTag("recipes").getBoolean(recipe.toString());
        }

        public void obtained(Item item, Consumer<String> notify) { grant(state().inventory.get(item), display -> notify.accept(display.title())); }
        public void crafted(IRecipe recipe, Consumer<String> notify) {
            grant(state().crafted.get(CraftingPacks.recipeId(recipe)), display -> notify.accept(display.title()));
        }

        private static NBTTagCompound child(NBTTagCompound tag, String key) {
            if (!tag.hasKey(key)) tag.setCompoundTag(key, new NBTTagCompound());
            return tag.getCompoundTag(key);
        }

        private void grant(List<Goal> goals, Consumer<Display> announce) {
            refresh();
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
        if (player.onServer()) ((Holder)player).highway$progress().grant(state().crafted.get(CraftingPacks.recipeId(recipe)),
                display -> announce(player, display));
    }

    public static void scan(EntityPlayer player) {
        var inventory = state().inventory;
        if (inventory.isEmpty() || !player.onServer()) return;
        var progress = ((Holder)player).highway$progress();
        for (var stack : player.inventory.mainInventory)
            if (stack != null && stack.stackSize > 0 && inventory.containsKey(stack.getItem()))
                progress.grant(inventory.get(stack.getItem()), display -> announce(player, display));
    }
}
