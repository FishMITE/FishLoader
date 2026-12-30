package smoke;

import java.util.*;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementSync;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementPacks.Progress;
import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;

final class AdvancementChecks {
    static void verify(Item ingot) {
        try {
            Class.forName("net.minecraft.SlotCrafting", false, AdvancementChecks.class.getClassLoader());
        } catch (ClassNotFoundException e) { throw new AssertionError(e); }
        var recipes = new HashMap<Identifier,IRecipe>();
        for (Object object : CraftingManager.getInstance().getRecipeList()) {
            var recipe = (IRecipe)object;
            var id = CraftingPacks.recipeId(recipe);
            if (id != null) recipes.put(id, recipe);
        }
        var shaped = Identifier.parse("example:shaped");
        var messages = new ArrayList<String>();
        var first = new Progress();
        first.obtained(ingot, messages::add);
        first.obtained(Item.ingotCopper, messages::add);
        first.crafted(recipes.get(shaped), messages::add);
        if (!messages.isEmpty()) throw new AssertionError("Unexpected announcement " + messages);
        var otherPlayer = new AdvancementSync();
        new Progress().flush(otherPlayer::receive);
        if (otherPlayer.count(Identifier.parse("example:copper")) != 0)
            throw new AssertionError("Shared player progress");
        var client = new AdvancementSync();
        var packets = new ArrayList<Packet250CustomPayload>();
        var craft = Identifier.parse("example:craft");
        first.flush(packets::add);
        if (packets.size() != 1 || !client.receive(packets.getFirst()) || client.count(craft) != 1
                || client.count(Identifier.parse("example:copper")) != 1) throw new AssertionError("Initial sync");
        if (!Identifier.parse("example:copper").equals(client.pollToast()) || !client.receive(packets.getFirst())
                || client.pollToast() != null || client.visibilityRevision() != 0) throw new AssertionError("Duplicate toast");
        packets.clear();
        first.flush(packets::add);
        if (!packets.isEmpty()) throw new AssertionError("Resent unchanged progress");
        var saved = new NBTTagCompound();
        first.write(saved);
        if (saved.getCompoundTag("fish:advancements").hasKey("recipes"))
            throw new AssertionError("Unexpected recipe data in advancement progress");
        var removed = new Progress();
        removed.read(saved);
        var copied = new NBTTagCompound();
        removed.write(copied);
        var next = new Progress();
        next.read(copied);
        client = new AdvancementSync();
        next.flush(client::receive);
        if (client.pollToast() != null || client.completed(craft)) throw new AssertionError("Toast on reload");
        next.obtained(ingot, messages::add);
        var other = recipes.get(Identifier.parse("example:shapeless"));
        next.crafted(other, messages::add);
        next.crafted(other, messages::add);
        next.flush(packets::add);
        if (packets.size() != 1 || packets.getFirst().data.length != 8 || !client.receive(packets.getFirst())
                || client.count(craft) != 2 || !client.completed(craft) || client.visibilityRevision() != 1
                || client.pollToast() != null || new AdvancementSync().count(craft) != 0)
            throw new AssertionError("Progress delta");
        if (client.receive(new Packet250CustomPayload("other", new byte[1]))) throw new AssertionError("Channel");
        try {
            client.receive(new Packet250CustomPayload("fish:advancements", new byte[7]));
            throw new AssertionError("Accepted truncated progress");
        } catch (IllegalArgumentException expected) {}
        if (!messages.equals(List.of("Copper work")))
            throw new AssertionError("Restored progress " + messages);
        saved.getCompoundTag("fish:advancements").setInteger("version", 2);
        next.read(saved);
        next.crafted(other, messages::add);
        next.write(copied);
        if (!saved.equals(copied) || messages.size() != 1) throw new AssertionError("Future version");
    }
}
