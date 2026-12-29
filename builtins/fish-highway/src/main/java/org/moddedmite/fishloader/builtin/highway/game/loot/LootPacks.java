package org.moddedmite.fishloader.builtin.highway.game.loot;

import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemState;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import org.moddedmite.fishloader.builtin.highway.game.reload.modifier.ModifierPacks;
import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;

import com.mojang.serialization.JsonOps;
import java.io.*;
import java.util.*;
import java.util.random.RandomGenerator;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ConditionDiagnostics;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition.*;
import org.moddedmite.fishloader.builtin.highway.api.LootTables;
import static net.minecraft.core.registries.BuiltInRegistries.*;

/** Bound tables and opt-in native modifiers. A successful empty roll still owns the callback. */
public final class LootPacks {
    private static final Set<String> enabled = new TreeSet<>();
    private static final Map<Identifier,Identifier> blocks = new TreeMap<>(), entities = new TreeMap<>();
    public record State(LootRules rules, Set<Identifier> filtered) {
        Identifier binding(Identifier table) {
            return rules == null || table == null || filtered.contains(table) ? null : table;
        }
    }

    private static final State EMPTY = new State(null, Set.of());
    private static State state() {
        var game = HighwayResourceReload.game();
        return game == null ? EMPTY : game.loot();
    }

    private LootPacks() {}

    public static void enable(String mod) {
        RegistryBootstrap.checkWritable();
        enabled.add(mod);
    }

    public static void bindBlock(Identifier block, Identifier table) { bind(blocks,block,table); }
    public static void bindEntity(Identifier entity, Identifier table) { bind(entities,entity,table); }

    private static void bind(Map<Identifier,Identifier> bindings, Identifier target, Identifier table) {
        RegistryBootstrap.checkWritable();
        if (bindings.putIfAbsent(target,Objects.requireNonNull(table)) != null)
            throw new IllegalArgumentException("Duplicate loot binding " + target);
    }

    public static State prepare(HighwayResourceManager resources, ModifierPacks.Snapshot modifiers,
                         ConditionDiagnostics report) throws IOException {
        var definitions = new TreeMap<Identifier,LootDefinition>();
        var skipped = resources.definitions("loot_table", enabled, report, (id,origin,json) -> {
            var table = LootDefinition.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
            if (!LootDefinition.CODEC.encodeStart(JsonOps.INSTANCE,table).getOrThrow().equals(json))
                throw new IllegalArgumentException("Unsupported fields or noncanonical loot table " + id);
            if (definitions.putIfAbsent(id,table) != null) throw new IllegalArgumentException("Duplicate loot table " + id);
            for (var pool : table.pools()) {
                for (var entry : pool.entries()) {
                    if (entry.type().equals("minecraft:item")
                            && entry.count() > new ItemStack(ITEM.getValueOrThrow(entry.id())).getMaxStackSize())
                        throw new IllegalArgumentException("Oversized stack " + entry.id());
                }
                for (var condition : pool.conditions()) {
                    if (condition.type().equals("fish:tool")) ITEM.getValueOrThrow((Identifier)condition.value());
                    if (condition.type().equals("fish:killer")) ENTITY_TYPE.getValueOrThrow((Identifier)condition.value());
                }
            }
        });
        var compiled = new LootTables(definitions);
        // A second pack may have supplied an active definition for the same ID.
        skipped.removeAll(definitions.keySet());
        blocks.forEach((id,table) -> {
            if (skipped.contains(table)) return;
            BLOCK.getValueOrThrow(id);
            compiled.require(table,Kind.BLOCK);
        });
        entities.forEach((id,table) -> {
            if (skipped.contains(table)) return;
            ENTITY_TYPE.getValueOrThrow(id);
            compiled.require(table,Kind.ENTITY);
        });
        var next = new LootRules(compiled, modifiers,
                id -> new ItemStack(ITEM.getValueOrThrow(id)).getMaxStackSize(),
                BLOCK::getValueOrThrow, ENTITY_TYPE::getValueOrThrow);
        return new State(next, Set.copyOf(skipped));
    }

    private static List<ItemStack> stacks(LootRules rules, Identifier table, Identifier source, Context context, RandomGenerator random) {
        var result = new ArrayList<ItemStack>();
        for (var drop : rules.roll(table, source, context, random)) appendStacks(drop, result);
        return result;
    }

