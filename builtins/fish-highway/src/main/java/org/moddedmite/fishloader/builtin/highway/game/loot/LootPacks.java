package org.moddedmite.fishloader.builtin.highway.game.loot;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.io.IOException;
import java.util.*;
import java.util.random.RandomGenerator;
import net.minecraft.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.ReloadableRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctions;
import net.minecraft.world.level.storage.loot.functions.SequenceFunction;
import net.minecraft.world.level.storage.loot.parameters.*;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IBlockExtension;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ConditionDiagnostics;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import org.moddedmite.fishloader.builtin.highway.game.reload.modifier.ModifierPacks;
import org.moddedmite.fishloader.builtin.highway.game.resources.DataFiles;
import org.moddedmite.fishloader.builtin.highway.game.resources.HighwayResourceManager;
import static net.minecraft.core.registries.BuiltInRegistries.*;

/** Automatic 26.4 loot table loading, LootTableLoadEvent dispatch, GLM execution, and native R196 fallback. */
public final class LootPacks {
    private static final Map<Block, Optional<ResourceKey<LootTable>>> BLOCK_OVERRIDES =
            Collections.synchronizedMap(new IdentityHashMap<>());

    public record State(Map<Identifier, LootTable> tables,
                        Registry<LootTable> registry,
                        Map<Identifier, LootItemCondition> predicates,
                        Registry<LootItemCondition> predicateRegistry,
                        Map<Identifier, LootItemFunction> itemModifiers,
                        Registry<LootItemFunction> itemModifierRegistry,
                        ReloadableRegistries.Holder holder,
                        List<ModifierPacks.Entry<IGlobalLootModifier>> modifiers) {
        public LootTable get(Identifier id) {
            return id == null ? null : tables.get(id);
        }
        public LootItemCondition predicate(Identifier id) {
            return id == null ? null : predicates.get(id);
        }
        public LootItemFunction itemModifier(Identifier id) {
            return id == null ? null : itemModifiers.get(id);
        }
    }

    private static final State EMPTY = createEmpty();
    private static State createEmpty() {
        var reg = new MappedRegistry<LootTable>(Registries.LOOT_TABLE);
        reg.freeze();
        var predReg = new MappedRegistry<LootItemCondition>(Registries.PREDICATE);
        predReg.freeze();
        var modReg = new MappedRegistry<LootItemFunction>(Registries.ITEM_MODIFIER);
        modReg.freeze();
        var holder = new ReloadableRegistries.Holder(HolderLookup.Provider.create(reg, predReg, modReg));
        return new State(Map.of(), reg, Map.of(), predReg, Map.of(), modReg, holder, List.of());
    }

    private static State state() {
        var game = HighwayResourceReload.game();
        return game == null ? EMPTY : game.loot();
    }

    private LootPacks() {}

    public static void overrideBlockTable(Block block, Optional<ResourceKey<LootTable>> override) {
        BLOCK_OVERRIDES.put(Objects.requireNonNull(block), Objects.requireNonNull(override));
    }

    public static Optional<ResourceKey<LootTable>> defaultBlockTable(Block block) {
        if (block == null) return Optional.empty();
        var override = BLOCK_OVERRIDES.get(block);
        if (override != null) return override;
        var id = BLOCK.getKey(block);
        return id == null ? Optional.empty() : Optional.of(ResourceKey.create(Registries.LOOT_TABLE, id.withPrefix("blocks/")));
    }

    public static Optional<LootTable> table(Identifier id) {
        return Optional.ofNullable(state().get(id));
    }

    public static Optional<LootTable> table(ResourceKey<LootTable> key) {
        return key == null ? Optional.empty() : table(key.identifier());
    }

    public static Optional<LootItemCondition> predicate(Identifier id) {
        return Optional.ofNullable(state().predicate(id));
    }

    public static Optional<LootItemFunction> itemModifier(Identifier id) {
        return Optional.ofNullable(state().itemModifier(id));
    }

    public static ReloadableRegistries.Holder reloadableRegistries() {
        return state().holder();
    }

