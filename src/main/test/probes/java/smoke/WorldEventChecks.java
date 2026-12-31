package smoke;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.moddedmite.fishloader.builtin.highway.game.mixin.serialization.AnvilAccess;

import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

/** Real container methods, chunk codec and batch publication, without a running server. */
final class WorldEventChecks {
    static <T> T shell(Class<T> type) throws Exception {
        return type.cast(sun.reflect.ReflectionFactory.getReflectionFactory()
                .newConstructorForSerialization(type, Object.class.getDeclaredConstructor()).newInstance());
    }

    static final class Level extends World {
        private Level() { super(null, "", (WorldSettings)null, null, null, null); }
        @Override protected IChunkProvider createChunkProvider() { return null; }
        @Override public Entity getEntityByID(int id) { return null; }

        void init() throws Exception {
            var field = World.class.getDeclaredField("provider");
            field.setAccessible(true);
            field.set(this, new WorldProviderSurface());
            worldInfo = new WorldInfo(new WorldSettings(196L, EnumGameType.SURVIVAL, true, false,
                    WorldType.DEFAULT, false), "events");
            rand = new Random(196);
            loadedEntityList = new ArrayList<>();
            loadedTileEntityList = new ArrayList<>();
            worldAccesses = new ArrayList<>();
        }
    }

    private static final class Diner extends EntityPlayer {
        private Curse curse;
        private Diner() { super(null, "probe"); }
        @Override public INetworkManager getNetManager() { return null; }
        @Override public void sendChatToPlayer(ChatMessageComponent message) {}
        @Override public boolean canCommandSenderUseCommand(int level, String command) { return false; }
        @Override public ChunkCoordinates getPlayerCoordinates() { return null; }
        @Override public World getEntityWorld() { return worldObj; }
        @Override public boolean canEatAndDrink() { return true; }
        @Override public boolean canMetabolizeFoodSugars() { return false; }
        @Override public boolean hasCurse(Curse value, boolean learn) { return curse == value; }
        void init(Level level) {
            worldObj = level;
            rand = new Random(196);
            foodStats = new FoodStats(this);
            foodStats.setSatiation(0, false);
            foodStats.setNutrition(0, false);
        }
    }

    static void mealsAfterFreeze() throws Exception {
        var level = shell(Level.class);
        level.init();
        var player = shell(Diner.class);
        player.init(level);
        // Keep the metadata update outside the world so the probe needs no chunk provider.
        for (var curse : List.of(Curse.cannot_eat_plants, Curse.cannot_eat_animals)) {
            player.curse = curse;
            if (Block.cake.onBlockActivated(level, 0, -1, 0, player, null, 0, 0, 0))
                throw new AssertionError("Cake ignored " + curse);
        }
        player.curse = null;
        if (!Block.cake.onBlockActivated(level, 0, -1, 0, player, null, 0, 0, 0)
                || player.getNutrition() != 2 || player.getSatiation() != 1)
            throw new AssertionError("Cake nutrition or sugar metabolism");
        Potion.field_76443_y.performEffect(player, 2);
        if (player.getNutrition() != 5 || player.getSatiation() != 4)
            throw new AssertionError("Saturation amplifier");
    }

    private static final class Offline extends NetServerHandler {
        private Offline() { super(null, null, null); }
        @Override public void sendPacketToPlayer(Packet packet) {}
    }

    static final class OfflinePlayer extends ServerPlayer {
        String name;
        void initStats() {
            dataWatcher = new DataWatcher();
            dataWatcher.addObject(18, 0);
            rand = new java.util.Random(196);
        }
        ItemStack dropped;
        @Override public EntityItem dropPlayerItem(ItemStack stack) { dropped = stack.copy(); return null; }
        @Override public void onItemPickup(Entity item, int count) {}
        @Override public void addStat(StatBase stat, int count) {
            if (stat instanceof Achievement) super.addStat(stat, count);
        }
        @Override public String getEntityName() { return name; }
        private OfflinePlayer() { super(null, null, "probe", null); }
        @Override public void sendPacket(Packet packet) {}
    }

    static ServerPlayer serverPlayer() throws Exception {
        var player = shell(OfflinePlayer.class);
        var name = EntityPlayer.class.getDeclaredField("username");
        name.setAccessible(true);
        name.set(player, "probe");
        player.name = "probe";
        player.initStats();
        player.capabilities = new PlayerCapabilities(player);
        player.stats = new java.util.HashMap<>();
        var level = shell(Level.class);
        level.init();
        player.worldObj = level;
        player.playerNetServerHandler = shell(Offline.class);
        player.inventory = new InventoryPlayer(player);
        return player;
    }

    static void verify() throws Exception {
        var level = shell(Level.class);
        level.init();
        menus(level);
        entities(level);
    }

