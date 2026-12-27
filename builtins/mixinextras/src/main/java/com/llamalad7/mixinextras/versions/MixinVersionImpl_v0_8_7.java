package com.llamalad7.mixinextras.versions;

import com.llamalad7.mixinextras.utils.MixinInternals_v0_8_6;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfig;
import org.spongepowered.asm.mixin.injection.modify.LocalVariableDiscriminator.Context;
import org.spongepowered.asm.mixin.injection.struct.InjectionInfo;
import org.spongepowered.asm.mixin.injection.struct.MemberInfo;
import org.spongepowered.asm.mixin.injection.struct.Target;
import org.spongepowered.asm.mixin.injection.throwables.InvalidInjectionException;
import org.spongepowered.asm.mixin.refmap.IMixinContext;
import org.spongepowered.asm.mixin.transformer.MixinTargetContext;

import java.util.Collection;
import java.util.stream.Collectors;

@SuppressWarnings("unused")
public class MixinVersionImpl_v0_8_7 extends MixinVersion {
    @Override
    public RuntimeException makeInvalidInjectionException(InjectionInfo info, String message) {
        return new InvalidInjectionException(info, message);
    }

    @Override
    public IMixinContext getMixin(InjectionInfo info) {
        return info.getMixin();
    }

    @Override
    public Context makeLvtContext(InjectionInfo info, Type returnType, boolean argsOnly, Target target, AbstractInsnNode node) {
        return new Context(info, returnType, argsOnly, target, node);
    }

    @Override
    public void preInject(InjectionInfo info) {
        info.preInject();
    }

    @Override
    public AnnotationNode getAnnotation(InjectionInfo info) {
        return info.getAnnotationNode();
    }

    @Override
    public int getOrder(InjectionInfo info) {
        return info.getOrder();
    }

    @Override
    public Collection<Target> getTargets(InjectionInfo info) {
        MixinTargetContext mixin = (MixinTargetContext) MixinVersion.getInstance().getMixin(info);
        return MixinInternals_v0_8_6.getTargets(info).stream().map(mixin::getTargetMethod).collect(Collectors.toList());
    }

    @Override
    public MemberInfo parseMemberInfo(String targetSelector, InjectionInfo info) {
        return MemberInfo.parse(targetSelector, info);
    }

    @Override
    public <T> T getDecoration(IMixinConfig config, String key, T defaultValue) {
        return config.hasDecoration(key) ? config.getDecoration(key) : defaultValue;
    }
}
