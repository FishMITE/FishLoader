package org.moddedmite.fishloader.builtin.highway.game;

import com.mojang.serialization.JsonOps;
import java.io.*;
import java.util.*;
import java.util.random.RandomGenerator;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.xiaoyu233.fml.FishLoader;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition.*;
import org.moddedmite.fishloader.builtin.highway.api.LootTables;
import static net.minecraft.core.registries.BuiltInRegistries.*;

/** Explicit bindings only. A successful empty roll still owns the callback. */
public final class LootPacks {
    private static final Set<String> enabled = new TreeSet<>();
    private static final Map<Identifier,Identifier> blocks = new TreeMap<>(), entities = new TreeMap<>();
    private static Set<Identifier> filtered = Set.of();
    private static volatile LootTables tables = new LootTables(Map.of());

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

    static void install() {
        if (enabled.isEmpty() && blocks.isEmpty() && entities.isEmpty()) return;
        var definitions = new TreeMap<Identifier,LootDefinition>();
        var skipped = new HashSet<Identifier>();
        var roots = FishLoader.dataRoots();
        for (String mod : enabled) {
            if (!roots.containsKey(mod)) throw new IllegalArgumentException("Missing data root " + mod);
            for (var root : roots.get(mod)) {
                try {
                    skipped.addAll(DataFiles.read(mod,root,"loot_table",(id,origin,json) -> {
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
                    }));
                } catch (IOException e) { throw new UncheckedIOException(e); }
            }
        }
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
        // Inactive tables must not claim native drop callbacks.
        blocks.values().removeAll(skipped);
        entities.values().removeAll(skipped);
        filtered = Set.copyOf(skipped);
        tables = compiled;
    }

    private static List<ItemStack> stacks(Identifier table, Context context, RandomGenerator random) {
        return tables.roll(table,context,random).stream()
                .map(d -> new ItemStack(ITEM.getValueOrThrow(d.item()),d.count())).toList();
    }

    public interface BreakAccess {
        BlockState highway$lootState();
        boolean highway$claimLoot();
    }

    public static boolean bound(Block block) {
        return blockTable(block) != null;
    }

    private static Identifier blockTable(Block block) {
        if (blocks.isEmpty() || block == null) return null;
        var id = BLOCK.getKey(block);
        return id == null ? null : blocks.get(id);
    }

    public static Optional<List<ItemStack>> rollBlock(BlockBreakInfo info, RandomGenerator random) {
        var table = blockTable(info.block);
        if (table == null) return Optional.empty();
        var tool = info.responsible_item_stack;
        var properties = new HashMap<String,String>();
        var state = ((BreakAccess)info).highway$lootState();
        if (state != null && state.getBlock() == info.block) {
            var definition = StateDefinition.forBlock(info.block);
            if (definition != null) for (var property : definition.getProperties())
                properties.put(property.getName(),BlockItemState.name(state,property));
        }
        var context = new BlockContext(tool == null ? null : ITEM.getKey(tool.getItem()),
                info.getMetadata(),info.wasExploded(),properties);
        return Optional.of(stacks(table,context,random));
    }

    public static Integer dropBlock(Block block, BlockBreakInfo info) {
        if (!bound(block) || info.block != block) return null;
        if (info.world == null || info.world.isRemote || !((BreakAccess)info).highway$claimLoot()) return 0;
        int count = 0;
        for (var stack : rollBlock(info,info.world.rand).orElseThrow())
            count += block.dropBlockAsEntityItem(info,stack);
        return count;
    }

    private static Identifier type(Entity entity) {
        return entity == null ? null : Highway.getEntityType(entity.getClass()).map(ENTITY_TYPE::getKey).orElse(null);
    }

    public static Optional<List<ItemStack>> rollEntity(Identifier victim, EntityContext context, RandomGenerator random) {
        var table = entities.get(victim);
        return table == null ? Optional.empty() : Optional.of(stacks(table,context,random));
    }

    public static boolean dropEntity(EntityLivingBase victim, boolean playerKill, DamageSource damage) {
        if (entities.isEmpty()) return false;
        var id = type(victim);
        if (id == null || !entities.containsKey(id)) return false;
        if (!victim.worldObj.isRemote) {
            var context = new EntityContext(type(damage.getResponsibleEntity()),playerKill);
            for (var stack : rollEntity(id,context,victim.worldObj.rand).orElseThrow()) victim.dropItemStack(stack);
        }
        return true;
    }

    /** Call on the server with the container's persistent data. Never overwrite an occupied slot. */
    public static boolean fillOnce(IInventory inventory, NBTTagCompound data, Identifier table, long seed) {
        String key = "fish:loot_filled";
        if (data.getBoolean(key) || filtered.contains(table)) return false;
        var random = new Random(seed);
        var drops = stacks(table,new ChestContext(),random);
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
