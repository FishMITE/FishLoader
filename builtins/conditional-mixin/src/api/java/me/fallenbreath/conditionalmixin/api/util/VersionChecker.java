/*
 * This file is adapted from conditional-mixin (https://github.com/Fallen-Breath/conditional-mixin),
 * licensed under the GNU Lesser General Public License v3.0 (LGPL-3.0-only).
 */

package me.fallenbreath.conditionalmixin.api.util;

import me.fallenbreath.conditionalmixin.ConditionalMixinMod;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;
import org.moddedmite.fishloader.api.Loader;

import java.util.Collection;
import java.util.Optional;

public class VersionChecker
{
	/**
	 * Return if the given mod presents in the current environment
	 *
	 * @param modId The id of the mod to check
	 */
	public static boolean isModPresent(String modId)
	{
		return Loader.getInstance().hasMod(modId);
	}

	/**
	 * Return a string version of the given mod, or {@link Optional#empty} if the mod doesn't exist
	 *
	 * @param modId The id of the mod to get version from
	 */
	public static Optional<String> getModVersionString(String modId)
	{
		return Loader.getInstance().getModContainer(modId).map(c -> c.getMetadata().getVersion().getFriendlyString());
	}

	private static boolean doesVersionSatisfyPredicateImpl(Version version, String versionPredicate)
	{
		try
		{
			return VersionPredicate.parse(versionPredicate).test(version);
		}
		catch (Exception e)
		{
			ConditionalMixinMod.LOGGER.error("Failed to parse version or version predicate {} {}: {}", version.getFriendlyString(), versionPredicate, e);
		}
		return false;
	}

	/**
	 * Use the loader's util to check if a given version satisfy a version predicate
	 *
	 * @param modId            The id of the mod to test the given version predicate
	 * @param versionPredicate A string indicates a version predicate, e.g. ">=1.2.0" or "2.0.x"
	 */
	public static boolean doesModVersionSatisfyPredicate(String modId, String versionPredicate)
	{
		Optional<ModContainer> mod = Loader.getInstance().getModContainer(modId);
		return mod.isPresent() && doesVersionSatisfyPredicateImpl(mod.get().getMetadata().getVersion(), versionPredicate);
	}

	/**
	 * If the given mod version satisfies any of the predicate, or given versionPredicates is empty
	 * <p>
	 * If the given mod does not exist, false will be returned
	 *
	 * @param modId             The id of the mod to test the given version predicates
	 * @param versionPredicates A collection of the version predicates to test
	 */
	public static boolean doesModVersionSatisfyPredicate(String modId, Collection<String> versionPredicates)
	{
		if (!isModPresent(modId))
		{
			return false;
		}
		return versionPredicates.isEmpty() || versionPredicates.stream().anyMatch(vp -> doesModVersionSatisfyPredicate(modId, vp));
	}

	// ================================= Deprecated =================================

	/**
	 * Notes: Only works in fabric-like platforms, just for backward-compatibility
	 *
	 * @param version          Should be a {@link Version} instance, the version to check
	 * @param versionPredicate The fabric-syntax version predicate string, e.g. ">=1.2.0" or "2.0.x"
	 * @deprecated Use {@link #doesModVersionSatisfyPredicate} instead, which is platform-independent
	 */
	@Deprecated
	public static boolean doesVersionSatisfyPredicate(Object version, String versionPredicate)
	{
		return doesVersionSatisfyPredicateImpl((Version)version, versionPredicate);
	}

	/**
	 * Notes: Only works in fabric-like platforms, just for backward-compatibility
	 */
	@Deprecated
	public static boolean doesVersionSatisfyPredicate(Version version, String versionPredicate)
	{
		return doesVersionSatisfyPredicate((Object)version, versionPredicate);
	}

	/**
	 * Notes: Only works in fabric-like platforms, just for backward-compatibility
	 *
	 * @param version           The version to check
	 * @param versionPredicates A collection of the version predicates to test
	 * @deprecated Use {@link #doesModVersionSatisfyPredicate} instead, which is platform-independent
	 */
	@Deprecated
	public static boolean doesVersionSatisfyPredicate(Version version, Collection<String> versionPredicates)
	{
		return versionPredicates.isEmpty() || versionPredicates.stream().anyMatch(vp -> doesVersionSatisfyPredicate(version, vp));
	}
}