    public static State prepare(HighwayResourceManager resources, ModifierPacks.Snapshot modifiers,
                                ConditionDiagnostics report, HolderLookup.Provider lookup, net.neoforged.neoforge.common.conditions.ConditionalOps<com.google.gson.JsonElement> condOps) throws IOException {
        LootRegistries.bootstrap();
        var ops = condOps;
        var rawTables = new TreeMap<Identifier, LootTable>();
        var origins = new HashMap<Identifier, String>();

        for (var file : resources.list("loot_table")) {
            var id = file.id("loot_table");
            var origin = file.origin();
            try {
                var json = file.readJson();
                var body = report == null ? condOps.filter(json)
                        : report.filter(condOps, json, file.sourcePackId(), "loot_table", id, origin);
                file.recordCondition(body.isPresent());
                if (body.isEmpty()) {
                    rawTables.remove(id);
                    origins.remove(id);
                    continue;
                }
                var parsed = LootTable.DIRECT_CODEC.parse(ops, body.get()).getOrThrow();
                parsed.setLootTableId(id);
                rawTables.put(id, parsed);
                origins.put(id, origin);
            } catch (RuntimeException error) {
                throw new IOException("Invalid loot_table " + origin + ": " + error.getMessage(), error);
            }
        }

        // Load standalone predicate/*.json
        var predicates = new TreeMap<Identifier, LootItemCondition>();
        var predicateRegistry = new MappedRegistry<LootItemCondition>(Registries.PREDICATE);
        for (var file : resources.list("predicate")) {
            var id = file.id("predicate");
            var origin = file.origin();
            try (var reader = file.reader()) {
                var json = DataFiles.readJson(reader);
                var body = json.isJsonObject()
                        ? (report == null ? condOps.filter(json)
                                : report.filter(condOps, json, file.sourcePackId(), "predicate", id, origin))
                        : Optional.of(json);
                file.recordCondition(body.isPresent());
                if (body.isEmpty()) {
                    predicates.remove(id);
                    continue;
                }
                var parsed = LootItemCondition.DIRECT_CODEC.parse(ops, body.get()).getOrThrow();
                predicates.put(id, parsed);
            } catch (RuntimeException error) {
                throw new IOException("Invalid predicate " + origin + ": " + error.getMessage(), error);
            }
        }
        predicates.forEach((id, cond) -> predicateRegistry.register(ResourceKey.create(Registries.PREDICATE, id), cond, net.minecraft.core.RegistrationInfo.BUILT_IN));
        predicateRegistry.freeze();

        // Load standalone item_modifier/*.json (supports single object or array -> SequenceFunction)
        var itemModifiers = new TreeMap<Identifier, LootItemFunction>();
        var itemModifierRegistry = new MappedRegistry<LootItemFunction>(Registries.ITEM_MODIFIER);
        for (var file : resources.list("item_modifier")) {
            var id = file.id("item_modifier");
            var origin = file.origin();
            try (var reader = file.reader()) {
                var json = DataFiles.readJson(reader);
                var body = json.isJsonObject()
                        ? (report == null ? condOps.filter(json)
                                : report.filter(condOps, json, file.sourcePackId(), "item_modifier", id, origin))
                        : Optional.of(json);
                file.recordCondition(body.isPresent());
                if (body.isEmpty()) {
                    itemModifiers.remove(id);
                    continue;
                }
                var element = body.get();
                LootItemFunction parsed = element.isJsonArray()
                        ? SequenceFunction.of(LootItemFunctions.TYPED_CODEC.listOf().parse(ops, element).getOrThrow())
                        : LootItemFunctions.ROOT_CODEC.parse(ops, element).getOrThrow();
                itemModifiers.put(id, parsed);
            } catch (RuntimeException error) {
                throw new IOException("Invalid item_modifier " + origin + ": " + error.getMessage(), error);
            }
        }
        itemModifiers.forEach((id, fn) -> itemModifierRegistry.register(ResourceKey.create(Registries.ITEM_MODIFIER, id), fn, net.minecraft.core.RegistrationInfo.BUILT_IN));
        itemModifierRegistry.freeze();

        // Static validation (recursion, depth <= 32, param sets) against this reload snapshot.
        for (var entry : rawTables.entrySet()) {
            var id = entry.getKey();
            var table = entry.getValue();
            var key = ResourceKey.create(Registries.LOOT_TABLE, id);
            var ctx = new ValidationContext(table.getParamSet(), lookup, rawTables)
                    .enterElement("{" + id + "}", key);
            table.validate(ctx);
            if (ctx.hasErrors()) {
                throw new IOException("Invalid loot_table " + origins.get(id) + " [" + id + "]: " + ctx.getReport());
            }
        }

        // Post LootTableLoadEvent before freezing, matching NeoForge 26.4.
        var finalTables = new TreeMap<Identifier, LootTable>();
        var registry = new MappedRegistry<LootTable>(Registries.LOOT_TABLE);
        for (var entry : rawTables.entrySet()) {
            var id = entry.getKey();
            var table = entry.getValue();
            var event = new LootTableLoadEvent(id, table);
            NeoForge.EVENT_BUS.post(event);
            var resolved = event.isCanceled() ? LootTable.EMPTY : event.getTable();
            if (resolved.getLootTableId() == null && resolved != LootTable.EMPTY) {
                resolved.setLootTableId(id);
            }
            resolved.freeze();
            finalTables.put(id, resolved);
            registry.register(ResourceKey.create(Registries.LOOT_TABLE, id), resolved, net.minecraft.core.RegistrationInfo.BUILT_IN);
        }
        registry.freeze();

        var holder = new ReloadableRegistries.Holder(
                HolderLookup.Provider.create(registry, predicateRegistry, itemModifierRegistry).withFallback(lookup));
        return new State(Collections.unmodifiableMap(finalTables), registry,
                Collections.unmodifiableMap(predicates), predicateRegistry,
                Collections.unmodifiableMap(itemModifiers), itemModifierRegistry,
                holder, modifiers.loot());
    }

