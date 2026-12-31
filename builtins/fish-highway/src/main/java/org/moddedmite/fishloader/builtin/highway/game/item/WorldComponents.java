package org.moddedmite.fishloader.builtin.highway.game.item;

import net.minecraft.network.chat.Component;
import java.util.*;
import net.neoforged.neoforge.common.extensions.IBlockEntityExtension;
import net.neoforged.neoforge.common.extensions.IEntityExtension;
import org.moddedmite.fishloader.builtin.highway.game.attachment.AttachmentNetwork;
import org.moddedmite.fishloader.builtin.highway.game.events.Placement;
import net.minecraft.*;
import net.minecraft.core.component.*;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.CustomData;
import org.moddedmite.fishloader.builtin.highway.game.serialization.ComponentSerialization;
import static net.minecraft.core.component.DataComponents.*;

/** World objects persist explicit values. Inventories remain owned by the host tile. */
public final class WorldComponents {
    public interface Carrier {
        WorldComponents highway$existingComponents();
        WorldComponents highway$worldComponents();
    }
    private static final String KEY = "HighwayComponents";
    private final Object owner;
    private final PatchedDataComponentMap values;
    private boolean importing;
    private DataComponentMap sent = DataComponentMap.EMPTY;
    private boolean observed;
    private final Set<DataComponentType<?>> implicit = new HashSet<>();
    // Retain the identity of transferred values so removing one after placement
    // suppresses the item's default when the block is picked up again.
    private final Set<DataComponentType<?>> transferred = new HashSet<>();
    private boolean portable;
    private ItemContainerContents previous;
    private boolean inventoryMatches(IInventory inv) {
        if (previous == null || previous.getSlots() != inv.getSizeInventory()) return false;
        for (int i = 0; i < previous.getSlots(); i++) {
            var old = previous.getSlot(i);
            var item = inv.getStackInSlot(i);
            if (old.amount() != (item == null ? 0 : item.stackSize) || !old.resource().matches(item)) return false;
        }
        return true;
    }
    private ContainerLoot pending;

    public WorldComponents(Object owner) {
        this.owner = owner;
        values = new PatchedDataComponentMap(DataComponentMap.EMPTY, this::validate);
        values.onCommit(this::apply);
    }

    private boolean allowed(DataComponentType<?> type) {
        return type.worldWritable() && (owner instanceof IEntityExtension entity ? entity.canApplyComponent(type)
                : ((IBlockEntityExtension)owner).canApplyComponent(type));
    }

    private void validate(DataComponentMap map) {
        if (importing) return;
        for (var type : map.keySet()) {
            if (!allowed(type))
                throw new IllegalArgumentException("Component denied on world object " + type);
        }
        if (!(owner instanceof TileEntity)) return;
        var contents = map.get(CONTAINER);
        if (map.has(CONTAINER_LOOT) && !(owner instanceof RandomizableContainer))
            throw new IllegalArgumentException("Tile cannot hold pending loot");
        if (map.has(CONTAINER_LOOT) && contents != null)
            throw new IllegalArgumentException("Remove existing container before assigning pending loot");
        if (contents == null || contents == previous) return;
        if (!(owner instanceof IInventory inv) || contents.getSlots() > inv.getSizeInventory())
            throw new IllegalArgumentException("Container exceeds inventory capacity");
        for (int i = 0; i < contents.getSlots(); i++) {
            var item = contents.copyStackInSlot(i);
            if (item != null && (item.stackSize > Math.min(inv.getInventoryStackLimit(), item.getMaxStackSize())
                    || !inv.isItemValidForSlot(i, item))) throw new IllegalArgumentException("Invalid inventory slot " + i);
        }
    }

