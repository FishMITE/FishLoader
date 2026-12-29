package net.neoforged.neoforge.event.entity.player;

import java.io.File;
import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.ICancellableEvent;
import java.util.Optional;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

public abstract class PlayerEvent extends LivingEvent {

    protected PlayerEvent(EntityPlayer entity) {
        super(entity);
    }

    @Override public EntityPlayer getEntity() { return (EntityPlayer) super.getEntity(); }

    public static final class BreakSpeed extends PlayerEvent implements ICancellableEvent {
        private final BlockState state;
        private final BlockPos pos;
        private final float original;
        private float speed;

        public BreakSpeed(EntityPlayer player, BlockState state, float original, BlockPos pos) {
            super(player);
            this.state = state;
            this.pos = pos;
            this.speed = this.original = original;
        }
        public BlockState getState() { return state; }
        public Optional<BlockPos> getPosition() { return Optional.ofNullable(pos); }
        public float getOriginalSpeed() { return original; }
        public float getNewSpeed() { return speed; }
        public void setNewSpeed(float speed) { this.speed = speed; }
    }

    public static final class HarvestCheck extends PlayerEvent {
        private final BlockState state;
        private final World level;
        private final BlockPos pos;
        private boolean success;

        public HarvestCheck(EntityPlayer player, BlockState state, World level, BlockPos pos, boolean success) {
            super(player);
            this.state = state;
            this.level = level;
            this.pos = pos;
            this.success = success;
        }
        public BlockState getTargetBlock() { return state; }
        public World getLevel() { return level; }
        public BlockPos getPos() { return pos; }
        public boolean canHarvest() { return success; }
        public void setCanHarvest(boolean success) { this.success = success; }
    }

    public static final class StartTracking extends PlayerEvent {
        private final Entity target;

        public StartTracking(ServerPlayer player, Entity target) {
            super(player);
            this.target = target;
        }
        @Override public ServerPlayer getEntity() { return (ServerPlayer)super.getEntity(); }
        public Entity getTarget() { return target; }
    }

    public static final class StopTracking extends PlayerEvent {
        private final Entity target;

        public StopTracking(ServerPlayer player, Entity target) {
            super(player);
            this.target = target;
        }
        @Override public ServerPlayer getEntity() { return (ServerPlayer)super.getEntity(); }
        public Entity getTarget() { return target; }
    }

    public static final class ItemCraftedEvent extends PlayerEvent {
        private final ItemStack crafting;
        private final IInventory inventory;
        public ItemCraftedEvent(EntityPlayer player, ItemStack crafting, IInventory inventory) {
            super(player);
            this.crafting = crafting;
            this.inventory = inventory;
        }
        public ItemStack getCrafting() { return crafting; }
        public IInventory getInventory() { return inventory; }
    }

    public static final class ItemSmeltedEvent extends PlayerEvent {
        private final ItemStack smelting;
        private final int amountRemoved;
        public int getAmountRemoved() { return amountRemoved; }
        public ItemSmeltedEvent(EntityPlayer player, ItemStack smelting, int amountRemoved) {
            super(player);
            this.amountRemoved = amountRemoved;
            this.smelting = smelting;
        }
        public ItemStack getSmelting() { return smelting; }
    }

    public static final class PlayerLoggedInEvent extends PlayerEvent {
        @Override public ServerPlayer getEntity() { return (ServerPlayer)super.getEntity(); }
        public PlayerLoggedInEvent(ServerPlayer value) { super(value); }
    }

    public static final class PlayerLoggedOutEvent extends PlayerEvent {
        @Override public ServerPlayer getEntity() { return (ServerPlayer)super.getEntity(); }
        public PlayerLoggedOutEvent(ServerPlayer value) { super(value); }
    }

    public static final class PlayerRespawnEvent extends PlayerEvent {
        @Override public ServerPlayer getEntity() { return (ServerPlayer)super.getEntity(); }
        private final boolean end;
        public PlayerRespawnEvent(ServerPlayer player, boolean end) {
            super(player);
            this.end = end;
        }
        public boolean isEndConquered() { return end; }
    }

