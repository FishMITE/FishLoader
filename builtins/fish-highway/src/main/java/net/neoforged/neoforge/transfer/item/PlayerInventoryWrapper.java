package net.neoforged.neoforge.transfer.item;

import net.minecraft.*;
import net.neoforged.neoforge.transfer.*;
import net.neoforged.neoforge.transfer.access.PlayerItemAccess;

public final class PlayerInventoryWrapper extends CombinedResourceHandler<ItemResource> {
    public static PlayerInventoryWrapper of(EntityPlayer player) { return of(player.inventory); }
    public static PlayerInventoryWrapper of(InventoryPlayer inventory) {
        return new PlayerInventoryWrapper(PlayerItemAccess.mainSlots(inventory), VanillaContainerWrapper.armor(inventory));
    }

    private final ResourceHandler<ItemResource> main;
    private PlayerInventoryWrapper(ResourceHandler<ItemResource> main, ResourceHandler<ItemResource> armor) {
        super(main, armor);
        this.main = main;
    }
    public ResourceHandler<ItemResource> getMainSlots() { return main; }
}
