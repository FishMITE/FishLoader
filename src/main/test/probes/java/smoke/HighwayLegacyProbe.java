package smoke;

import com.google.common.eventbus.Subscribe;
import net.minecraft.Block;
import net.minecraft.BlockConstants;
import net.minecraft.CreativeTabs;
import net.minecraft.EntityItem;
import net.minecraft.EntityList;
import net.minecraft.EntityEnderCrystal;
import net.minecraft.EntityEggInfo;
import net.minecraft.TileEntity;
import net.minecraft.World;
import net.xiaoyu233.fml.reload.event.EntityRegisterEvent;
import net.xiaoyu233.fml.reload.event.TileEntityRegisterEvent;
import net.xiaoyu233.fml.reload.utils.EntityUtil;
import net.xiaoyu233.fml.reload.utils.IdUtil;
import net.minecraft.Item;
import net.minecraft.ItemBlock;
import net.minecraft.ItemStack;
import net.minecraft.Material;
import net.minecraft.NBTTagCompound;
import net.minecraft.Potion;
import net.minecraft.StatList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.xiaoyu233.fml.api.INamespaced;
import net.xiaoyu233.fml.api.block.IBlock;
import net.xiaoyu233.fml.api.item.IItem;
import net.xiaoyu233.fml.api.item.IItemStack;
import net.xiaoyu233.fml.relaunch.Bootstrap;
import net.xiaoyu233.fml.relaunch.ModEntrypoints;
import net.xiaoyu233.fml.reload.event.BlockRegistryEvent;
import net.xiaoyu233.fml.reload.event.ItemRegistryEvent;
import net.xiaoyu233.fml.reload.event.MITEEvents;
import net.xiaoyu233.fml.reload.event.RecipeRegistryEvent;
import net.xiaoyu233.fml.reload.utils.id.IdAllocator;
import net.xiaoyu233.fml.reload.utils.id.IdType;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemSlots;
import org.moddedmite.fishloader.builtin.highway.game.serialization.BlockSerialization;
import org.moddedmite.fishloader.builtin.highway.game.serialization.ItemStackSerialization;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

/** Run the old event API alongside the separately compiled Highway example. */
@SuppressWarnings("deprecation")
public final class HighwayLegacyProbe {
    public static void main(String[] args) throws Exception {
        Bootstrap.launch("smoke.HighwayLegacyProbe$Target", args, "server".equals(args[0]));
    }

    public static final class OldProjectile extends net.minecraft.EntitySnowball {
        public OldProjectile(World world) { super(world); }
    }

    public static final class LateProjectile extends net.minecraft.EntitySnowball {
        public LateProjectile(World world) { super(world); }
    }

    public static final class OldStorage extends TileEntity {}

    public static final class Target {
        private EntityRegisterEvent entities;
        private String mode;

        @Subscribe
        public void registerEntities(EntityRegisterEvent event) {
            entities = event;
            int allocated = IdUtil.getNextEntityID();
            if (allocated <= 200 || allocated == 541 || allocated == 542) throw new AssertionError("Occupied slot");
            event.register(OldProjectile.class, "ignored_namespace", "OldProjectile", 200, 12, 34);
            if (EntityList.getEntityID(OldProjectile.class) == 200) throw new AssertionError("Legacy entity ID was used");
        }

        @Subscribe
        public void registerTiles(TileEntityRegisterEvent event) {
            event.register(OldStorage.class, "OldStorage");
        }

        private void checkTypes(boolean mapped) {
            var registry = BuiltInRegistries.ENTITY_TYPE;
            var old = registry.getValueOrThrow(Identifier.parse("compat:old_projectile"));
            var modern = registry.getValueOrThrow(Identifier.parse("example:shared_type"));
            var egg = (EntityEggInfo) EntityList.entityEggs.get(541);
            var savedEgg = new ItemStack(Item.monsterPlacer, 1, 541).writeToNBT(new NBTTagCompound());
            if (!"compat:old_projectile".equals(savedEgg.getString("subtype"))
                    || ItemStack.loadItemStackFromNBT(savedEgg).getItemSubtype() != 541) {
                throw new AssertionError("Legacy spawn egg");
            }
            if (registry.byId(541) != old || registry.getId(modern) <= 542 || egg.primaryColor != 12
                    || egg.secondaryColor != 34 || old.create(null).getType() != old
                    || EntityList.createEntityByName("OldProjectile", null).getType() != old
                    || EntityList.createEntityByName("compat:old_projectile", null).getType() != old
                    || !"compat".equals(EntityUtil.getNamespace(OldProjectile.class))
                    || !"example".equals(EntityUtil.getNamespace(modern.implementation()))) {
                throw new AssertionError("Inconsistent legacy entity");
            }
            var tile = BuiltInRegistries.BLOCK_ENTITY_TYPE.getValueOrThrow(Identifier.parse(
                    mapped ? "compat:custom_storage" : "compat:old_storage"));
            var tag = new NBTTagCompound();
            tile.create().writeToNBT(tag);
            if (!tile.key().identifier().toString().equals(tag.getString("id")) || TileEntity.createAndLoadEntity(tag).getType() != tile) {
                throw new AssertionError("Inconsistent legacy block entity");
            }
        }

