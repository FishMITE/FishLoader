package net.neoforged.neoforge.common.util;

import com.mojang.authlib.GameProfile;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.common.world.chunk.ForcedChunkManager;

public class FakePlayer extends ServerPlayer {
    private final GameProfile profile;
    private final WorldServer level;
    public FakePlayer(WorldServer level, GameProfile profile) {
        super(server(level), level, profile.getName(), new ItemInWorldManager(level));
        this.level = level;
        this.profile = profile;
        ((Identity)(Object)this).fish$uuid(java.util.Objects.requireNonNull(profile.getId()));
        new NetServerHandler(mcServer, new LocalNetwork(), this);
        theItemInWorldManager.setGameType(EnumGameType.SURVIVAL);
    }
    private static net.minecraft.server.MinecraftServer server(WorldServer level) {
        ForcedChunkManager.checkThread(level);
        return level.getMinecraftServer();
    }
    public interface Identity { void fish$uuid(java.util.UUID id); }
    public GameProfile getGameProfile() { return profile; }
    public boolean isFakePlayer() { return true; }
    private boolean operating;
    /** Takes ownership of the input stack, returning remaining stacks even if the action throws. */
    public boolean operate(BlockPos source, ItemStack input, java.util.function.Predicate<FakePlayer> action,
                           java.util.function.Consumer<ItemStack> output) {
        ForcedChunkManager.checkThread(level);
        java.util.Objects.requireNonNull(output);
        java.util.Objects.requireNonNull(action);
        if (operating) throw new IllegalStateException("Nested machine action");
        for (int i = 0; i < inventory.getSizeInventory(); i++)
            if (inventory.getStackInSlot(i) != null) throw new IllegalStateException("Occupied fake player inventory");
        operating = true;
        try {
            setLocationAndAngles(source.getX()+0.5, source.getY(), source.getZ()+0.5, 0, 0);
            inventory.currentItem = 0;
            setHeldItemStack(input);
            return action.test(this);
        } finally {
            try {
                clearItemInUse();
                for (int i = 0; i < inventory.getSizeInventory(); i++) {
                    ItemStack stack = inventory.getStackInSlot(i);
                    if (stack == null) continue;
                    inventory.setInventorySlotContents(i, null);
                    if (stack.stackSize > 0) output.accept(stack);
                }
            } finally { operating = false; }
        }
    }
    public boolean harvest(BlockPos pos) {
        ForcedChunkManager.checkThread(level);
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        return editable(x,y,z) && theItemInWorldManager.tryHarvestBlock(x,y,z);
    }
    private boolean editable(int x, int y, int z) {
        return level.isWithinBlockBounds(x,y,z) && level.theChunkProviderServer.chunkExists(x >> 4,z >> 4)
                && level.canMineBlock(this,x,y,z) && canPlayerEdit(x,y,z,getHeldItemStack());
    }
    public RightClickFilter use(RaycastCollision hit, RightClickFilter filter) {
        ForcedChunkManager.checkThread(level);
        if (hit != null && hit.isBlock() && (!editable(hit.block_hit_x,hit.block_hit_y,hit.block_hit_z)
                || !editable(hit.neighbor_block_x,hit.neighbor_block_y,hit.neighbor_block_z))) return filter.setNoActionAllowed();
        if (hit != null && hit.isEntity() && !valid(hit.getEntityHit())) return filter.setNoActionAllowed();
        return onPlayerRightClickChecked(hit, filter, 1, false);
    }
    private boolean valid(Entity target) {
        return target != null && target.worldObj == level && !target.isDead && !(target instanceof EntityPlayer)
                && level.theChunkProviderServer.chunkExists(target.getChunkPosX(),target.getChunkPosZ());
    }
    @Override public void attackTargetEntityWithCurrentItem(Entity target) {
        ForcedChunkManager.checkThread(level);
        if (valid(target)) super.attackTargetEntityWithCurrentItem(target);
    }
    @Override public boolean canCommandSenderUseCommand(int permission, String command) { return false; }
    @Override public boolean canAttackPlayer(EntityPlayer player) { return false; }
    @Override public void travelToDimension(int id) {}
    @Override public void mountEntity(Entity entity) {}
    /** Detached players have no world or network tick. Their owner drives both phases explicitly. */
    public void tick() {
        ForcedChunkManager.checkThread(level);
        if (isDead) return;
        ticksExisted++;
        super.onUpdate();
        super.onUpdateEntity();
    }
    @Override public void onUpdate() {}
    @Override public void onUpdateEntity() {}
    @Override public void onDeath(DamageSource source) {}
    @Override public void addStat(StatBase stat, int amount) {}
    @Override public void sendPacket(Packet packet) {}
    @Override public void sendChatToPlayer(ChatMessageComponent message) {}
    public java.util.OptionalInt openMenu(net.minecraft.world.MenuProvider provider) { return java.util.OptionalInt.empty(); }

    private final class LocalNetwork implements INetworkManager {
        public void setNetHandler(NetHandler handler) {}
        public void addToSendQueue(Packet packet) { FakePlayer.this.sendPacket(packet); }
        public void wakeThreads() {}
        public void processReadPackets() {}
        public int clearReceivedPackets() { return 0; }
        public java.net.SocketAddress getSocketAddress() { return new java.net.InetSocketAddress(0); }
        public void serverShutdown() {}
        public int packetSize() { return 0; }
        public void networkShutdown(String message, Object... args) {}
        public void closeConnections() {}
    }
    @Override public void displayGUIEditSign(TileEntity arg0) {}
    @Override public void displayGUIWorkbench(int arg0, int arg1, int arg2) {}
    @Override public void displayGUIEnchantment(int arg0, int arg1, int arg2, java.lang.String arg3) {}
    @Override public void displayGUIAnvil(int arg0, int arg1, int arg2) {}
    @Override public void displayGUIChestForMinecart(IInventory arg0) {}
    @Override public void displayGUIChest(int arg0, int arg1, int arg2, IInventory arg3) {}
    @Override public void displayGUIHopper(TileEntityHopper arg0) {}
    @Override public void displayGUIHopperMinecart(EntityMinecartHopper arg0) {}
    @Override public void displayGUIFurnace(TileEntityFurnace arg0) {}
    @Override public void displayGUIDispenser(TileEntityDispenser arg0) {}
    @Override public void displayGUIBrewingStand(TileEntityBrewingStand arg0) {}
    @Override public void displayGUIBeacon(TileEntityBeacon arg0) {}
    @Override public void displayGUIMerchant(IMerchant arg0, java.lang.String arg1) {}
    @Override public void displayGUIHorse(EntityHorse arg0, IInventory arg1) {}
}
