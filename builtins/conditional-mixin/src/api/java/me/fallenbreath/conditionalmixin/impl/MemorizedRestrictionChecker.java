/*
 * This file is adapted from conditional-mixin (https://github.com/Fallen-Breath/conditional-mixin),
 * licensed under the GNU Lesser General Public License v3.0 (LGPL-3.0-only).
 */

package me.fallenbreath.conditionalmixin.impl;

import me.fallenbreath.conditionalmixin.api.checker.RestrictionChecker;
import me.fallenbreath.conditionalmixin.api.mixin.RestrictionCheckFailureCallback;

import java.util.HashMap;
import java.util.Map;

/**
 * A restriction checker implementation which memorized the result
 */
public class MemorizedRestrictionChecker implements RestrictionChecker
{
	private final RestrictionChecker checker;
	private final Map<String, Boolean> memory = new HashMap<>();

	public MemorizedRestrictionChecker(RestrictionChecker checker)
	{
		this.checker = checker;
	}

	@Override
	public boolean checkRestriction(String mixinClassName)
	{
		synchronized (this.memory)
		{
			Boolean result = this.memory.get(mixinClassName);
			if (result == null)
			{
				result = this.checker.checkRestriction(mixinClassName);
				this.memory.put(mixinClassName, result);
			}
			return result;
		}
	}

	@Override
	public void setFailureCallback(RestrictionCheckFailureCallback failureCallback)
	{
		this.checker.setFailureCallback(failureCallback);
	}
}