    private void collectNative(DataComponentMap.Builder builder) {
        if (owner instanceof EntityLiving mob) {
            if (mob.hasCustomNameTag()) builder.set(CUSTOM_NAME, Component.literal(mob.getCustomNameTag()));
            var tag = new NBTTagCompound();
            tag.setBoolean("CustomNameVisible", mob.getAlwaysRenderNameTag());
            if (mob instanceof EntityAgeable animal) tag.setInteger("Age", animal.getGrowingAge());
            if (mob instanceof EntitySheep sheep) {
                tag.setByte("Color", (byte)sheep.getFleeceColor());
                tag.setBoolean("Sheared", sheep.getSheared());
            }
            builder.set(ENTITY_DATA, CustomData.of(tag));
        }
        if (owner instanceof TileEntity tile && tile.hasCustomName()) builder.set(CUSTOM_NAME, Component.literal(tile.getCustomInvName()));
        if (owner instanceof TileEntitySign sign) {
            var tag = new NBTTagCompound();
            for (int i = 0; i < sign.signText.length; i++) tag.setString("Text" + (i + 1), sign.signText[i]);
            builder.set(BLOCK_ENTITY_DATA, CustomData.of(tag));
        }
    }

    public static void applyMobData(EntityLiving living, CustomData data) {
        if (data == null) return;
        var tag = data.copyTag();
        if (tag.hasKey("CustomNameVisible")) living.setAlwaysRenderNameTag(tag.getBoolean("CustomNameVisible"));
        if (living instanceof EntityAgeable animal && tag.hasKey("Age")) animal.setGrowingAge(tag.getInteger("Age"));
        if (living instanceof EntitySheep sheep) {
            if (tag.hasKey("Color")) sheep.setFleeceColor(tag.getByte("Color") & 15);
            if (tag.hasKey("Sheared")) sheep.setSheared(tag.getBoolean("Sheared"));
        }
    }

    private void apply(DataComponentMap map) {
        if (importing) return;
        importing = true;
        try {
            if (owner instanceof IEntityExtension entity) entity.applyImplicitComponents(map);
            else ((IBlockEntityExtension)owner).applyImplicitComponents(map);
        } finally { importing = false; }
        World level = owner instanceof Entity e ? e.worldObj : ((TileEntity)owner).getWorldObj();
        if (owner instanceof TileEntity tile) applyTile(tile, map);
        if (owner instanceof EntityLiving mob) {
            applyMobData(mob, map.get(ENTITY_DATA));
            String name = map.has(CUSTOM_NAME) ? map.get(CUSTOM_NAME).getString() : "";
            if (!name.equals(mob.getCustomNameTag())) mob.setCustomNameTag(name);
        }
        if (level instanceof WorldServer) Placement.afterCommit(level, this::publish);
    }

    private void applyTile(TileEntity tile, DataComponentMap map) {
        tile.setCustomInvName(map.has(CUSTOM_NAME) ? map.get(CUSTOM_NAME).getString() : null);
        if (tile instanceof TileEntitySign sign && map.has(BLOCK_ENTITY_DATA)) {
            var tag = map.get(BLOCK_ENTITY_DATA).copyTag();
            for (int i = 0; i < sign.signText.length; i++) {
                String key = "Text" + (i + 1);
                if (tag.hasKey(key)) sign.signText[i] = tag.getString(key);
            }
        }
        var contents = map.get(CONTAINER);
        importing = true;
        try {
            if (owner instanceof IInventory inv && contents != previous) {
                if (owner instanceof RandomizableContainer rc) rc.setLootTable(null, 0);
                portable = contents != null;
                previous = contents;
                for (int i = 0; i < inv.getSizeInventory(); i++)
                    inv.setInventorySlotContents(i, contents != null && i < contents.getSlots() ? contents.copyStackInSlot(i) : null);
            }
            var loot = map.get(CONTAINER_LOOT);
            if (owner instanceof RandomizableContainer rc && !Objects.equals(pending, loot)) {
                pending = loot;
                rc.setLootTable(loot == null ? null : net.minecraft.resources.ResourceKey.create(
                        net.minecraft.core.registries.Registries.LOOT_TABLE, loot.lootTable()), loot == null ? 0 : loot.seed());
            }
            if (tile.getWorldObj() != null) tile.onInventoryChanged();
        } finally { importing = false; }
    }

