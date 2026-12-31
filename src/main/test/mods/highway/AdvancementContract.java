package example;

import com.mojang.serialization.Codec;
import net.minecraft.advancements.*;
import net.minecraft.advancements.predicates.ItemPredicate;
import net.minecraft.advancements.triggers.*;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.advancements.AdvancementSubProvider;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.loot.ValidationContextSource;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Compiled unchanged against both the external FishLoader dev jar and NeoForge. */
public final class AdvancementContract extends AdvancementSubProvider {
    public AdvancementContract(BootstrapContext<Advancement> output) { super(output); }

    public record Signal(String name) implements CriterionTriggerInstance {
        @Override public void validate(ValidationContextSource validator) {}
    }

    private static final CriterionTrigger<Signal> SIGNAL = () -> Codec.STRING.fieldOf("name").codec().xmap(Signal::new, Signal::name);

    static void register(RegisterEvent event) {
        event.register(Registries.TRIGGER_TYPE, Identifier.parse("example:signal"), () -> SIGNAL);
    }

    static void onEarn(AdvancementEvent.AdvancementEarnEvent event) {
        var progress = event.getEntity().getAdvancements();
        var active = progress.getTriggerMapForType(SIGNAL);
        if (active == null) return;
        for (var entry : java.util.Map.copyOf(active).entrySet()) {
            if (event.getAdvancement().id().toString().equals(entry.getValue().name()))
                progress.award(entry.getKey().advancement(), entry.getKey().criterion());
        }
    }

    @Override public void generate() {
        var key = ResourceKey.create(Registries.RECIPE, Identifier.parse("example:shaped"));
        var recipe = output.lookup(Registries.RECIPE).getOrThrow(key);
        Advancement.Builder.recipeAdvancement()
                .addCriterion("make", RecipeCraftedTrigger.TriggerInstance.craftedItem(HolderSet.direct(recipe)))
                .rewards(AdvancementRewards.Builder.experience(5))
                .save(output, Identifier.parse("example:make_shaped"));
    }

    AdvancementHolder conditional(AdvancementHolder parent, ICondition condition) {
        return Advancement.Builder.advancement().parent(parent)
                .addCriterion("signal", SIGNAL.createCriterion(new Signal("ready")))
                .addCriterion("inventory", InventoryChangeTrigger.TriggerInstance.hasItems(ItemPredicate.Builder.item()))
                .requirements(AdvancementRequirements.Strategy.OR)
                .save(output, Identifier.parse("example:conditional"), condition);
    }

    public static void verifyCodec() {
        var ops = com.mojang.serialization.JsonOps.INSTANCE;
        var expected = com.google.gson.JsonParser.parseString("""
                {"criteria":{"a":{"trigger":"minecraft:tick"},"b":{"trigger":"minecraft:consume_item"}},
                 "requirements":[["a","b"]],"rewards":{"experience":5},"sends_telemetry_event":true}
                """);
        var value = Advancement.Builder.advancement()
                .addCriterion("a", PlayerTrigger.TriggerInstance.tick())
                .addCriterion("b", ConsumeItemTrigger.TriggerInstance.usedItem())
                .requirements(AdvancementRequirements.Strategy.OR)
                .rewards(AdvancementRewards.Builder.experience(5))
                .build(Identifier.parse("example:cross")).value();
        var encoded = Advancement.CODEC.encodeStart(ops, value).getOrThrow();
        if (!encoded.equals(expected)) throw new AssertionError(encoded);
        var decoded = Advancement.CODEC.parse(ops, expected).getOrThrow();
        if (!Advancement.CODEC.encodeStart(ops, decoded).getOrThrow().equals(expected))
            throw new AssertionError(decoded);
    }

    static boolean revoke(MinecraftServer server, AdvancementEvent.AdvancementProgressEvent event) {
        var holder = server.getAdvancements().get(event.getAdvancement().id());
        var player = event.getEntity().getAdvancements();
        return player.getOrStartProgress(holder).isDone() && player.revoke(holder, event.getCriterionName());
    }
}
