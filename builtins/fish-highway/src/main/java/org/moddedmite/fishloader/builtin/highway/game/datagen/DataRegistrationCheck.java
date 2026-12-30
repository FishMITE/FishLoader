package org.moddedmite.fishloader.builtin.highway.game.datagen;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import net.minecraft.Item;
import net.minecraft.core.registries.BuiltInRegistries;
import org.moddedmite.fishloader.api.Loader;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;

/** Check the common static registries without running providers or binding default components. */
public final class DataRegistrationCheck {
    private DataRegistrationCheck() {}

    public static void main(String[] args) throws IOException {
        var loader = Loader.getInstance();
        if (!loader.getEnvironmentType().name().equalsIgnoreCase(args[0]))
            throw new IllegalStateException("Unexpected physical side " + loader.getEnvironmentType());
        for (int i = 1; i < args.length; i++) {
            if (loader.getModContainer(args[i]).isEmpty())
                throw new IllegalArgumentException("Required mod was not discovered: " + args[i]);
        }
        RegistryBootstrap.beginDataGeneration();
        if (!RegistryBootstrap.frozen()) throw new IllegalStateException("Static registration did not finish");
        var items = BuiltInRegistries.ITEM;
        var blocks = BuiltInRegistries.BLOCK;
        var entries = new ArrayList<String>();
        items.listElements().forEach(holder -> {
            var item = holder.value();
            if (item.builtInRegistryHolder() != holder || holder.areComponentsBound())
                throw new IllegalStateException("Unexpected item holder or component binding for " + holder.key());
            entries.add("item " + holder.key().identifier() + " " + item.itemID);
        });
        blocks.listElements().forEach(holder -> {
            var block = holder.value();
            var form = Item.byBlock(block);
            var key = items.getKeyOrNull(form);
            if (block.builtInRegistryHolder() != holder || key == null || block.asItem() != form)
                throw new IllegalStateException("Unexpected block holder or item form for " + holder.key());
            entries.add("block " + holder.key().identifier() + " " + block.blockID + " " + key);
        });
        Collections.sort(entries);
        Files.write(Path.of("registration.txt"), entries);
        System.out.println("Verified " + args[0] + " data registration for " + items.size() + " items and " + blocks.size() + " blocks");
    }
}
