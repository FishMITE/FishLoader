package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.GuiScreen;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.moddedmite.fishloader.api.event.ModEvents;

/** Exercise the packaged menu on the client without creating a display or a world. */
public final class ModListChecks {
    public static void verify() {
        String id = "fishloader_lifecycle_probe";
        var owner = ModEvents.container(id);
        var schema = new ModConfigSpec.Builder();
        schema.define("enabled", true);
        owner.registerConfig(ModConfig.Type.SYNCED, schema.build(), "nested/server.json");

        var model = new ModListModel();
        var initial = model.filter("");
        if (initial.stream().anyMatch(ModListModel.Entry::builtin) || initial.size() + model.builtins != model.all.size()
                || model.filter("FISH-HIGHWAY").size() != 1 || model.filter("Fish MITE").isEmpty()
                || !model.filter("no-such-mod").isEmpty()) throw new AssertionError("Mod filter");
        var loader = model.filter("Fish MITE").getFirst();
        if (loader.link("homepage") == null || loader.link("issues") == null || loader.link("absent") != null)
            throw new AssertionError("Missing mod links");
        model.expanded = true;
        model.order = ModListModel.Order.ASCENDING;
        var sorted = model.filter("");
        model.order = ModListModel.Order.DESCENDING;
        if (sorted.size() != model.all.size() || !model.filter("").equals(sorted.reversed()))
            throw new AssertionError("Mod sorting");

        var entry = model.filter(id).getFirst();
        var files = entry.files();
        if (!files.stream().map(ModListModel.FileInfo::name).toList()
                .equals(List.of("nested/server.json", "api-probe.json", "probe.json"))
                || files.getFirst().active() || owner.getConfigs().getFirst().getSpec().isLoaded())
            throw new AssertionError("Listing must preserve inactive files and old declarations " + files);

        var calls = new AtomicInteger();
        var type = IConfigScreenFactory.class;
        owner.registerExtensionPoint(type, () -> {
            calls.incrementAndGet();
            return (container, parent) -> parent;
        });
        var reopened = ModEvents.container(id);
        if (!reopened.hasExtensionPoint(type) || ModEvents.container("fishloader").hasExtensionPoint(type)
                || calls.get() != 0) throw new AssertionError("Extension ownership or eager initialization");
        var factory = reopened.getCustomExtension(type).orElseThrow();
        var parent = new GuiScreen();
        if (factory != owner.getCustomExtension(type).orElseThrow() || calls.get() != 1
                || factory.createScreen(reopened, parent) != parent) throw new AssertionError("Config screen factory");
        try {
            owner.registerExtensionPoint(type, () -> factory);
            throw new AssertionError("Duplicate extension accepted");
        } catch (IllegalStateException expected) {
            if (owner.getCustomExtension(type).orElseThrow() != factory) throw new AssertionError("Extension replaced");
        }
    }
}