        private final IdAllocator ids = new IdAllocator("compat");
        private final int ingotSlot = ids.getItemId("ingot");
        private Block ore;
        private Item ingot;
        private Item direct;
        private Item unnamed;
        private int recipes;
        private int soundEvents;

        @Subscribe
        public void sounds(net.xiaoyu233.fml.reload.event.SoundsRegisterEvent event) {
            event.registerSound(new net.minecraft.ResourceLocation("example", "legacy.click", false));
            soundEvents++;
        }

        public static void main(String[] args) throws Exception {
            var listener = new Target();
            listener.mode = args[1];
            if ("server".equals(args[0]) && "main".equals(args[1])) {
                var fresh = new IdAllocator("fresh").setCount(IdType.ITEM, 1);
                int id = fresh.getItemId("last");
                if (id + 256 != 31999 || new IdAllocator("fresh").getItemId("last") != id) {
                    throw new AssertionError("Lost the final legacy item allocation");
                }
            }
            var bus = MITEEvents.MITE_EVENT_BUS;
            bus.register(listener);
            if ("early".equals(args[1])) {
                if (EntityList.getClassFromID(541) != OldProjectile.class) throw new AssertionError("Early entity");
                new OldStorage();
                StatList.nopInit();
            }
            if ("server".equals(args[0])) ModEntrypoints.initializeServer();
            else {
                ModEntrypoints.initializeClient();
                new net.minecraft.SoundManager(new net.minecraft.SimpleReloadableResourceManager(null),
                        null, new java.io.File("missing-sound-fixture"));
                if (listener.soundEvents != 1) throw new AssertionError("Legacy sounds " + listener.soundEvents);
            }
            StatList.nopInit();
            listener.checkTypes("mapped".equals(args[1]));
            bus.unregister(listener);
            if (listener.recipes != 1) throw new AssertionError("Missing recipe event");
            listener.verifyBindings();
            listener.checkReplay();
            checkNamespaces();
            if ("conflict".equals(args[1])) {
                BuiltInRegistries.freeze();
                if ("client".equals(args[0])) SoundChecks.verify();
                if (!Identifier.parse("wrong:manual").equals(ITEM.getKey(Item.itemsList[6000]))) {
                    throw new AssertionError("Legacy namespace overrode the explicit modern mapping");
                }
                System.out.println("Highway ignored legacy namespace");
                return;
            }
            boolean mapped = "mapped".equals(args[1]);
            if ("orphan".equals(args[1])) {
                try {
                    BuiltInRegistries.freeze();
                    throw new AssertionError("Unregistered item survived freeze");
                } catch (IllegalStateException expected) {
                    if (!expected.getMessage().contains("Some intrusive holders were not registered")
                            || listener.unnamed.builtInRegistryHolder().isBound() || BuiltInRegistries.isFrozen()) throw expected;
                    System.out.println("ORPHAN_ITEM_REJECTED");
                    return;
                }
            }
            if (!mapped) {
                reject(() -> new ItemStack(listener.unnamed).writeToNBT(new NBTTagCompound()));
                net.minecraft.core.Registry.register(ITEM, "compat:manual", listener.unnamed);
            }
            if (mapped) {
                if (Item.itemsList[4098] != null) throw new AssertionError("Configured slot was reused");
                new LegacyItem(4098 - 256);
            }
            BuiltInRegistries.freeze();
            if ("client".equals(args[0])) SoundChecks.verify();
            SmeltingChecks.verify();
            LootChecks.verify();
            if ("client".equals(args[0])) {
                new net.minecraft.LanguageManager(null, "en_US").onResourceManagerReload(
                        new net.minecraft.SimpleReloadableResourceManager(null));
                AdvancementScreenChecks.verify();
            }
            Class.forName("example.HighwayMod").getMethod("verifyMaterialCodec").invoke(null);
            reject(IdUtil::getNextEntityID);
            reject(() -> listener.entities.register(LateProjectile.class, "compat", "Late", 800));
            if (EntityList.getClassFromID(800) != null) throw new AssertionError("Late mapping");
            if (!BuiltInRegistries.isFrozen()) throw new AssertionError("Mixed registry did not freeze");
            listener.verifyBindings();
            if (mapped) {
                BlockSerialization.requireWorldReady();
                if (!"compat:aliased_block".equals(BlockSerialization.name(3005))) throw new AssertionError("Block key");
                ItemStackSerialization.requireWorldReady();
                var tag = new ItemStack(3005).writeToNBT(new NBTTagCompound());
                if (!"compat:aliased_block".equals(tag.getString("id")) || ItemStack.loadItemStackFromNBT(tag).itemID != 3005
                        || !"compat:manual".equals(ItemStackSerialization.name(6000))
                        || !"compat:reserved".equals(ItemStackSerialization.name(4098))) {
                    throw new AssertionError("Invalid legacy persistence mapping");
                }
            } else {
                ItemStackSerialization.requireWorldReady();
                BlockSerialization.requireWorldReady();
                if (!"compat:aliased_block".equals(BlockSerialization.name(3005))) {
                    throw new AssertionError("Explicit legacy block key was not forwarded");
                }
                if (!"compat:manual".equals(ItemStackSerialization.name(6000)))
                    throw new AssertionError("Explicit item key was not published");
            }
            reject(() -> new Ore(3006));
            reject(() -> new LegacyItem(6001 - 256));
            reject(() -> new ItemRegistryEvent().register("later", "changed", Item.bed));
            reject(() -> new BlockRegistryEvent().registerBlock(Block.stone, "changed"));
            if (Block.blocksList[3006] != null || Item.itemsList[6001] != null) {
                throw new AssertionError("Late legacy writes reached game arrays");
            }
            System.out.println("Highway and legacy verified " + args[1]);
        }