    public static final class Clone extends PlayerEvent {
        @Override public ServerPlayer getEntity() { return (ServerPlayer)super.getEntity(); }
        private final ServerPlayer original;
        private final boolean death;
        public Clone(ServerPlayer player, ServerPlayer original, boolean death) {
            super(player);
            this.original = original;
            this.death = death;
        }
        public ServerPlayer getOriginal() { return original; }
        public boolean isWasDeath() { return death; }
    }

    public static final class PlayerChangedDimensionEvent extends PlayerEvent {
        @Override public ServerPlayer getEntity() { return (ServerPlayer)super.getEntity(); }
        private final int from, to;
        public PlayerChangedDimensionEvent(ServerPlayer player, int from, int to) {
            super(player);
            this.from = from;
            this.to = to;
        }
        public int getFrom() { return from; }
        public int getTo() { return to; }
    }

    public static final class NameFormat extends PlayerEvent {
        private final String username;
        private String displayname;
        public NameFormat(EntityPlayer player, String username) {
            super(player);
            this.username = this.displayname = username;
        }
        public String getUsername() { return username; }
        public String getDisplayname() { return displayname; }
        public void setDisplayname(String value) { displayname = Objects.requireNonNull(value); }
    }

    public static final class TabListNameFormat extends PlayerEvent {
        private String displayName;
        public TabListNameFormat(ServerPlayer player) { super(player); }
        @Override public ServerPlayer getEntity() { return (ServerPlayer)super.getEntity(); }
        @Nullable public String getDisplayName() { return displayName; }
        public void setDisplayName(@Nullable String value) { displayName = value; }
    }

    public static final class PlayerChangeGameModeEvent extends PlayerEvent implements ICancellableEvent {
        private final EnumGameType current;
        private EnumGameType next;
        public PlayerChangeGameModeEvent(ServerPlayer player, EnumGameType current, EnumGameType next) {
            super(player);
            this.current = current;
            this.next = next;
        }
        @Override public ServerPlayer getEntity() { return (ServerPlayer)super.getEntity(); }
        public EnumGameType getCurrentGameMode() { return current; }
        public EnumGameType getNewGameMode() { return next; }
        public void setNewGameMode(EnumGameType value) { next = Objects.requireNonNull(value); }
    }

    public abstract static class PlayerFile extends PlayerEvent {
        private final File directory;
        private final String uuid;
        private PlayerFile(EntityPlayer player, File directory, String uuid) {
            super(player);
            this.directory = directory;
            this.uuid = uuid;
        }
        public File getPlayerDirectory() { return directory; }
        public String getPlayerUUID() { return uuid; }
        public File getPlayerFile(String suffix) {
            if (suffix.equalsIgnoreCase("dat") || !suffix.matches("[a-zA-Z0-9_-][a-zA-Z0-9_.-]*"))
                throw new IllegalArgumentException("Invalid or reserved player file suffix " + suffix);
            return new File(directory, uuid + "." + suffix);
        }
    }

    public static final class LoadFromFile extends PlayerFile {
        public LoadFromFile(ServerPlayer player, File directory, String uuid) { super(player, directory, uuid); }
        @Override public ServerPlayer getEntity() { return (ServerPlayer)super.getEntity(); }
    }

    public static final class SaveToFile extends PlayerFile {
        public SaveToFile(EntityPlayer player, File directory, String uuid) { super(player, directory, uuid); }
    }

    public static final class ItemSmithedEvent extends PlayerEvent {
        private final IInventory inputs;
        private final ItemStack result;
        public ItemSmithedEvent(EntityPlayer player, IInventory inputs, ItemStack result) {
            super(player);
            this.inputs = inputs;
            this.result = result;
        }
        public IInventory getInputs() { return inputs; }
        public ItemStack getResult() { return result; }
    }
}
