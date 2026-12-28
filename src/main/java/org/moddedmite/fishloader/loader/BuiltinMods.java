package org.moddedmite.fishloader.loader;

import net.xiaoyu233.fml.FishLoader;

import com.google.common.collect.Lists;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.metadata.ModDependency;
import net.fabricmc.loader.api.metadata.ModEnvironment;
import net.fabricmc.loader.impl.discovery.ModCandidate;
import net.fabricmc.loader.impl.metadata.BuiltinModMetadata;
import net.fabricmc.loader.impl.metadata.ContactInformationImpl;
import net.fabricmc.loader.impl.metadata.ModDependencyImpl;
import net.xiaoyu233.fml.relaunch.JavaVersionCheck;
import net.xiaoyu233.fml.util.Constants;
import org.moddedmite.fishloader.mapping.MITEReleaseAccess;
import org.moddedmite.fishloader.builtin.BuiltinPlan;

import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class BuiltinMods {
   private BuiltinMods() {}

   public static List<ModCandidate.BuiltinMod> create(Path gameJarPath) {
      ModDependencyImpl javaDep;
      try {
         javaDep = new ModDependencyImpl(
                 ModDependency.Kind.DEPENDS,
                 "java",
                 List.of(">=" + JavaVersionCheck.MIN_JAVA_VERSION));
      } catch (VersionParsingException e) {
         throw new RuntimeException(e);
      }

      String project = "https://github.com/FishMITE/FishLoader";
      return Lists.newArrayList(
              new ModCandidate.BuiltinMod(
                      BuiltinPlan.loaderPaths(),
                      new BuiltinModMetadata.Builder(Constants.MOD_ID, Constants.VERSION)
                              .addProvides(Constants.LEGACY_MOD_ID)
                              .setEnvironment(ModEnvironment.UNIVERSAL)
                              .setName("FishLoader")
                              .setDescription("A mod loader for Minecraft is Too Easy Mod")
                              .addAuthor("Fish MITE", Map.of("github", project))
                              .setContact(new ContactInformationImpl(Map.of("homepage", project, "issues", project + "/issues")))
                              .addLicense("GPL v3")
                              .addIcon(256, "assets/fishloader/icon.png")
                              .addDependency(javaDep)
                              .accesswidener("fishmodloader.accesswidener")
                              .build()),
              new ModCandidate.BuiltinMod(
                      Collections.singletonList(gameJarPath),
                      new BuiltinModMetadata.Builder("minecraft", "1.6.4-mite")
                              .setEnvironment(ModEnvironment.UNIVERSAL)
                              .setName("Minecraft")
                              .build()),
               new ModCandidate.BuiltinMod(
                      Collections.singletonList(gameJarPath),
                      new BuiltinModMetadata.Builder("mite", String.valueOf(MITEReleaseAccess.miteRelease))
                              .setEnvironment(ModEnvironment.UNIVERSAL)
                              .setName("Minecraft is Too Easy")
                              .addAuthor("Avernite", Map.of("homepage", "https://avernite.ca"))
                              .build())
      );
   }
}