    private static void appendStacks(Drop drop, List<ItemStack> result) {
        var item = new ItemStack(ITEM.getValueOrThrow(drop.item()));
        if (drop.count() <= 0 || drop.count() > 64 || item.getMaxStackSize() <= 0)
            throw new IllegalArgumentException("Invalid loot stack " + drop);
        int limit = item.getMaxStackSize();
        for (int left = drop.count(); left > 0; left -= limit) {
            if (result.size() >= 65536) throw new IllegalArgumentException("Too many loot stacks");
            result.add(new ItemStack(item.getItem(), Math.min(limit, left)));
        }
    }

    public interface BreakAccess {
        BlockState highway$lootState();
        boolean highway$claimLoot();
    }

    public static boolean bound(Block block) {
        return blockTable(state(), block) != null;
    }

    private static Identifier blockTable(State state, Block block) {
        if (blocks.isEmpty() || block == null) return null;
        var id = BLOCK.getKey(block);
        return id == null ? null : state.binding(blocks.get(id));
    }

    public static Optional<List<ItemStack>> rollBlock(BlockBreakInfo info, RandomGenerator random) {
        var state = state();
        var table = blockTable(state, info.block);
        if (table == null) return Optional.empty();
        return Optional.of(stacks(state.rules, table, BLOCK.getKey(info.block), context(info), random));
    }

    private static BlockContext context(BlockBreakInfo info) {
        var tool = info.responsible_item_stack;
        var properties = new HashMap<String,String>();
        var state = ((BreakAccess)info).highway$lootState();
        if (state != null && state.getBlock() == info.block) {
            var definition = StateDefinition.forBlock(info.block);
            if (definition != null) for (var property : definition.getProperties())
                properties.put(property.getName(),BlockItemState.name(state,property));
        }
        return new BlockContext(tool == null ? null : ITEM.getKey(tool.getItem()),
                info.getMetadata(),info.wasExploded(),properties);
    }

    private record Capture(World world, Object owner, List<EntityItem> items) {}
    private static final ScopedValue<Capture> CAPTURE = ScopedValue.newInstance();

    /** Native loot modifiers run before the victim's final drop collection. */
    public static boolean captureFor(Entity owner, EntityItem item) {
        return CAPTURE.isBound() && CAPTURE.get().owner == owner && CAPTURE.get().items.add(item);
    }

    public static boolean capture(World world, Entity entity) {
        return CAPTURE.isBound() && CAPTURE.get().world == world && entity instanceof EntityItem item
                && CAPTURE.get().items.add(item);
    }

    // Identity preserves the exact native entity, including NBT, motion and pickup delay.
    private static int collect(LootRules rules, World world, Object owner, Identifier source, Context context,
                               java.util.function.IntSupplier original, java.util.function.ToIntFunction<ItemStack> emit) {
        var capture = new Capture(world, owner, new ArrayList<>());
        int result = ScopedValue.where(CAPTURE, capture).call(original::getAsInt);
        return ScopedValue.where(CAPTURE, new Capture(null, null, List.of())).call(() -> {
            var originalItems = new IdentityHashMap<Drop, EntityItem>();
            var raw = new ArrayList<Drop>();
            for (var entity : capture.items) {
                var stack = entity.getEntityItem();
                var id = ITEM.getKey(stack.getItem());
                if (id == null) {
                    capture.items.forEach(world::spawnEntityInWorld);
                    return result;
                }
                var drop = new Drop(id, stack.stackSize);
                raw.add(drop);
                originalItems.put(drop, entity);
            }
            var additions = new ArrayList<ItemStack>();
            var retained = new ArrayList<EntityItem>();
            int count = result;
            var output = rules.modify(raw, null, source, context, world.rand, (from, to) -> {
                var entity = originalItems.remove(from);
                if (entity != null) originalItems.put(to, entity);
            });
            for (var drop : output) {
                var kept = originalItems.remove(drop);
                if (kept == null) {
                    appendStacks(drop, additions);
                    continue;
                }
                // Reuse the original emission so a replacement never rerolls explosion survival.
                if (!drop.item().equals(ITEM.getKey(kept.getEntityItem().getItem()))) {
                    int start = additions.size();
                    appendStacks(drop, additions);
                    kept.setEntityItemStack(additions.remove(start));
                }
                retained.add(kept);
            }
            retained.forEach(world::spawnEntityInWorld);
            for (var addition : additions) count += emit.applyAsInt(addition);
            return Math.max(0, count - originalItems.size());
        });
    }

