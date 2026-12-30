package example;

import com.mojang.serialization.Codec;
import net.minecraft.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.storage.*;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.*;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.*;
import net.neoforged.neoforge.transfer.item.*;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.moddedmite.fishloader.api.event.ModEvents;
import java.io.IOException;

/** Sneak-use a furnace in the test world to open its cutter attachment. */
final class CutterMenu extends AbstractContainerMenu {
    static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, "workshop");
    static final DeferredHolder<MenuType<?>, MenuType<CutterMenu>> TYPE =
            MENUS.register("cutter", () -> IMenuTypeExtension.create(CutterMenu::new));
    static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, "workshop");
    static final DeferredHolder<AttachmentType<?>, AttachmentType<Stock>> STOCK =
            TYPES.register("stock", () -> AttachmentType.serializable(holder -> new Stock((TileEntity) holder)).build());
    static final ModConfigSpec.Builder CONFIG = new ModConfigSpec.Builder();
    static final ModConfigSpec.IntValue COST = CONFIG.defineInRange("cost", 2, 1, 64);
    static final ModConfigSpec.IntValue TICKS = CONFIG.defineInRange("ticks", 80, 1, 1200);

    static void register() {
        var owner = ModEvents.container("worldgen_example");
        MENUS.register(owner.getEventBus());
        TYPES.register(owner.getEventBus());
        owner.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER, CONFIG.build());
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickBlock.class, e -> {
            var hit = e.getHitVec();
            if (!e.getEntity().isSneaking() || !(e.getLevel().getBlockTileEntity(hit.block_hit_x,
                    hit.block_hit_y, hit.block_hit_z) instanceof TileEntityFurnace tile)) return;
            if (e.getEntity() instanceof ServerPlayer server) server.openMenu(tile.getData(STOCK));
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(LevelTickEvent.Post.class, e -> {
            if (e.getLevel().isRemote) return;
            for (Object value : e.getLevel().loadedTileEntityList)
                if (value instanceof TileEntityFurnace tile && !tile.isInvalid())
                    tile.getExistingData(STOCK).ifPresent(Stock::tick);
        });
    }

    // Slot 2 stores the pending result across saves. Only slots 0 and 1 are visible.
    static final class Stock extends ItemStacksResourceHandler implements MenuProvider {
        final TileEntity tile;
        final SimpleContainerData progress = new SimpleContainerData(2);
        Stock(TileEntity tile) { super(3); this.tile = tile; }
        public String getDisplayName() { return "Cutter"; }
        public CutterMenu createMenu(int id, InventoryPlayer inv, EntityPlayer player) {
            return new CutterMenu(id, inv, this);
        }
        public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buf) throws IOException {
            buf.writeVarInt(tile.xCoord);
            buf.writeVarInt(tile.yCoord);
            buf.writeVarInt(tile.zCoord);
        }
        protected void onContentsChanged(int index, ItemStack previous) {
            if (tile != null) tile.syncData(STOCK);
        }
        public void serialize(ValueOutput out) {
            super.serialize(out);
            out.store(Codec.INT.fieldOf("elapsed"), progress.get(0));
            out.store(Codec.INT.fieldOf("duration"), progress.get(1));
        }
        public void deserialize(ValueInput in) {
            super.deserialize(in);
            progress.set(0, in.read(Codec.INT.fieldOf("elapsed")).orElse(0));
            progress.set(1, in.read(Codec.INT.fieldOf("duration")).orElse(0));
        }
        boolean start() {
            int cost = COST.get();
            if (getAmountAsInt(0) < cost || getAmountAsInt(2) != 0) return false;
            var input = new SingleRecipeInput(getResource(0).toStack(cost));
            var match = ReloadableServerResources.current().getRecipeManager()
                    .getRecipeFor(WorkshopRecipes.CUTTING, input, tile.getWorldObj());
            if (match.isEmpty()) return false;
            var output = match.get().value().assemble(input);
            try (var tx = Transaction.openRoot()) {
                if (extract(0, getResource(0), cost, tx) != cost ||
                        insert(2, ItemResource.of(output), output.stackSize, tx) != output.stackSize) return false;
                tx.commit();
            }
            progress.set(1, TICKS.get());
            return true;
        }
        void tick() {
            int amount = getAmountAsInt(2);
            if (amount == 0) return;
            if (progress.get(0) < progress.get(1)) {
                progress.set(0, progress.get(0) + 1);
                tile.syncData(STOCK);
            }
            if (progress.get(0) < progress.get(1)) return;
            var item = getResource(2);
            try (var tx = Transaction.openRoot()) {
                if (insert(1, item, amount, tx) != amount || extract(2, item, amount, tx) != amount) return;
                tx.commit();
            }
            progress.set(0, 0);
            progress.set(1, 0);
        }
    }

    final Stock stock;
    int x, y, z;
    CutterMenu(int id, InventoryPlayer inv, RegistryFriendlyByteBuf buf) throws IOException {
        this(id, inv, new Stock(null));
        x = buf.readVarInt();
        y = buf.readVarInt();
        z = buf.readVarInt();
    }
    CutterMenu(int id, InventoryPlayer inv, Stock stock) {
        super(TYPE.get(), id, inv);
        this.stock = stock;
        addSlot(new ResourceHandlerSlot(stock, 0, 42, 28));
        addSlot(new ResourceHandlerSlot(stock, 1, 118, 28) {
            public boolean isItemValid(ItemStack stack) { return false; }
        });
        addStandardInventorySlots(inv, 8, 84);
        addDataSlots(stock.progress);
    }
    public boolean stillValid(EntityPlayer viewer) {
        var tile = stock.tile;
        return viewer.worldObj.isRemote || tile != null && !tile.isInvalid() && tile.getWorldObj() == viewer.worldObj
                && viewer.getDistanceSq(tile.xCoord + .5, tile.yCoord + .5, tile.zCoord + .5) <= 64
                && viewer.worldObj.getBlockTileEntity(tile.xCoord, tile.yCoord, tile.zCoord) == tile;
    }
    public boolean clickMenuButton(EntityPlayer player, int button) {
        return button == 0 && stock.tile != null && stock.start();
    }
    public ItemStack quickMoveStack(EntityPlayer viewer, int index) {
        var slot = getSlot(index);
        if (!slot.getHasStack() || !slot.canTakeStack(viewer)) return null;
        var stack = slot.getStack();
        var copy = stack.copy();
        if (!(index < 2 ? moveItemStackTo(stack, 2, 38, true) : moveItemStackTo(stack, 0, 1, false))) return null;
        if (stack.stackSize == 0) slot.putStack(null);
        else slot.onSlotChanged();
        slot.onPickupFromSlot(viewer, stack);
        return copy;
    }
}