    private void refreshImplicit() {
        if (importing) return;
        importing = true;
        try {
            var builder = DataComponentMap.builder();
            collectNative(builder);
            if (owner instanceof IEntityExtension entity) entity.collectImplicitComponents(builder);
            else ((IBlockEntityExtension)owner).collectImplicitComponents(builder);
            var current = builder.build();
            for (var type : implicit) if (!current.has(type)) values.remove(type);
            implicit.clear();
            for (var entry : current) {
                implicit.add(entry.type());
                if (!Objects.equals(values.get(entry.type()), entry.value()))
                    values.applyPatch(DataComponentPatch.builder().set(entry).build());
            }
        } finally { importing = false; }
    }

    public PatchedDataComponentMap mutable() {
        if (importing) return values;
        refreshImplicit();
        if (!(owner instanceof TileEntity) || !(owner instanceof IInventory inv)) return values;
        importing = true;
        try {
            if (owner instanceof RandomizableContainer rc) {
                pending = rc.getLootTable() == null ? null : new ContainerLoot(rc.getLootTable().identifier(), rc.getLootTableSeed());
                if (pending == null) values.remove(CONTAINER_LOOT);
                else values.set(CONTAINER_LOOT, pending);
            }
            ItemContainerContents next = null;
            if (!(owner instanceof RandomizableContainer rc && rc.getLootTable() != null)
                    && inv.getSizeInventory() <= ItemContainerContents.MAX_SIZE) {
                if (inventoryMatches(inv)) return values;
                var stacks = new ArrayList<ItemStack>();
                for (int i = 0; i < inv.getSizeInventory(); i++) stacks.add(inv.getStackInSlot(i));
                next = ItemContainerContents.fromItems(stacks);
            }
            if (!Objects.equals(previous, next)) {
                previous = next;
                if (next == null) values.remove(CONTAINER);
                else values.set(CONTAINER, next);
            }
        } finally { importing = false; }
        return values;
    }

    public DataComponentMap view() { return mutable(); }

    public void save(NBTTagCompound root) {
        var tag = new NBTTagCompound();
        refreshImplicit();
        var patch = values.asPatch();
        if (owner instanceof IInventory && owner instanceof TileEntity) patch = patch.without(CONTAINER);
        if (owner instanceof RandomizableContainer) patch = patch.without(CONTAINER_LOOT);
        if (owner instanceof EntityLiving) patch = patch.without(CUSTOM_NAME).without(ENTITY_DATA);
        if (owner instanceof TileEntity) patch = patch.without(CUSTOM_NAME);
        if (owner instanceof TileEntitySign) patch = patch.without(BLOCK_ENTITY_DATA);
        for (var type : implicit) patch = patch.without(type);
        var changes = DataComponentPatch.builder();
        for (var type : transferred) if (!values.has(type)) changes.remove(type);
        for (var type : patch.entrySet()) changes.set(values.getTyped(type.getKey()));
        ComponentSerialization.write(tag, changes.build());
        if (portable) tag.setBoolean("portable", true);
        if (transferred.contains(CUSTOM_NAME) && values.has(CUSTOM_NAME)) tag.setBoolean("named", true);
        if (tag.hasNoTags()) root.removeTag(KEY);
        else root.setCompoundTag(KEY, tag);
    }

    public void load(NBTTagCompound root) {
        var tag = root.getCompoundTag(KEY);
        importing = true;
        try {
            previous = null;
            pending = null;
            portable = tag.getBoolean("portable");
            var patch = ComponentSerialization.read(tag);
            for (var entry : patch.entrySet()) if (!allowed(entry.getKey())) patch = patch.without(entry.getKey());
            transferred.clear();
            implicit.clear();
            if (owner instanceof TileEntity) {
                for (var type : patch.keySet()) if (transferable(type)) transferred.add(type);
                if (tag.getBoolean("named")) transferred.add(CUSTOM_NAME);
            }
            values.restorePatch(owner instanceof IInventory && owner instanceof TileEntity ? patch.without(CONTAINER) : patch);
        } finally { importing = false; }
        if (observed) {
            World level = owner instanceof Entity e ? e.worldObj : ((TileEntity)owner).getWorldObj();
            if (level instanceof WorldServer) Placement.afterCommit(level, this::syncImplicitComponents);
        }
    }