    private static final ScopedValue<Boolean> IN_MODIFIERS = ScopedValue.newInstance();

    /** Runs all active Global Loot Modifiers on generatedLoot in manifest order. */
    public static ObjectArrayList<ItemStack> applyModifiers(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        var mods = state().modifiers;
        if (mods.isEmpty()) return generatedLoot;
        if (IN_MODIFIERS.isBound()) throw new IllegalStateException("Recursive global loot modifier execution");
        return ScopedValue.where(IN_MODIFIERS, Boolean.TRUE).call(() -> {
            var current = generatedLoot;
            for (var entry : mods) {
                try {
                    current = entry.value().apply(current, context);
                    if (current.size() > 65536) throw new IllegalArgumentException("Excessive loot size");
                } catch (RuntimeException e) {
                    throw new IllegalStateException(entry.origin() + " [" + entry.id() + "]", e);
                }
            }
            return current;
        });
    }

    public interface BreakAccess {
        BlockState highway$lootState();
        boolean highway$claimLoot();
    }

    public static boolean needsBlockState(Block block) {
        if (block == null) return false;
        var st = state();
        if (!st.modifiers.isEmpty()) return true;
        var key = ((IBlockExtension) block).getLootTable();
        return key.isPresent() && st.get(key.get().identifier()) != null;
    }

    public static boolean bound(Block block) {
        if (block == null) return false;
        var key = ((IBlockExtension) block).getLootTable();
        return key.isPresent() && state().get(key.get().identifier()) != null;
    }

    private static LootParams blockParams(BlockBreakInfo info, BlockState state, Identifier tableId) {
        var origin = Vec3.createVectorHelper(info.x + 0.5, info.y + 0.5, info.z + 0.5);
        var builder = new LootParams.Builder(info.world)
                .withParameter(LootContextParams.ORIGIN, origin)
                .withParameter(LootContextParams.BLOCK_STATE, state)
                .withParameter(LootContextParams.TOOL, info.responsible_item_stack)
                .withOptionalParameter(LootContextParams.BLOCK_ENTITY, info.tile_entity)
                .withOptionalParameter(LootContextParams.THIS_ENTITY, info.responsible_entity)
                .withOptionalParameter(LootContextParams.BLOCK_BREAK_INFO, info);
        if (info.wasExploded()) {
            builder.withParameter(LootContextParams.EXPLOSION_RADIUS,
                    info.explosion != null ? info.explosion.explosion_size_vs_blocks : 1.0F);
        }
        return builder.create(LootContextParamSets.BLOCK);
    }

    private static LootParams blockParamsWithNullTool(BlockBreakInfo info, BlockState state) {
        var origin = Vec3.createVectorHelper(info.x + 0.5, info.y + 0.5, info.z + 0.5);
        var builder = new LootParams.Builder(info.world)
                .withParameter(LootContextParams.ORIGIN, origin)
                .withOptionalParameter(LootContextParams.BLOCK_STATE, state)
                .withOptionalParameter(LootContextParams.BLOCK_ENTITY, info.tile_entity)
                .withOptionalParameter(LootContextParams.THIS_ENTITY, info.responsible_entity)
                .withOptionalParameter(LootContextParams.BLOCK_BREAK_INFO, info);
        if (info.wasExploded()) {
            builder.withParameter(LootContextParams.EXPLOSION_RADIUS,
                    info.explosion != null ? info.explosion.explosion_size_vs_blocks : 1.0F);
        }
        if (info.responsible_item_stack != null) {
            builder.withParameter(LootContextParams.TOOL, info.responsible_item_stack);
        }
        return builder.create(info.responsible_item_stack != null && state != null ? LootContextParamSets.BLOCK : null);
    }

