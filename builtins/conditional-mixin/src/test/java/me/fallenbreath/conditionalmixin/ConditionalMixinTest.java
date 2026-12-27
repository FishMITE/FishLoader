package me.fallenbreath.conditionalmixin;

import me.fallenbreath.conditionalmixin.api.annotation.Condition;
import me.fallenbreath.conditionalmixin.api.annotation.Restriction;
import me.fallenbreath.conditionalmixin.api.checker.RestrictionChecker;
import me.fallenbreath.conditionalmixin.api.checker.RestrictionCheckers;
import me.fallenbreath.conditionalmixin.api.mixin.AnnotationCleaner;
import me.fallenbreath.conditionalmixin.api.mixin.ConditionTester;
import me.fallenbreath.conditionalmixin.api.util.VersionChecker;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.MappingResolver;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.ContactInformation;
import net.fabricmc.loader.api.metadata.CustomValue;
import net.fabricmc.loader.api.metadata.ModDependency;
import net.fabricmc.loader.api.metadata.ModEnvironment;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.fabricmc.loader.api.metadata.Person;
import net.xiaoyu233.fml.LifecyclePhase;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.moddedmite.fishloader.api.Loader;
import org.moddedmite.fishloader.api.internal.LoaderAccess;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ConditionalMixinTest {
    @BeforeAll
    static void installFakeLoader() throws Exception {
        Map<String, ModContainer> mods = Map.of(
                "alpha", fakeMod("alpha", "1.2.3"),
                "beta", fakeMod("beta", "2.0.0"),
                "conditional-mixin", fakeMod("conditional-mixin", "0.6.5")
        );
        Loader fake = new Loader() {
            @Override public EnvType getEnvironmentType() { return EnvType.CLIENT; }
            @Override public boolean isDevelopmentEnvironment() { return true; }
            @Override public LifecyclePhase getLifecyclePhase() { return LifecyclePhase.DISCOVERED; }
            @Override public boolean hasMod(String id) { return mods.containsKey(id); }
            @Override public List<ModContainer> getAllMods() { return List.copyOf(mods.values()); }
            @Override public Optional<ModContainer> getModContainer(String id) { return Optional.ofNullable(mods.get(id)); }
            @Override public MappingResolver getMappingResolver() { throw new UnsupportedOperationException(); }
        };
        LoaderAccess.install(fake, ConditionalMixinTest.class.getClassLoader());
    }

    @Test
    void versionCheckerMatchesModsAndPredicates() {
        assertTrue(VersionChecker.isModPresent("alpha"));
        assertFalse(VersionChecker.isModPresent("missing"));
        assertEquals(Optional.of("1.2.3"), VersionChecker.getModVersionString("alpha"));
        assertEquals(Optional.empty(), VersionChecker.getModVersionString("missing"));

        assertTrue(VersionChecker.doesModVersionSatisfyPredicate("alpha", ">=1.2.0 <2.0.0"));
        assertFalse(VersionChecker.doesModVersionSatisfyPredicate("alpha", ">=2.0.0"));
        assertTrue(VersionChecker.doesModVersionSatisfyPredicate("alpha", List.of(">=2.0.0", "1.2.x")));
        assertTrue(VersionChecker.doesModVersionSatisfyPredicate("alpha", List.of()));
        assertFalse(VersionChecker.doesModVersionSatisfyPredicate("missing", List.of()));
    }

    @Test
    void annotationCleanerRemovesMergedRestrictionAndPreservesExisting() {
        String desc = Type.getDescriptor(Restriction.class);
        AnnotationCleaner cleaner = AnnotationCleaner.create(Restriction.class);

        ClassNode targetWithout = new ClassNode();
        cleaner.onPreApply(targetWithout);
        targetWithout.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode(desc)));
        cleaner.onPostApply(targetWithout);
        assertTrue(targetWithout.visibleAnnotations.isEmpty());

        AnnotationNode original = new AnnotationNode(desc);
        ClassNode targetWith = new ClassNode();
        targetWith.visibleAnnotations = new ArrayList<>(List.of(original));
        cleaner.onPreApply(targetWith);
        targetWith.visibleAnnotations.set(0, new AnnotationNode(desc));
        cleaner.onPostApply(targetWith);
        assertEquals(1, targetWith.visibleAnnotations.size());
        assertSame(original, targetWith.visibleAnnotations.getFirst());
    }

    @Test
    void memorizedCheckerCachesResults() {
        AtomicInteger calls = new AtomicInteger();
        RestrictionChecker delegate = new RestrictionChecker() {
            @Override
            public boolean checkRestriction(String mixinClassName) {
                calls.incrementAndGet();
                return mixinClassName.endsWith("Ok");
            }

            @Override
            public void setFailureCallback(me.fallenbreath.conditionalmixin.api.mixin.RestrictionCheckFailureCallback cb) {
            }
        };
        RestrictionChecker memorized = RestrictionCheckers.memorized(delegate);
        assertTrue(memorized.checkRestriction("example.Ok"));
        assertTrue(memorized.checkRestriction("example.Ok"));
        assertFalse(memorized.checkRestriction("example.No"));
        assertFalse(memorized.checkRestriction("example.No"));
        assertEquals(2, calls.get());
    }

    @Test
    void annotationsRetainMetadataAtRuntime() {
        @Restriction(
                require = @Condition(value = "alpha", versionPredicates = ">=1.2.0"),
                conflict = @Condition(type = Condition.Type.TESTER, tester = AlwaysFalseTester.class)
        )
        class Sample {}

        Restriction restriction = Sample.class.getAnnotation(Restriction.class);
        assertNotNull(restriction);
        assertEquals("alpha", restriction.require()[0].value());
        assertEquals(Condition.Type.TESTER, restriction.conflict()[0].type());
        assertEquals(AlwaysFalseTester.class, restriction.conflict()[0].tester());
    }

    public static final class AlwaysFalseTester implements ConditionTester {
        @Override
        public boolean isSatisfied(String mixinClassName) {
            return false;
        }
    }

    private static ModContainer fakeMod(String id, String ver) throws Exception {
        Version version = Version.parse(ver);
        ModMetadata metadata = new ModMetadata() {
            @Override public String getType() { return "builtin"; }
            @Override public String getId() { return id; }
            @Override public Collection<String> getProvides() { return List.of(); }
            @Override public Version getVersion() { return version; }
            @Override public ModEnvironment getEnvironment() { return ModEnvironment.UNIVERSAL; }
            @Override public Collection<ModDependency> getDependencies() { return List.of(); }
            @Override public String getName() { return id; }
            @Override public String getDescription() { return ""; }
            @Override public Collection<Person> getAuthors() { return List.of(); }
            @Override public Collection<Person> getContributors() { return List.of(); }
            @Override public ContactInformation getContact() { return ContactInformation.EMPTY; }
            @Override public Collection<String> getLicense() { return List.of(); }
            @Override public Optional<String> getIconPath(int size) { return Optional.empty(); }
            @Override public boolean containsCustomValue(String key) { return false; }
            @Override public CustomValue getCustomValue(String key) { return null; }
            @Override public Map<String, CustomValue> getCustomValues() { return Map.of(); }
            @Override public boolean containsCustomElement(String key) { return false; }
        };
        return new ModContainer() {
            @Override public ModMetadata getMetadata() { return metadata; }
            @Override public List<Path> getRootPaths() { return List.of(); }
            @Override public ModOrigin getOrigin() { return null; }
            @Override public Optional<ModContainer> getContainingMod() { return Optional.empty(); }
            @Override public Collection<ModContainer> getContainedMods() { return List.of(); }
            @Override public Path getRootPath() { return null; }
            @Override public Path getPath(String file) { return null; }
        };
    }
}
