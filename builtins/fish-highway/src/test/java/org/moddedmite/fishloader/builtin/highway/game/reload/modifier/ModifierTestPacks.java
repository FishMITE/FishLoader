package org.moddedmite.fishloader.builtin.highway.game.reload.modifier;

import org.moddedmite.fishloader.builtin.highway.game.resources.ReloadConditions;

import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.neoforged.neoforge.common.conditions.ConditionalOps;

public final class ModifierTestPacks {
    private ModifierTestPacks() {}

    public static ModifierPacks.Snapshot load(Path root) throws IOException {
        var provider = HolderLookup.Provider.create();
        var packs = new ModifierPacks();
        packs.load(Map.of("test", List.of(root)), new ConditionalOps<>(JsonOps.INSTANCE, provider,
                new ReloadConditions(provider, id -> true)), null);
        return packs.snapshot();
    }
}
