package net.minecraft.server;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.*;
import net.minecraft.advancements.*;
import net.minecraft.advancements.triggers.CriterionTrigger;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementProgressEvent.ProgressType;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementData;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementSync;

public class PlayerAdvancements {
    private static final Codec<Map<Identifier, AdvancementProgress>> SAVE = Codec.unboundedMap(Identifier.CODEC, AdvancementProgress.CODEC);
    private static final String KEY = "fish:criteria";
    public record TriggerInstanceKey(AdvancementHolder advancement, String criterion) {}

    private ServerPlayer player;
    private ServerAdvancementManager manager;
    private final Map<Identifier, AdvancementProgress> progress = new HashMap<>();
    private final Map<CriterionTrigger<?>, Map<TriggerInstanceKey, CriterionTriggerInstance>> listeners = new IdentityHashMap<>();
    private final Set<Identifier> dirty = new LinkedHashSet<>(), toasts = new HashSet<>();
    private boolean reset;

    public PlayerAdvancements(ServerPlayer player) {
        this.player = player;
        refresh();
    }

    public void setPlayer(ServerPlayer player) { this.player = player; }
    public void clearTriggers() { listeners.clear(); }

    private void refresh() {
        var next = AdvancementData.current().manager();
        if (manager != next) reload(next);
    }

    public void reload(ServerAdvancementManager next) {
        reset |= manager != null;
        manager = next;
        clearTriggers();
        dirty.clear();
        toasts.clear();
        progress.keySet().removeIf(id -> next.get(id) == null);
        for (var holder : manager.getAllAdvancements()) {
            var value = progress.computeIfAbsent(holder.id(), id -> new AdvancementProgress());
            value.update(holder.value().requirements());
            track(holder, value);
        }
    }

    private void track(AdvancementHolder holder, AdvancementProgress value) {
        dirty.add(holder.id());
        boolean done = value.isDone();
        holder.value().criteria().forEach((name, criterion) -> {
            var key = new TriggerInstanceKey(holder, name);
            var type = criterion.trigger();
            if (!done && !value.getCriterion(name).isDone()) {
                listeners.computeIfAbsent(type, ignored -> new LinkedHashMap<>()).put(key, criterion.triggerInstance());
            } else {
                var group = listeners.get(type);
                if (group != null && group.remove(key) != null && group.isEmpty()) listeners.remove(type);
            }
        });
    }

    @SuppressWarnings("unchecked")
    public <T extends CriterionTriggerInstance> Map<TriggerInstanceKey, T> getTriggerMapForType(CriterionTrigger<T> type) {
        refresh();
        return (Map<TriggerInstanceKey, T>)(Map<?, ?>)listeners.get(type);
    }

    public AdvancementProgress getOrStartProgress(AdvancementHolder holder) {
        refresh();
        return progress.computeIfAbsent(holder.id(), id -> {
            var value = new AdvancementProgress();
            value.update(holder.value().requirements());
            return value;
        });
    }

    public boolean award(AdvancementHolder holder, String criterion) {
        refresh();
        var current = manager.get(holder.id());
        if (current == null) return false;
        var value = getOrStartProgress(current);
        boolean done = value.isDone();
        if (!value.grantProgress(criterion)) return false;
        track(current, value);
        EventHooks.onAdvancementProgressedEvent(player, current, value, criterion, ProgressType.GRANT);
        if (!done && value.isDone()) {
            org.moddedmite.fishloader.builtin.highway.game.advancements.MiteAdvancements.first(player, current.id());
            current.value().rewards().grant(player);
            current.value().display().ifPresent(display -> {
                if (display.showToast()) toasts.add(current.id());
                if (display.announceToChat() && player.mcServer != null) {
                    var message = ChatMessageComponent.createFromTranslationWithSubstitutions(
                            "chat.type.advancement." + display.type().getSerializedName(), player.getEntityName(), Advancement.name(current).getString());
                    player.mcServer.getConfigurationManager().sendPacketToAllPlayers(new Packet3Chat(message, true));
                }
                EventHooks.onAdvancementEarnedEvent(player, current);
            });
        }
        return true;
    }

    public boolean revoke(AdvancementHolder holder, String criterion) {
        refresh();
        var current = manager.get(holder.id());
        if (current == null) return false;
        var value = getOrStartProgress(current);
        if (!value.revokeProgress(criterion)) return false;
        if (!value.isDone()) toasts.remove(current.id());
        track(current, value);
        EventHooks.onAdvancementProgressedEvent(player, current, value, criterion, ProgressType.REVOKE);
        return true;
    }

    public void read(NBTTagCompound tag) {
        progress.clear();
        if (tag.hasKey(KEY)) progress.putAll(SAVE.parse(JsonOps.INSTANCE, JsonParser.parseString(tag.getString(KEY))).getOrThrow());
        reload(AdvancementData.current().manager());
    }

    public void write(NBTTagCompound tag) {
        refresh();
        var saved = new TreeMap<Identifier, AdvancementProgress>();
        progress.forEach((id, value) -> { if (value.hasProgress()) saved.put(id, value); });
        tag.setString(KEY, SAVE.encodeStart(JsonOps.INSTANCE, saved).getOrThrow().toString());
    }

    public void flush(Consumer<Packet250CustomPayload> send) {
        refresh();
        if (reset) AdvancementSync.reset(send);
        reset = false;
        AdvancementSync.send(AdvancementData.current().ids(), dirty, id -> manager.get(id).value().requirements()
                .count(name -> progress.get(id).getCriterion(name).isDone()), toasts, send);
        dirty.clear();
        toasts.clear();
    }
}
