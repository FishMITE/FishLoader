package net.minecraft.world.item;

import java.util.*;
import net.minecraft.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.network.CooldownSync;

/** Group keys are stable across hotbar changes, registry remaps and player clones. */
public final class ItemCooldowns {
    public interface Owner { ItemCooldowns highway$cooldowns(); }
    public static ItemCooldowns of(EntityPlayer player) { return ((Owner)player).highway$cooldowns(); }
    private record Entry(long end, int duration) {}
    private long tickCount;
    private final Map<Identifier,Entry> groups = new HashMap<>();
    private final EntityPlayer player;
    public ItemCooldowns(EntityPlayer player) { this.player = player; }

    public Identifier getCooldownGroup(ItemStack stack) {
        var use = stack.get(DataComponents.USE_COOLDOWN);
        if (use != null && use.cooldownGroup().isPresent()) return use.cooldownGroup().get();
        return BuiltInRegistries.ITEM.getResourceKeyOrThrow(stack.getItem()).identifier();
    }

    private int remaining(Entry entry) {
        return (int)Math.max(0L, entry.end - tickCount);
    }
    public float getCooldownPercent(ItemStack stack, float partial) {
        if (stack == null || groups.isEmpty()) return 0;
        var entry = groups.get(getCooldownGroup(stack));
        return entry == null ? 0 : Math.clamp((remaining(entry) - partial) / entry.duration, 0f, 1f);
    }
    public boolean isOnCooldown(ItemStack stack) { return getCooldownPercent(stack, 0) > 0; }
    public void addCooldown(ItemStack stack, int ticks) { addCooldown(getCooldownGroup(stack), ticks); }
    public void addCooldown(Identifier group, int ticks) {
        int duration = Math.max(0, ticks);
        update(group, duration, duration);
        if (player instanceof ServerPlayer server) CooldownSync.send(server, group, duration, duration);
    }

    private void update(Identifier group, int remaining, int duration) {
        Objects.requireNonNull(group);
        if (remaining <= 0) groups.remove(group);
        else groups.put(group, new Entry(tickCount + remaining, duration));
    }

    public void receive(Identifier group, int remaining, int duration) {
        if (!player.worldObj.isRemote) throw new IllegalStateException("Client cooldown update on server");
        if (group == null) groups.clear();
        else update(group, remaining, duration);
    }

    public void removeCooldown(Identifier group) { addCooldown(group, 0); }
    public void tick() {
        tickCount++;
        if (groups.isEmpty()) return;
        groups.entrySet().removeIf(e -> {
            if (remaining(e.getValue()) > 0) return false;
            if (player instanceof ServerPlayer server) CooldownSync.send(server, e.getKey(), 0, 0);
            return true;
        });
    }
    public void copyFrom(ItemCooldowns source) {
        if (source == this) return;
        groups.clear();
        source.groups.forEach((key, entry) -> {
            int ticks = source.remaining(entry);
            if (ticks > 0) update(key, ticks, entry.duration);
        });
    }
    public void reset() {
        groups.clear();
        if (player instanceof ServerPlayer server) CooldownSync.send(server, null, 0, 0);
    }
    public void sync() {
        if (player instanceof ServerPlayer server) {
            CooldownSync.send(server, null, 0, 0);
            groups.forEach((group, entry) -> {
                int ticks = remaining(entry);
                if (ticks > 0) CooldownSync.send(server, group, ticks, entry.duration);
            });
        }
    }
}