        @Subscribe
        public void items(ItemRegistryEvent event) {
            ingot = new LegacyItem(ingotSlot - 256);
            direct = new LegacyItem(ids.getItemId("direct"));
            unnamed = new LegacyItem(6000 - 256);
            event.register("Compat", "shared_texture", ingot);
            event.register("compat", direct);
            try {
                event.register("ignored_namespace", "shared_texture", unnamed);
                if (!"mapped".equals(mode) && !"conflict".equals(mode)) {
                    throw new AssertionError("Accepted a legacy registration without a stable key");
                }
            } catch (IllegalStateException missingKey) {
                if ("mapped".equals(mode) || "conflict".equals(mode)) throw missingKey;
            }
            ore = new Ore(ids.getBlockId("ore"));
            event.registerItemBlock("Compat", "unrelated_texture", ore);
        }

        @Subscribe
        public void blocks(BlockRegistryEvent event) {
            event.registerBlock(ore, "new_texture");
            var second = new Ore(ids.getBlockId("second"));
            event.registerBlock("Compat", "second", second);
            new ItemRegistryEvent().registerItemBlock("Compat", second);
        }

        @Subscribe
        public void recipes(RecipeRegistryEvent event) {
            recipes++;
            verifyBindings();
        }

        private void verifyBindings() {
            var oreId = Identifier.parse("compat:ore");
            if (ITEM.getValue(Identifier.parse("compat:ingot")) != ingot || ingot.itemID != 4096
                    || ITEM.getValue(Identifier.parse("compat:direct")) != direct || direct.itemID != 5256
                    || BLOCK.getValue(oreId) != ore || ore.builtInRegistryHolder() != BLOCK.get(oreId).orElseThrow()
                    || BLOCK.getOptional(Identifier.parse("compat:second")).isEmpty()
                    || !(ITEM.getValue(oreId) instanceof ItemBlock form) || form.getBlock() != ore
                    || (!BuiltInRegistries.isFrozen() && (ITEM.getKeyOrNull(unnamed) != null
                        || !ITEM.getDefaultKey().equals(ITEM.getKey(unnamed))))
                    || ITEM.containsKey(Identifier.parse("compat:shared_texture"))
                    || Item.itemsList[6000] != unnamed || !"compat".equals(((IItem) ingot).getNamespace())
                    || !"compat".equals(((IItemStack) (Object) new ItemStack(ore)).getNamespace())) {
                throw new AssertionError("Incorrect legacy import");
            }
        }