    private static BlockState resolveState(Block block, BlockBreakInfo info) {
        var state = ((BreakAccess) info).highway$lootState();
        if (state != null && state.getBlock() == block) return state;
        int meta = info.getMetadata();
        var def = net.minecraft.world.level.block.state.StateDefinition.forBlock(block);
        if (def != null && !def.getProperties().isEmpty() && meta >= def.getStateCount() / def.getExtensionCount()) {
            return null;
        }
        return BlockState.of(block, meta);
    }

    public static Optional<List<ItemStack>> rollBlock(BlockBreakInfo info, RandomGenerator random) {
        if (info == null || info.block == null) return Optional.empty();
        var key = ((IBlockExtension) info.block).getLootTable();
        if (key.isEmpty()) return Optional.of(List.of());
        var table = state().get(key.get().identifier());
        if (table == null) return Optional.empty();
        var params = blockParamsWithNullTool(info, resolveState(info.block, info));
        var ctx = new LootContext.Builder(params)
                .withRandom(new LegacyRandomSource(random.nextLong()))
                .withQueriedLootTableId(key.get().identifier())
                .create(table.getRandomSequence());
        return Optional.of(table.getRandomItems(ctx));
    }

    public static Integer dropBlock(Block block, BlockBreakInfo info) {
        if (block == null || info == null || info.block != block) return null;
        var key = ((IBlockExtension) block).getLootTable();
        if (key.isEmpty()) return 0; // explicit noLootTable()
        var table = state().get(key.get().identifier());
        if (table == null) return null; // fallback to native MITE drop
        if (info.world == null || info.world.isRemote || !((BreakAccess) info).highway$claimLoot()) return 0;
        var params = blockParamsWithNullTool(info, resolveState(block, info));
        var ctx = new LootContext.Builder(params)
                .withQueriedLootTableId(key.get().identifier())
                .create(table.getRandomSequence());
        int count = 0;
        for (var stack : table.getRandomItems(ctx)) {
            count += block.dropBlockAsEntityItem(info, stack);
        }
        return count;
    }

    private record Capture(World world, Object owner, List<EntityItem> items) {}
    private static final ScopedValue<Capture> CAPTURE = ScopedValue.newInstance();

    public static boolean captureFor(Entity owner, EntityItem item) {
        return CAPTURE.isBound() && CAPTURE.get().owner == owner && CAPTURE.get().items.add(item);
    }

    public static boolean capturing(World world) {
        return CAPTURE.isBound() && CAPTURE.get().world == world;
    }

    private static void emitCaptured(World world, Object owner, EntityItem item) {
        if (owner instanceof BlockBreakInfo info)
            org.moddedmite.fishloader.builtin.highway.game.item.WorldComponents.emit(world, item, info);
        else world.spawnEntityInWorld(item);
    }

    public static boolean capture(World world, Entity entity) {
        return CAPTURE.isBound() && CAPTURE.get().world == world && entity instanceof EntityItem item
                && CAPTURE.get().items.add(item);
    }

    // Preserves native EntityItem instances (motion, pickup delay, NBT) when untouched by GLMs.
    private static int collect(World world, Object owner, Identifier tableId, LootParams params,
                               java.util.function.IntSupplier original,
                               java.util.function.ToIntFunction<ItemStack> emit) {
        var capture = new Capture(world, owner, new ArrayList<>());
        int result = ScopedValue.where(CAPTURE, capture).call(original::getAsInt);
        return ScopedValue.where(CAPTURE, new Capture(null, null, List.of())).call(() -> {
            var stackToEntity = new IdentityHashMap<ItemStack, EntityItem>();
            var raw = new ObjectArrayList<ItemStack>();
            for (var entity : capture.items) {
                var stack = entity.getEntityItem();
                if (stack == null || ITEM.getKeyOrNull(stack.getItem()) == null) {
                    capture.items.forEach(item -> emitCaptured(world, owner, item));
                    return result;
                }
                raw.add(stack);
                stackToEntity.put(stack, entity);
            }
            var ctx = new LootContext.Builder(params).withQueriedLootTableId(tableId).create(Optional.empty());
            var output = applyModifiers(raw, ctx);
            int count = result;
            var additions = new ArrayList<ItemStack>();
            for (var stack : output) {
                if (stack == null || stack.stackSize <= 0) continue;
                var kept = stackToEntity.remove(stack);
                if (kept != null) {
                    kept.setEntityItemStack(stack);
                    emitCaptured(world, owner, kept);
                } else {
                    additions.add(stack);
                }
            }
            for (var addition : additions) count += emit.applyAsInt(addition);
            return Math.max(0, count - stackToEntity.size());
        });
    }

