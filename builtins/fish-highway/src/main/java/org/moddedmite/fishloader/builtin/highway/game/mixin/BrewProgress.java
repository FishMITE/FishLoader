package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import org.moddedmite.fishloader.builtin.highway.game.crafting.BrewingBatch;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;

@Mixin(ContainerBrewingStand.class)
public abstract class BrewProgress implements BrewingBatch.Menu {
    @Unique private final java.util.BitSet fish$bottles = new java.util.BitSet();
    @Unique private final java.util.BitSet fish$catalysts = new java.util.BitSet();
    @Unique private Object fish$recipes;
    @Shadow private TileEntityBrewingStand tileBrewingStand;
    @Unique private int fish$total = -1, fish$remaining = -1;

    public int getBrewingDuration() { return fish$total; }
    public int getBrewingRemaining() { return fish$remaining; }

    public boolean fish$accepts(ItemStack stack, boolean catalyst) {
        if (stack == null || stack.itemID < 0) return false;
        var menu = (ContainerBrewingStand)(Object)this;
        // Only project item identities. Subtype, component and tag predicates are enforced on the server.
        if (!menu.world.isRemote) return BrewingBatch.accepts(stack,catalyst);
        if (catalyst) return fish$catalysts.get(stack.itemID);
        return fish$bottles.get(stack.itemID);
    }

    @Inject(method="detectAndSendChanges",at=@At("RETURN"))
    private void fish$sync(CallbackInfo ci) {
        var menu = (ContainerBrewingStand)(Object)this;
        if (!(menu.player instanceof ServerPlayer player) || player.openContainer != menu || player.playerNetServerHandler == null) return;
        int total = ((BrewingBatch.Stand)tileBrewingStand).fish$total();
        int left = tileBrewingStand.getBrewTime();
        if (fish$total != total) player.sendProgressBarUpdate(menu,4,fish$total = total);
        if (fish$remaining != left) player.sendProgressBarUpdate(menu,5,fish$remaining = left);
        var recipes = HighwayResourceReload.currentRecipes();
        if (recipes == fish$recipes) return;
        fish$recipes = recipes;
        fish$bottles.clear();
        fish$catalysts.clear();
        if (recipes != null) for (var holder : recipes.getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.BREWING)) {
            holder.value().getInput().ingredient().items().forEach(h -> fish$bottles.set(h.value().itemID));
            holder.value().getReagent().ingredient().items().forEach(h -> fish$catalysts.set(h.value().itemID));
        }
        player.sendProgressBarUpdate(menu,1,0);
        fish$bottles.stream().forEach(id -> player.sendProgressBarUpdate(menu,2,id));
        fish$catalysts.stream().forEach(id -> player.sendProgressBarUpdate(menu,3,id));
    }

    @Inject(method="updateProgressBar",at=@At("HEAD"))
    private void fish$receive(int key,int value,CallbackInfo ci) {
        if (key == 4) fish$total = value;
        if (key == 5) fish$remaining = value;
        if (key == 1) { fish$bottles.clear(); fish$catalysts.clear(); }
        if (key == 2 || key == 3) (key == 2 ? fish$bottles : fish$catalysts).set(value & 65535);
    }

    @Redirect(method="transferStackInSlot",at=@At(value="INVOKE",target="Lnet/minecraft/SlotBrewingStandPotion;canHoldPotion(Lnet/minecraft/ItemStack;)Z"))
    private boolean fish$move(ItemStack stack) {
        return ((ContainerBrewingStand)(Object)this).getSlot(0).isItemValid(stack);
    }

    @Redirect(method={"detectAndSendChanges","addCraftingToCrafters"},at=@At(value="INVOKE",target="Lnet/minecraft/TileEntityBrewingStand;getBrewTime()I"))
    private int fish$progress(TileEntityBrewingStand stand) {
        int total = ((BrewingBatch.Stand)stand).fish$total();
        return (stand.getBrewTime()*400 + total - 1)/total;
    }
}