        private void checkReplay() {
            if (Item.itemsList[4097] != null || Item.itemsList[4353] != null) {
                throw new AssertionError("Highway reused a configured slot before legacy replay");
            }
            var later = new LegacyItem(ids.getItemId("later") - 256);
            new ItemRegistryEvent().register("compat", later);
            if (ITEM.getValue(Identifier.parse("compat:later")) != later) throw new AssertionError("Late event");
            var existing = ITEM.getValue(Identifier.parse("example:copper_ingot"));
            var block = new Ore(3005);
            var hidden = BLOCK.getValue(Identifier.parse("example:shared"));
            new ItemRegistryEvent().registerItemBlock(block, "alias", hidden.blockID);
            if (hidden.blockID != block.blockID && Item.itemsList[hidden.blockID] != null
                    || !(Item.itemsList[block.blockID] instanceof ItemBlock form) || form.getBlock() != block) {
                throw new AssertionError("Legacy item ID changed the canonical block slot");
            }
            reject(() -> new ItemRegistryEvent().registerItemBlock(block, "alias", existing.itemID));
            if (Item.itemsList[existing.itemID] != existing || !(Item.itemsList[block.blockID] instanceof ItemBlock)) {
                throw new AssertionError("Legacy item ID changed an existing item form");
            }
            reject(() -> new ItemRegistryEvent().registerItemBlock(block, "alias", 6100));
            if (Item.itemsList[6100] != null || ITEM.get(6100).isPresent()) throw new AssertionError("Legacy item ID was used");
            if (BlockItemSlots.forComparison(6100) == 3005 || BlockItemSlots.forComparison(3005) != 3005
                    || BlockItemSlots.forComparison(Item.ingotIron.itemID) < Block.blocksList.length
                    || BlockItemSlots.forComparison(ingot.itemID) < Block.blocksList.length) {
                throw new AssertionError("Equipment or dropped item resolved to the wrong block");
            }
            var drop = new EntityItem(null);
            drop.setEntityItemStack(new ItemStack(block));
            if (drop.isImmuneToExplosion()) throw new AssertionError("Block drop used item immunity");
            drop.setEntityItemStack(new ItemStack(Item.ingotIron));
            if (!drop.isImmuneToExplosion()) throw new AssertionError("Iron ingot lost explosion immunity");
            if (Potion.potionTypes.length != 256) throw new AssertionError("Potion capacity changed");
        }

        private static void checkNamespaces() {
            var ore = BLOCK.getValue(Identifier.parse("example:copper_ore"));
            var modern = ITEM.getValue(Identifier.parse("example:copper_ingot"));
            var blocks = new BlockRegistryEvent();
            var items = new ItemRegistryEvent();
            reject(() -> blocks.registerBlock(ore, "changed"));
            reject(() -> blocks.registerBlock("old", "changed", "changed", ore));
            reject(() -> items.registerItemBlock("old", "changed", ore));
            reject(() -> items.registerItemBlock(ore, "changed"));
            reject(() -> items.register("old", "changed", "changed", modern, CreativeTabs.tabMisc));
            try {
                var texture = Block.class.getDeclaredField("textureName");
                var icon = Item.class.getDeclaredField("iconString");
                texture.setAccessible(true);
                icon.setAccessible(true);
                if (!"example:copper_ore".equals(texture.get(ore)) || !"copper_ingot".equals(icon.get(modern))
                        || !"tile.example.copper_ore".equals(ore.getUnlocalizedName())
                        || !"item.example.copper_ingot".equals(modern.getUnlocalizedName())) {
                    throw new AssertionError("Rejected legacy event changed modern resources");
                }
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            var id = Identifier.parse("example:copper_ore");
            var block = BLOCK.getValue(id);
            for (var value : new INamespaced[]{(IBlock) block, (IItem) ITEM.getValue(id),
                    (IItem) ITEM.getValue(Identifier.parse("example:copper_ingot"))}) {
                if (!value.hasNamespaceSet() || !"example".equals(value.getNamespace())) {
                    throw new AssertionError("Missing modern namespace");
                }
                value.setNamespace("ignored");
                if (!"example".equals(value.getNamespace())) throw new AssertionError("Legacy namespace setter changed identity");
            }
            if (!"example".equals(((IItemStack) (Object) new ItemStack(block)).getNamespace())) {
                throw new AssertionError("Modern ItemStack namespace");
            }
            for (var key : new String[]{"minecraft:stone", "mite:copper_ore"}) {
                var original = BLOCK.getValue(Identifier.parse(key));
                var legacy = (IBlock) original;
                if (legacy.hasNamespaceSet() || !"Minecraft".equals(legacy.getNamespace())) {
                    throw new AssertionError("Wrong original namespace");
                }
                legacy.setNamespace("MixedCase");
                legacy.setNamespace("MixedCase");
                if (!"Minecraft".equals(legacy.getNamespace()) || !key.equals(BLOCK.getKey(original).toString())) {
                    throw new AssertionError("Legacy setter changed the registry key");
                }
            }
        }

        private static void reject(Runnable action) {
            try {
                action.run();
                throw new AssertionError("Expected a locked namespace or slot");
            } catch (IllegalStateException expected) {
                // Expected.
            }
        }
    }

    private static final class LegacyItem extends Item {
        LegacyItem(int id) { super(id, Material.stone, "legacy"); }
    }

    private static final class Ore extends Block {
        Ore(int id) { super(id, Material.stone, new BlockConstants()); setCreativeTab(CreativeTabs.tabBlock); }
    }
}