    public static int nativeBlock(Block block, BlockBreakInfo info, java.util.function.IntSupplier original) {
        var st = state();
        if (st.modifiers.isEmpty() || info == null || info.world == null || info.world.isRemote || info.block != block
                || (CAPTURE.isBound() && CAPTURE.get().owner == info)) {
            return original.getAsInt();
        }
        var key = ((IBlockExtension) block).getLootTable();
        var tableId = key.map(ResourceKey::identifier).orElse(null);
        var params = blockParamsWithNullTool(info, resolveState(block, info));
        return collect(info.world, info, tableId, params, original,
                stack -> block.dropBlockAsEntityItem(info, stack));
    }

    private static Identifier entityId(Entity entity) {
        return entity == null ? null : Highway.getEntityType(entity.getClass()).map(ENTITY_TYPE::getKey).orElse(null);
    }

    private static Identifier entityTableId(Entity entity) {
        var id = entityId(entity);
        return id == null ? null : id.withPrefix("entities/");
    }

    private static LootParams entityParams(EntityLivingBase victim, boolean playerKill, DamageSource damage) {
        var origin = Vec3.createVectorHelper(victim.posX, victim.posY, victim.posZ);
        var builder = new LootParams.Builder(victim.worldObj)
                .withParameter(LootContextParams.THIS_ENTITY, victim)
                .withParameter(LootContextParams.ORIGIN, origin)
                .withParameter(LootContextParams.DAMAGE_SOURCE, damage)
                .withOptionalParameter(LootContextParams.ATTACKING_ENTITY, damage != null ? damage.getResponsibleEntity() : null)
                .withOptionalParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, damage != null ? damage.getImmediateEntity() : null);
        if (playerKill && damage != null && damage.getResponsibleEntity() instanceof EntityPlayer player) {
            builder.withParameter(LootContextParams.LAST_DAMAGE_PLAYER, player);
        }
        return builder.create(LootContextParamSets.ENTITY);
    }

    public static Optional<List<ItemStack>> rollEntity(Identifier tableId, LootParams params, RandomGenerator random) {
        var table = state().get(tableId);
        if (table == null) return Optional.empty();
        var ctx = new LootContext.Builder(params)
                .withRandom(new LegacyRandomSource(random.nextLong()))
                .withQueriedLootTableId(tableId)
                .create(table.getRandomSequence());
        return Optional.of(table.getRandomItems(ctx));
    }

    public static boolean dropEntity(EntityLivingBase victim, boolean playerKill, DamageSource damage) {
        var tableId = entityTableId(victim);
        var table = tableId == null ? null : state().get(tableId);
        if (table == null) return false;
        if (!victim.worldObj.isRemote) {
            var params = entityParams(victim, playerKill, damage);
            var ctx = new LootContext.Builder(params)
                    .withQueriedLootTableId(tableId)
                    .create(table.getRandomSequence());
            for (var stack : table.getRandomItems(ctx)) victim.dropItemStack(stack);
        }
        return true;
    }

    public static void nativeEntity(EntityLivingBase victim, boolean playerKill, DamageSource damage, Runnable original) {
        var st = state();
        if (st.modifiers.isEmpty() || victim.worldObj.isRemote
                || (CAPTURE.isBound() && CAPTURE.get().owner == victim)) {
            original.run();
            return;
        }
        var tableId = entityTableId(victim);
        var params = entityParams(victim, playerKill, damage);
        collect(victim.worldObj, victim, tableId, params,
                () -> { original.run(); return 0; },
                stack -> { victim.dropItemStack(stack); return 1; });
    }

    public static boolean fillOnce(IInventory inventory, NBTTagCompound data, ResourceKey<LootTable> key, long seed) {
        String flag = "fish:loot_filled";
        if (data.getBoolean(flag)) return false;
        var table = table(key).orElse(null);
        if (table == null) return false;
        var params = new LootParams.Builder(null)
                .withParameter(LootContextParams.ORIGIN, Vec3.createVectorHelper(0, 0, 0))
                .create(LootContextParamSets.CHEST);
        if (!table.fill(inventory, params, seed)) return false;
        data.setBoolean(flag, true);
        return true;
    }
}
