package net.minecraft.core;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.MultiRegistryBootstrap;
import net.minecraft.core.registries.codec.RegistryFixedCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.common.conditions.AlwaysCondition;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RegistrySetBuilderTest {
    private static final ResourceKey<Registry<String>> VALUES = ResourceKey.createRegistryKey(Identifier.parse("test:values"));
    private static final ResourceKey<Registry<Holder<String>>> LINKS = ResourceKey.createRegistryKey(Identifier.parse("test:links"));
    private static final ResourceKey<String> VALUE = ResourceKey.create(VALUES, Identifier.parse("test:value"));
    private static final ResourceKey<Holder<String>> LINK = ResourceKey.create(LINKS, Identifier.parse("test:link"));
    private static final HolderLookup.Provider EMPTY = HolderLookup.Provider.EMPTY;

    private static Cloner.Factory cloners() {
        return new Cloner.Factory().addCodec(VALUES, Codec.STRING).addCodec(LINKS, RegistryFixedCodec.create(VALUES));
    }

    @Test void multiRegistryForwardReferenceAndFreeze() {
        var builder = new RegistrySetBuilder().add(new MultiRegistryBootstrap() {
            public Set<ResourceKey<? extends Registry<?>>> requestedRegistries() {
                return Set.of(LINKS, VALUES);
            }

            public void run(BootstrapGetter registries) {
                var links = registries.get(LINKS);
                var values = links.holderLookup(VALUES).orElseThrow();
                assertThrows(UnsupportedOperationException.class, values::listElements);
                var pending = links.lookup(VALUES).getOrThrow(VALUE);
                links.register(LINK, pending);
                assertSame(pending, registries.get(VALUES).register(VALUE, "base"));
                assertFalse(pending.isBound());
            }
        });
        assertEquals(Set.of(VALUES, LINKS), Set.copyOf(builder.getEntryKeys()));
        var result = builder.build(EMPTY);
        var values = result.lookupOrThrow(VALUES);
        assertSame(values.getOrThrow(VALUE), result.lookupOrThrow(LINKS).getOrThrow(LINK).value());
        assertTrue(values.get(ResourceKey.create(VALUES, Identifier.parse("test:missing"))).isEmpty());
        var tag = values.getOrThrow(TagKey.create(VALUES, Identifier.parse("test:tag")));
        assertThrows(UnsupportedOperationException.class, tag::size);
        assertThrows(UnsupportedOperationException.class, values::listTags);
    }

    @Test void patchRebindsInheritedReferencesAndKeepsConditionsLocal() {
        var base = new RegistrySetBuilder().add(VALUES, ctx -> ctx.register(VALUE, "base"))
                .add(LINKS, ctx -> ctx.register(LINK, ctx.lookup(VALUES).getOrThrow(VALUE))).build(EMPTY);
        var builder = new RegistrySetBuilder().add(VALUES, ctx -> ctx.register(VALUE, "patched", AlwaysCondition.INSTANCE));
        assertThrows(IllegalStateException.class, () -> builder.build(EMPTY));
        var patch = builder.buildPatch(EMPTY, base, cloners());
        var value = patch.full().lookupOrThrow(VALUES).getOrThrow(VALUE);
        assertEquals("patched", value.value());
        assertSame(value, patch.full().lookupOrThrow(LINKS).getOrThrow(LINK).value());
        assertEquals("base", base.lookupOrThrow(LINKS).getOrThrow(LINK).value().value());
        assertTrue(patch.patches().lookupOrThrow(LINKS).get(LINK).isEmpty());
        assertEquals(List.of(AlwaysCondition.INSTANCE), patch.patchesWithConditions().conditionsByRegistry().get(VALUES).get(VALUE));
    }

    @Test void patchReferencesBaseWithoutExportingIt() {
        var base = new RegistrySetBuilder().add(VALUES, ctx -> ctx.register(VALUE, "base")).build(EMPTY);
        var builder = new RegistrySetBuilder().add(LINKS, ctx -> ctx.register(LINK, ctx.lookup(VALUES).getOrThrow(VALUE)));
        var patch = builder.buildPatch(EMPTY, base, cloners());
        assertTrue(patch.patches().lookupOrThrow(VALUES).get(VALUE).isEmpty());
        assertSame(patch.full().lookupOrThrow(VALUES).getOrThrow(VALUE), patch.full().lookupOrThrow(LINKS).getOrThrow(LINK).value());
        var missing = new RegistrySetBuilder().add(VALUES, ctx -> {}).build(EMPTY);
        assertThrows(IllegalStateException.class, () -> builder.buildPatch(EMPTY, missing, cloners()));
    }

    @Test void conditionsAreScopedByRegistryEvenForIdenticalIds() {
        var link = ResourceKey.create(LINKS, VALUE.identifier());
        var always = AlwaysCondition.INSTANCE;
        var never = new net.neoforged.neoforge.common.conditions.NotCondition(always);
        var patch = new RegistrySetBuilder()
                .add(VALUES, ctx -> ctx.register(VALUE, "base", always))
                .add(LINKS, ctx -> ctx.register(link, ctx.lookup(VALUES).getOrThrow(VALUE), never))
                .buildPatch(EMPTY, EMPTY, cloners());
        var conditions = patch.patchesWithConditions().conditionsByRegistry();
        assertEquals(List.of(always), conditions.get(VALUES).get(VALUE));
        assertEquals(List.of(never), conditions.get(LINKS).get(link));
    }

    @Test void duplicateAndMissingKeysAreReportedTogether() {
        var builder = new RegistrySetBuilder().add(VALUES, ctx -> ctx.register(VALUE, "first"))
                .add(VALUES, ctx -> ctx.register(VALUE, "second"))
                .add(LINKS, ctx -> ctx.lookup(LINKS).getOrThrow(LINK));
        assertEquals(2, assertThrows(IllegalStateException.class, () -> builder.build(EMPTY)).getSuppressed().length);
    }
}
