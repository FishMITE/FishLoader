/*
 * This file is adapted from conditional-mixin (https://github.com/Fallen-Breath/conditional-mixin),
 * licensed under the GNU Lesser General Public License v3.0 (LGPL-3.0-only).
 */

package me.fallenbreath.conditionalmixin.api.mixin;

@FunctionalInterface
public interface RestrictionCheckFailureCallback
{
	void callback(String mixinClassName, String reason);
}
