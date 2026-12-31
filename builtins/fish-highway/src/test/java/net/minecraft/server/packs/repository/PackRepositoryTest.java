package net.minecraft.server.packs.repository;

import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.world.flag.FeatureFlagSet;
import net.neoforged.neoforge.resource.ResourcePackLoader;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PackRepositoryTest {
    private static Pack pack(String id, boolean required, Pack.Position position, boolean fixed) {
        var metadata = new Pack.Metadata(new Dynamic<>(JsonOps.INSTANCE, JsonOps.INSTANCE.createString(id)),
                PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of(), false);
        return new Pack(id, ResourcePackLoader.createPackForMod(List.of()), metadata,
                new PackSelectionConfig(required, position, fixed));
    }

    @Test void sourceOrderSelectionAndRediscovery() {
        var z = pack("z", false, Pack.Position.TOP, false);
        var a = pack("a", false, Pack.Position.TOP, false);
        var latest = pack("a", false, Pack.Position.BOTTOM, false);
        var source = new ArrayList<>(List.of(z, a));
        var repository = new PackRepository(source::forEach);
        repository.addPackFinder(accept -> {
            accept.accept(pack("b", false, Pack.Position.TOP, false));
            accept.accept(latest);
        });
        repository.reload();
        assertEquals(List.of("a", "z", "b"), List.copyOf(repository.getAvailableIds()));
        assertSame(latest, repository.getPack("a"));
        repository.setSelected(List.of("b", "a", "missing", "b", "z"));
        assertEquals(List.of("a", "b", "z"), List.copyOf(repository.getSelectedIds()));
        source.remove(z);
        repository.reload();
        assertEquals(List.of("a", "b"), List.copyOf(repository.getSelectedIds()));
        assertTrue(repository.isAbleToClearAnyPack());
        assertFalse(repository.addPack("z"));
        assertTrue(repository.removePack("b"));
        assertTrue(repository.addPack("b"));
    }

    @Test void fixedPositionsAndNestedRequiredChildren() {
        var base = pack("base", true, Pack.Position.BOTTOM, true);
        var top = pack("top", true, Pack.Position.TOP, true);
        var nested = pack("nested", true, Pack.Position.TOP, false);
        var child = pack("child", true, Pack.Position.TOP, false).withChildren(List.of(nested));
        var parent = pack("parent", true, Pack.Position.TOP, false).withChildren(List.of(child));
        var repository = new PackRepository(List.of(base, top, parent)::forEach);
        repository.reload();
        repository.setSelected(List.of("base", "child", "top", "nested"));
        assertEquals(List.of("base", "parent", "child", "nested", "top"),
                repository.getSelectedPacks().stream().map(Pack::getId).toList());
        assertEquals(List.of("base", "parent", "top"), List.copyOf(repository.getSelectedIds()));
        assertFalse(repository.getPack("child").isRequired());
        assertTrue(repository.getPack("child").getChildren().isEmpty());
        assertFalse(repository.isAbleToClearAnyPack());
        var highToLow = new ArrayList<>(List.of(top, base));
        assertEquals(1, Pack.Position.TOP.insert(highToLow, parent, Pack::selectionConfig, true));
    }
}
