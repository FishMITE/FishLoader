package example;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.codec.RegistryFixedCodec;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.common.conditions.NeoForgeConditions;
import net.neoforged.neoforge.data.DatapackBuiltinEntriesProvider;

/** The registry namespace selects the directory. The entry namespace belongs to the content pack. */
final class MarketData {
    record Material(int color, int baseCost) {}
    record Offer(Holder<Material> material, int price) {}

    static final ResourceKey<Registry<Material>> MATERIAL = ResourceKey.createRegistryKey(Identifier.parse("market:material"));
    static final ResourceKey<Registry<Offer>> OFFER = ResourceKey.createRegistryKey(Identifier.parse("market:offer"));
    static final ResourceKey<Material> COPPER = ResourceKey.create(MATERIAL, Identifier.parse("example:copper"));
    static final ResourceKey<Offer> BUY = ResourceKey.create(OFFER, Identifier.parse("example:buy_copper"));

    static final Codec<Material> MATERIAL_CODEC = RecordCodecBuilder.create(b -> b.group(
            Codec.INT.fieldOf("color").forGetter(Material::color),
            Codec.INT.fieldOf("base_cost").forGetter(Material::baseCost)).apply(b, Material::new));
    static final Codec<Offer> OFFER_CODEC = RecordCodecBuilder.create(b -> b.group(
            RegistryFixedCodec.create(MATERIAL).fieldOf("material").forGetter(Offer::material),
            Codec.intRange(1, 9999).fieldOf("price").forGetter(Offer::price)).apply(b, Offer::new));

    static void bootstrap(RegistrySetBuilder builder) {
        builder.add(MATERIAL, ctx -> ctx.register(COPPER, new Material(12088123, 8)));
        builder.add(OFFER, ctx -> ctx.register(BUY, new Offer(ctx.lookup(MATERIAL).getOrThrow(COPPER), 12)));
    }

    static void generate(DatapackBuiltinEntriesProvider provider) {
        provider.add(MATERIAL, MATERIAL_CODEC).add(OFFER, OFFER_CODEC)
                .withConditions(BUY, NeoForgeConditions.always());
    }
}