    public static int nativeBlock(Block block, BlockBreakInfo info, java.util.function.IntSupplier original) {
        var rules = state().rules;
        if (rules == null || info.world == null || info.world.isRemote || info.block != block
                || CAPTURE.isBound() && CAPTURE.get().owner == info) return original.getAsInt();
        var id = BLOCK.getKey(block);
        if (!rules.nativeTarget(Kind.BLOCK, id)) return original.getAsInt();
        return collect(rules, info.world, info, id, context(info), original, stack -> block.dropBlockAsEntityItem(info, stack));
    }

    public static void nativeEntity(EntityLivingBase victim, boolean playerKill, DamageSource damage, Runnable original) {
        var rules = state().rules;
        var id = rules == null || victim.worldObj.isRemote ? null : type(victim);
        if (id == null || !rules.nativeTarget(Kind.ENTITY, id)) {
            original.run();
            return;
        }
        collect(rules, victim.worldObj, victim, id, new EntityContext(type(damage.getResponsibleEntity()), playerKill),
                () -> { original.run(); return 0; }, stack -> { victim.dropItemStack(stack); return 1; });
    }

    public static Integer dropBlock(Block block, BlockBreakInfo info) {
        var state = state();
        var table = blockTable(state, block);
        if (table == null || info.block != block) return null;
        if (info.world == null || info.world.isRemote || !((BreakAccess)info).highway$claimLoot()) return 0;
        int count = 0;
        for (var stack : stacks(state.rules, table, BLOCK.getKey(block), context(info), info.world.rand))
            count += block.dropBlockAsEntityItem(info,stack);
        return count;
    }

    private static Identifier type(Entity entity) {
        return entity == null ? null : Highway.getEntityType(entity.getClass()).map(ENTITY_TYPE::getKey).orElse(null);
    }

    public static Optional<List<ItemStack>> rollEntity(Identifier victim, EntityContext context, RandomGenerator random) {
        var state = state();
        var table = state.binding(entities.get(victim));
        return table == null ? Optional.empty() : Optional.of(stacks(state.rules, table,victim,context,random));
    }

    public static boolean dropEntity(EntityLivingBase victim, boolean playerKill, DamageSource damage) {
        if (entities.isEmpty()) return false;
        var id = type(victim);
        var state = state();
        var table = id == null ? null : state.binding(entities.get(id));
        if (table == null) return false;
        if (!victim.worldObj.isRemote) {
            var context = new EntityContext(type(damage.getResponsibleEntity()),playerKill);
            for (var stack : stacks(state.rules, table, id, context, victim.worldObj.rand)) victim.dropItemStack(stack);
        }
        return true;
    }

    /** Call on the server with the container's persistent data. Never overwrite an occupied slot. */
    public static boolean fillOnce(IInventory inventory, NBTTagCompound data, Identifier table, long seed) {
        String key = "fish:loot_filled";
        var state = state();
        if (data.getBoolean(key) || state.binding(table) == null) return false;
        var random = new Random(seed);
        var drops = stacks(state.rules, table,null,new ChestContext(),random);
        var slots = new ArrayList<Integer>();
        for (int i = 0; i < inventory.getSizeInventory(); i++)
            if (inventory.getStackInSlot(i) == null) slots.add(i);
        if (drops.size() > slots.size()) return false;
        Collections.shuffle(slots,random);
        var chosen = new ArrayList<Integer>();
        for (var stack : drops) {
            if (stack.stackSize > inventory.getInventoryStackLimit()) return false;
            var slot = slots.stream().filter(i -> inventory.isItemValidForSlot(i,stack)).findFirst();
            if (slot.isEmpty()) return false;
            chosen.add(slot.get());
            slots.remove(slot.get());
        }
        data.setBoolean(key,true);
        for (int i = 0; i < drops.size(); i++) inventory.setInventorySlotContents(chosen.get(i),drops.get(i));
        inventory.onInventoryChanged();
        return true;
    }
}
