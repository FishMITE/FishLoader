/*
 * This file is adapted from conditional-mixin (https://github.com/Fallen-Breath/conditional-mixin),
 * licensed under the GNU Lesser General Public License v3.0 (LGPL-3.0-only).
 */

package me.fallenbreath.conditionalmixin.impl;

import me.fallenbreath.conditionalmixin.api.mixin.AnnotationCleaner;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.util.Annotations;

import java.lang.annotation.Annotation;
import java.util.List;

public class AnnotationCleanerImpl implements AnnotationCleaner
{
	private final Class<? extends Annotation> annotationClass;
	private AnnotationNode previousRestrictionAnnotation;

	public AnnotationCleanerImpl(Class<? extends Annotation> annotationClass)
	{
		this.annotationClass = annotationClass;
	}

	@Override
	public void onPreApply(ClassNode targetClass)
	{
		this.previousRestrictionAnnotation = Annotations.getVisible(targetClass, this.annotationClass);
	}

	@Override
	public void onPostApply(ClassNode targetClass)
	{
		String descriptor = Type.getDescriptor(this.annotationClass);
		List<AnnotationNode> annotationNodes = targetClass.visibleAnnotations;
		if (annotationNodes == null)
		{
			return;
		}
		int index = -1;
		for (int i = 0; i < annotationNodes.size(); i++)
		{
			if (descriptor.equals(annotationNodes.get(i).desc))
			{
				index = i;
				break;
			}
		}
		if (this.previousRestrictionAnnotation == null && index != -1)  // @Restriction is merged, drop it
		{
			annotationNodes.remove(index);
		}
		else if (this.previousRestrictionAnnotation != null && index != -1)  // preserve the original @Restriction
		{
			annotationNodes.set(index, this.previousRestrictionAnnotation);
		}
	}
}