    private static void menus(Level level) throws Exception {
        var player = shell(ServerPlayer.class);
        player.playerNetServerHandler = shell(Offline.class);
        player.worldObj = level;
        player.inventory = new InventoryPlayer(player);
        player.inventoryContainer = player.openContainer = new Container(player) {
            @Override public boolean canInteractWith(EntityPlayer viewer) { return true; }
        };
        var trace = new ArrayList<String>();
        EVENT_BUS.addListener(PlayerContainerEvent.Open.class, event -> {
            if (event.getEntity() == player) {
                if (player.openContainer != event.getContainer()) throw new AssertionError("Inactive menu");
                trace.add("open " + event.getContainer().windowId);
            }
        });
        EVENT_BUS.addListener(PlayerContainerEvent.Close.class, event -> {
            if (event.getEntity() == player) trace.add("close " + event.getContainer().windowId);
        });
        player.addSelfToInternalCraftingInventory();
        player.displayGUIChest(0, 64, 0, new InventoryBasic("test", false, 27));
        var chest = player.openContainer;
        var tile = new TileEntityFurnace() {
            @Override public Block getBlockType() { return Block.furnaceIdle; }
        };
        tile.setWorldObj(level);
        player.displayGUIFurnace(tile);
        var furnace = player.openContainer;
        player.closeContainer();
        player.closeContainer();
        if (!(chest instanceof ContainerChest) || !(furnace instanceof ContainerFurnace)
                || !trace.equals(List.of("open " + chest.windowId, "close " + chest.windowId,
                        "open " + furnace.windowId, "close " + furnace.windowId)))
            throw new AssertionError("Container lifecycle " + trace);

        trace.clear();
        var custom = new AbstractContainerMenu(null, 55, player.inventory) {
            @Override public boolean stillValid(EntityPlayer viewer) { return true; }
            @Override public ItemStack quickMoveStack(EntityPlayer viewer, int slot) { return null; }
            @Override public void removed(EntityPlayer viewer) { trace.add("removed"); }
        };
        player.openContainer = custom;
        custom.addCraftingToCrafters(player);
        player.closeContainer();
        custom.onContainerClosed(player);
        if (!trace.equals(List.of("open 55", "close 55", "removed"))) throw new AssertionError("Custom menu " + trace);
    }

    private static void entities(Level level) {
        var codec = (AnvilAccess)(Object)new AnvilChunkLoader(new File("."));
        var source = new Chunk(level, 0, 0);
        var mount = new EntityItem(level, 1, 40, 1, new ItemStack(Block.stone, 1, 0));
        var rider = new EntityItem(level, 2, 72, 2, new ItemStack(Block.stone, 1, 0));
        rider.mountEntity(mount);
        source.addEntity(mount);
        source.addEntity(rider);
        var tag = new NBTTagCompound();
        codec.highway$write(source, level, tag);
        var chunk = codec.highway$read(level, tag);
        var generated = new EntityItem(level, 3, 96, 3, new ItemStack(Block.stone, 1, 0));
        chunk.addEntity(generated);
        var trace = new ArrayList<String>();
        var rejected = new ArrayList<Entity>();
        EVENT_BUS.addListener(EntityJoinLevelEvent.class, event -> {
            if (event.getLevel() != level) return;
            var entity = event.getEntity();
            if (level.loadedEntityList.contains(entity)) throw new AssertionError("Late join");
            trace.add((event.loadedFromDisk() ? "disk " : "new ") + (int)entity.posY);
            if (entity.posY == 40 || entity.posY == 120) {
                event.setCanceled(true);
                rejected.add(entity);
            }
        });
        EVENT_BUS.addListener(ChunkEvent.Load.class, event -> {
            if (event.getChunk() == chunk) trace.add("load");
        });
        chunk.onChunkLoad();
        if (level.spawnEntityInWorld(new EntityItem(level, 4, 120, 4, new ItemStack(Block.stone, 1, 0))))
            throw new AssertionError("Canceled spawn succeeded");
        if (!trace.equals(List.of("disk 40", "disk 72", "new 96", "load", "new 120"))
                || rejected.size() != 2 || rejected.getFirst().isAddedToAChunk()
                || chunk.doesEntityObjectExistInEntityLists(rejected.getFirst())
                || level.loadedEntityList.size() != 2 || level.loadedEntityList.contains(rejected.getFirst())
                || !level.loadedEntityList.contains(generated))
            throw new AssertionError("Chunk joins " + trace);
        var saved = new NBTTagCompound();
        codec.highway$write(chunk, level, saved);
        var entities = saved.getTagList("EntityData");
        if (entities.tagCount() != 2) throw new AssertionError("Unexpected saved entity count");
        for (int i = 0; i < entities.tagCount(); i++) {
            if (((NBTTagCompound)entities.tagAt(i)).hasKey("Riding"))
                throw new AssertionError("Rejected mount persisted");
        }
    }
}
