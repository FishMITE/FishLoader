package org.moddedmite.fishloader.builtin.highway.game;

import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.Block;
import net.minecraft.Entity;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.Packet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.capabilities.*;
import org.moddedmite.fishloader.builtin.highway.api.CapabilityDiagnostics;

/** Registration metadata only. Never call a provider while inspecting a target. */
public final class CapabilityReport {
    private record Binding(String kind, String id, String target, String mod, int order) {}
    private record Definition(String kind, String id, String type, String context, boolean proxyable) {}
    private final List<Binding> bindings = new ArrayList<>();

    private static String kind(BaseCapability<?, ?> cap) {
        return cap instanceof BlockCapability ? "block" : cap instanceof ItemCapability ? "item" : "entity";
    }

    private static String key(Object target) {
        if (target instanceof Block block) return String.valueOf(BuiltInRegistries.BLOCK.getKey(block));
        if (target instanceof Item item) return String.valueOf(BuiltInRegistries.ITEM.getKey(item));
        if (target instanceof EntityType<?> type) return type.key().identifier().toString();
        throw new IllegalArgumentException("Missing capability target");
    }

    public void record(BaseCapability<?, ?> cap, Object target, String mod, int order) {
        bindings.add(new Binding(kind(cap), cap.name().toString(), key(target), mod, order));
    }

    public void install() {
        bindings.sort(Comparator.comparing(Binding::kind).thenComparing(Binding::id)
                .thenComparing(Binding::target).thenComparingInt(Binding::order));
        CapabilityDiagnostics.of(Packet.class).bind(this::query);
    }

    private List<Definition> definitions() {
        List<BaseCapability<?, ?>> caps = new ArrayList<>();
        caps.addAll(BlockCapability.getAll());
        caps.addAll(EntityCapability.getAll());
        caps.addAll(ItemCapability.getAll());
        return caps.stream().map(c -> new Definition(kind(c), c.name().toString(), c.typeClass().getName(),
                c.contextClass().getName(), c instanceof BlockCapability<?, ?> b && b.isProxyable()))
                .sorted(Comparator.comparing(Definition::kind).thenComparing(Definition::id)).toList();
    }

    private List<String> query(String action, Object target) throws IOException {
        if (action.equals("transfer_inspect")) return TransferReport.inspect(target);
        if (action.equals("transfer_dump")) {
            var dir = Files.createDirectories(Path.of(System.getProperty("fish.transfer.reportDir", "debug/transfer")));
            var gson = new GsonBuilder().setPrettyPrinting().create();
            var transfer = bindings.stream().filter(b -> TransferReport.IDS.contains(b.id)).toList();
            Files.writeString(dir.resolve("providers.json"), gson.toJson(transfer));
            Files.writeString(dir.resolve("conflicts.json"), gson.toJson(transfer.stream().filter(b -> b.order > 1).toList()));
            return List.of("Transfer reports " + dir);
        }
        if (action.equals("dump")) {
            var dir = Files.createDirectories(Path.of(System.getProperty("fish.capabilities.reportDir", "debug/capabilities")));
            var gson = new GsonBuilder().setPrettyPrinting().create();
            Files.writeString(dir.resolve("index.json"), gson.toJson(definitions()));
            Files.writeString(dir.resolve("providers.json"), gson.toJson(bindings));
            var overlaps = bindings.stream().filter(b -> b.order > 1).toList();
            Files.writeString(dir.resolve("conflicts.json"), gson.toJson(overlaps));
            return List.of("Capability reports " + dir);
        }
        if (action.equals("list")) {
            var rows = definitions().stream().map(Definition::toString).toList();
            return rows.isEmpty() ? List.of("No capabilities") : rows;
        }
        var candidates = bindings.stream();
        if (action.equals("providers")) {
            String name = (String) target; candidates = candidates.filter(b -> b.id.equals(name));
        } else if (action.equals("inspect")) {
            if (target instanceof Entity entity) target = Highway.getEntityType(entity.getClass()).orElse(null);
            if (target instanceof ItemStack stack) target = stack.getItem();
            String kind = target instanceof Block ? "block" : target instanceof Item ? "item" : "entity";
            String id = key(target);
            candidates = candidates.filter(b -> b.kind.equals(kind) && b.target.equals(id));
        } else throw new IllegalArgumentException("Unknown capability query");
        var rows = candidates.map(b -> b.kind + " " + b.id + " " + b.target + " #" + b.order + " " + b.mod).toList();
        return rows.isEmpty() ? List.of("No registered providers") : rows;
    }
}
