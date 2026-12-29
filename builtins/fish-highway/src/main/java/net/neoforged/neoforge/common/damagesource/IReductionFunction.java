package net.neoforged.neoforge.common.damagesource;

/** Receives the reduction amount from the preceding modifier, in health points. */
@FunctionalInterface
public interface IReductionFunction {
    float modify(DamageContainer container, float reductionIn);
}
