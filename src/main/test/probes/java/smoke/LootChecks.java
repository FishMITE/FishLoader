package smoke;

import java.util.Random;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.LootDefinition.EntityContext;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks;
import static net.minecraft.core.registries.BuiltInRegistries.*;

final class LootChecks {
    static void verify() {
        var random = new Random(10);
        var ore = BLOCK.getValueOrThrow(Identifier.parse("example:copper_ore"));
        var nugget = ITEM.getValueOrThrow(Identifier.parse("mite:copper_nugget"));
        var info = new BlockBreakInfo(ore.blockID,0);
        var salt = BLOCK.getValueOrThrow(Identifier.parse("example:salt"));
        if (new BlockBreakInfo(salt.blockID,0).dropBlockAsEntityItem(false) != 17
                || info.dropBlockAsEntityItem(false) != 0 || Block.dropBlockAsEntityItem(ore,info) != 0)
            throw new AssertionError("Legacy callback dispatch");
        if (ItemInWorldManager.class == null || Explosion.class == null) throw new AssertionError();
        if (LootPacks.rollBlock(new BlockBreakInfo(Block.sand.blockID,0),random).isPresent()
                || !LootPacks.rollBlock(info,random).orElseThrow().isEmpty())
            throw new AssertionError("Unbound and empty drops confused");
        var bonus = LootPacks.rollBlock(new BlockBreakInfo(ore.blockID, 2), random).orElseThrow();
        if (bonus.size() != 1 || bonus.getFirst().getItem() != nugget || bonus.getFirst().stackSize != 3)
            throw new AssertionError("Loot modifier on empty roll");
        info.responsible_item_stack = new ItemStack(Item.stick);
        var drops = LootPacks.rollBlock(info,random).orElseThrow();
        if (drops.size() != 1 || drops.getFirst().stackSize != 2 || drops.getFirst().getItem() != nugget)
            throw new AssertionError("Wrong tool drop");
        if (!LootPacks.rollBlock(info.setMetadata(1),random).orElseThrow().isEmpty()
                || !LootPacks.rollBlock(info.setMetadata(0).setExploded(null),random).orElseThrow().isEmpty())
            throw new AssertionError("Ignored break context");
        var access = (LootPacks.BreakAccess)info;
        if (!access.highway$claimLoot() || access.highway$claimLoot()) throw new AssertionError("Repeated claim");
        var zombie = Identifier.parse("zombie");
        if (LootPacks.rollEntity(Identifier.parse("pig"),new EntityContext(null,true),random).isPresent()
                || !LootPacks.rollEntity(zombie,new EntityContext(null,false),random).orElseThrow().isEmpty())
            throw new AssertionError("Wrong entity binding");
        var first = new Random(4096);
        if (LootPacks.rollEntity(zombie,new EntityContext(null,true),first).orElseThrow().size() != 1)
            throw new AssertionError("Player kill");
        var chest = Identifier.parse("example:chests/sample");
        var inventory = new InventoryBasic("test",false,3);
        var data = new NBTTagCompound();
        inventory.setInventorySlotContents(0,new ItemStack(Item.stick));
        inventory.setInventorySlotContents(1,new ItemStack(Item.stick));
        if (LootPacks.fillOnce(inventory,data,chest,3) || inventory.getStackInSlot(2) != null)
            throw new AssertionError("Partial fill");
        inventory.setInventorySlotContents(1,null);
        if (!LootPacks.fillOnce(inventory,data,chest,3) || inventory.getStackInSlot(0).getItem() != Item.stick
                || inventory.getStackInSlot(1).stackSize != 2 || inventory.getStackInSlot(2).getItem() != nugget)
            throw new AssertionError("Chest contents");
        inventory.setInventorySlotContents(1,null);
        inventory.setInventorySlotContents(2,null);
        if (LootPacks.fillOnce(inventory,data,chest,4)) throw new AssertionError("Loot refilled");
    }
}