    public static boolean accepts(Block block, World world, ItemStack stack) {
        if (!stack.has(CONTAINER) && !stack.has(CONTAINER_LOOT) && !stack.has(BLOCK_ENTITY_DATA)) return true;
        if (!(block instanceof ITileEntityProvider provider)) return false;
        var tile = provider.createNewTileEntity(world);
        if (tile == null || stack.has(CONTAINER_LOOT) && !(tile instanceof RandomizableContainer)) return false;
        try {
            var proposed = DataComponentMap.builder();
            if (stack.has(CONTAINER)) proposed.set(CONTAINER, stack.get(CONTAINER));
            if (stack.has(CONTAINER_LOOT)) proposed.set(CONTAINER_LOOT, stack.get(CONTAINER_LOOT));
            new WorldComponents(tile).validate(proposed.build());
            return true;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private static boolean transferable(DataComponentType<?> type) {
        return type.transfersToBlock() && type != BLOCK_ENTITY_DATA && type != BLOCK_STATE
                && type != MiteDataComponents.SUBTYPE && type != MAP_ID;
    }

    public static void place(TileEntity tile, ItemStack stack) {
        var target = ((Carrier)tile).highway$worldComponents();
        var transferred = new HashSet<DataComponentType<?>>();
        var patch = DataComponentPatch.builder();
        var effective = stack.getComponents();
        var nativeDefaults = org.moddedmite.fishloader.builtin.highway.game.item.NativeItemDefaults.nativeValues(stack);
        var explicit = stack.getComponentsPatch();
        // Include mod-provided defaults without turning R196 item properties into tile data.
        for (var entry : effective) {
            var type = entry.type();
            if (!transferable(type) || type == CONTAINER || type == CONTAINER_LOOT) continue;
            if (!explicit.isPatched(type) && Objects.equals(nativeDefaults.get(type), entry.value())) continue;
            if (!target.allowed(type)) throw new IllegalArgumentException("Component denied on placement " + type);
            transferred.add(type);
            patch.set(entry);
        }
        for (var entry : explicit.entrySet()) {
            var type = entry.getKey();
            if (!transferable(type) || entry.getValue().isPresent()) continue;
            if (!target.allowed(type)) throw new IllegalArgumentException("Component denied on placement " + type);
            transferred.add(type);
            if (type != CONTAINER) patch.remove(type);
        }
        if (stack.has(CONTAINER_LOOT)) patch.remove(CONTAINER).set(CONTAINER_LOOT, stack.get(CONTAINER_LOOT));
        if (stack.has(CONTAINER)) {
            patch.remove(CONTAINER_LOOT);
            patch.set(CONTAINER, stack.get(CONTAINER));
        }
        var changes = patch.build();
        if (!changes.isEmpty()) target.mutable().applyPatch(changes);
        target.transferred.clear();
        target.transferred.addAll(transferred);
        if (stack.has(CONTAINER)) target.portable = true;
    }

    /** A removal scope reserves inventory until the matching drop actually spawns. */
    public static final ScopedValue<Harvest> HARVEST = ScopedValue.newInstance();

    public static final class Harvest {
        private TileEntity tile;
        private ItemContainerContents contents;
        private boolean claimed;
        private boolean emitting;

        public boolean deliver(ItemStack candidate, java.util.function.BooleanSupplier spawn) {
            if (claimed || emitting || contents == null || candidate.stackSize != 1 || candidate.has(CONTAINER_LOOT))
                return spawn.getAsBoolean();
            var existing = candidate.get(CONTAINER);
            if (existing != null) {
                for (int i = 0; i < existing.getSlots(); i++)
                    if (existing.getSlot(i).amount() > 0) return spawn.getAsBoolean();
            }
            emitting = true;
            try {
                candidate.set(CONTAINER, contents);
                boolean spawned = spawn.getAsBoolean();
                claimed = spawned && contents.equals(candidate.get(CONTAINER));
                return spawned;
            } finally {
                if (!claimed) {
                    if (existing == null) candidate.remove(CONTAINER);
                    else candidate.set(CONTAINER, existing);
                }
                emitting = false;
            }
        }

        public void reserve(TileEntity source) {
            reserve(source, IBlockEntityExtension.DropCause.PLAYER);
        }

        private void reserve(TileEntity source, IBlockEntityExtension.DropCause cause) {
            if (!(source instanceof IInventory inv)) return;
            var holder = ((Carrier)source).highway$worldComponents();
            if (!((IBlockEntityExtension)source).carryInventory(cause, holder.portable)) return;
            contents = holder.mutable().get(CONTAINER);
            if (contents == null) return;
            tile = source;
            holder.importing = true;
            for (int i = 0; i < inv.getSizeInventory(); i++) inv.setInventorySlotContents(i, null);
        }

        public void finish(World world, int x, int y, int z) {
            if (tile == null) return;
            var holder = ((Carrier)tile).highway$worldComponents();
            holder.importing = false;
            if (claimed) return;
            boolean restore = world.getBlockTileEntity(x,y,z) == tile;
            for (int i = 0; i < contents.getSlots(); i++) {
                var stack = contents.copyStackInSlot(i);
                if (stack == null) continue;
                if (restore) ((IInventory)tile).setInventorySlotContents(i, stack);
                else world.spawnEntityInWorld(new EntityItem(world, x + .5, y + .5, z + .5, stack));
            }
        }
    }

    public static ItemStack drop(BlockBreakInfo info, ItemStack stack) {
        if (info.tile_entity == null || stack == null || stack.stackSize != 1
                || !(stack.getItem() instanceof ItemBlock form) || form.getBlock() != info.block) return stack;
        var holder = ((Carrier)info.tile_entity).highway$worldComponents();
        var copy = stack.copy();
        holder.transfer(copy, false);
        return copy;
    }

    private static <T> void add(DataComponentMap.Builder builder, TypedDataComponent<T> entry) {
        builder.set(entry.type(), entry.value());
    }

    private DataComponentMap tracked() {
        var builder = DataComponentMap.builder();
        for (var entry : values) if (entry.type().syncToTracking()) add(builder, entry);
        return builder.build();
    }

    private static DataComponentPatch difference(DataComponentMap old, DataComponentMap next) {
        var patch = DataComponentPatch.builder();
        for (var type : old.keySet()) if (!next.has(type)) patch.remove(type);
        for (var entry : next) if (!Objects.equals(entry.value(), old.get(entry.type()))) patch.set(entry);
        return patch.build();
    }

    public void snapshot(ServerPlayer player) {
        // A new observer must not consume an implicit change owed to existing observers.
        refreshImplicit();
        if (observed) publish();
        else sent = tracked();
        AttachmentNetwork.components(owner, player, difference(DataComponentMap.EMPTY, sent));
        observed = true;
    }

    public void syncImplicitComponents() {
        if (importing) return;
        refreshImplicit();
        World level = owner instanceof Entity e ? e.worldObj : ((TileEntity)owner).getWorldObj();
        if (level instanceof WorldServer) Placement.afterCommit(level, this::publish);
    }

    private void publish() {
        var next = tracked();
        var patch = difference(sent, next);
        if (!patch.isEmpty()) AttachmentNetwork.components(owner, null, patch);
        sent = next;
        observed = true;
    }

    public void receive(DataComponentPatch patch, boolean initial) throws java.io.IOException {
        for (var type : patch.keySet()) if (!type.syncToTracking() || !allowed(type))
            throw new java.io.IOException("Untracked or denied component");
        mutable();
        if (initial) {
            var update = DataComponentPatch.builder();
            for (var type : tracked().keySet()) if (patch.get(type) == null) update.remove(type);
            for (var change : patch.entrySet()) merge(update, change.getKey(), patch);
            patch = update.build();
        }
        if (!patch.isEmpty()) {
            try { values.applyPatch(patch); }
            catch (IllegalArgumentException ex) { throw new java.io.IOException("Invalid world components", ex); }
        }
    }

    private static <T> void merge(DataComponentPatch.Builder update, DataComponentType<T> type, DataComponentPatch patch) {
        var value = patch.get(type);
        if (value.isPresent()) update.set(type, value.get());
        else update.remove(type);
    }

    public void copyFrom(Entity source, boolean death) {
        var patch = DataComponentPatch.builder();
        for (var entry : ((Carrier)source).highway$worldComponents().view()) {
            if ((entry.type() == CUSTOM_NAME && source instanceof EntityLiving) || !allowed(entry.type())) continue;
            if (death && !entry.type().copyOnDeath()) {
                patch.remove(entry.type());
                continue;
            }
            patch.set(entry);
        }
        mutable().applyPatch(patch.build());
    }

    private void transfer(ItemStack copy, boolean includeInventory) {
        var patch = DataComponentPatch.builder();
        var current = mutable();
        for (var type : transferred) if (transferable(type) && !current.has(type)) patch.remove(type);
        for (var entry : current) {
            var type = entry.type();
            if (!transferable(type) && !(type == BLOCK_ENTITY_DATA && owner instanceof TileEntitySign)) continue;
            if (!includeInventory && (type == CONTAINER || type == CONTAINER_LOOT)) continue;
            patch.set(entry);
        }
        copy.applyComponents(patch.build());
    }

    public static ItemStack pick(TileEntity tile, ItemStack stack, boolean privileged) {
        if (tile == null || stack == null) return stack;
        var copy = stack.copy();
        if (privileged) ((Carrier)tile).highway$worldComponents().transfer(copy, true);
        if (tile.hasCustomName()) copy.set(CUSTOM_NAME, Component.literal(tile.getCustomInvName()));
        if (!privileged) return copy;
        var data = new NBTTagCompound();
        tile.writeToNBT(data);
        for (Object raw : data.getTags().toArray()) {
            String key = ((NBTBase)raw).getName();
            if (StackPayloads.protectedField(key) || key.equals("LootTable") || key.equals("LootTableSeed")
                    || key.equals("CustomName")) data.removeTag(key);
        }
        if (!data.hasNoTags()) copy.set(BLOCK_ENTITY_DATA, CustomData.of(data));
        return copy;
    }

    public static boolean emit(World world, Entity entity, BlockBreakInfo info) {
        if (HARVEST.isBound() && info.tile_entity != null && info.tile_entity == HARVEST.get().tile
                && entity instanceof EntityItem item && item.getEntityItem().getItem() instanceof ItemBlock block
                && block.getBlock() == info.block)
            return HARVEST.get().deliver(item.getEntityItem(), () -> world.spawnEntityInWorld(item));
        return world.spawnEntityInWorld(entity);
    }

    public static int harvest(TileEntity tile, IBlockEntityExtension.DropCause cause, java.util.function.IntSupplier action) {
        if (tile == null || tile.getWorldObj() == null || tile.getWorldObj().isRemote
                || HARVEST.isBound() && HARVEST.get().tile == tile) return action.getAsInt();
        var world = tile.getWorldObj();
        var harvest = new Harvest();
        try {
            harvest.reserve(tile, cause);
            return ScopedValue.where(HARVEST, harvest).call(action::getAsInt);
        } finally {
            harvest.finish(world, tile.xCoord, tile.yCoord, tile.zCoord);
        }
    }

    public static boolean reserved(BlockBreakInfo info) {
        return HARVEST.isBound() && info.tile_entity != null && HARVEST.get().tile == info.tile_entity;
    }
}
